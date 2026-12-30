package content.entity.player.inv.item

import content.entity.combat.underAttack
import content.entity.player.dialogue.type.makeAmount
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.config.ItemOnItemDefinition
import world.gregs.voidps.engine.data.definition.ItemOnItemDefinitions
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.Items
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.Transaction
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge
import world.gregs.voidps.engine.queue.weakQueue

class ItemOnItems(val itemOnItemDefs: ItemOnItemDefinitions) : Script {

    init {
        itemOnItem(bidirectional = false) { fromItem, toItem ->
            val available = itemOnItemDefs.getOrNull(fromItem, toItem)?.filter { !it.members || World.members }
            if (available.isNullOrEmpty()) {
                noInterest()
                return@itemOnItem
            }
            val overlaps = available.filter { it.variable.isEmpty() || contains(it.variable) }
            if (overlaps.isEmpty()) {
                message(available.first().variableMessage)
                return@itemOnItem
            }
            closeInterfaces()
            weakQueue("item_on_item") {
                softTimers.start("item_on_item")
                val maximum = getMaximum(overlaps, this@itemOnItem)
                val (def, amount) = if (makeImmediately(this@itemOnItem, overlaps, maximum, inventory)) {
                    closeDialogue()
                    overlaps.first() to 1
                } else {
                    val definition = overlaps.first()
                    val type = definition.type
                    val (selection, amount) = makeAmount(
                        overlaps.map { it.add.first().id }.distinct().toList(),
                        type = type.toSentenceCase(),
                        maximum = maximum,
                        text = definition.question,
                    )
                    overlaps.first { it.add.first().id == selection } to amount
                }
                useItemOnItem(this, def.skill, def, amount, 0)
            }
        }

        interfaceClosed("dialogue_skill_creation") {
            clear("selecting_amount")
        }

        interfaceOpened("dialogue_skill_creation") {
            set("selecting_amount", true)
        }
    }

    fun useItemOnItem(
        player: Player,
        skill: Skill?,
        def: ItemOnItemDefinition,
        amount: Int,
        count: Int,
    ) {
        if (count >= amount) {
            player.softTimers.stop("item_on_item")
            return
        }

        if (skill != null && !player.has(skill, def.level, true)) {
            player.softTimers.stop("item_on_item")
            return
        }

        val transaction = player.inventory.transaction
        transaction.start()
        val message = transaction.removeItems(def, success = true)
        if (!transaction.revert()) {
            player.message(message)
            player.softTimers.stop("item_on_item")
            return
        }
        if (transaction.failed) {
            player.message(message)
            player.softTimers.stop("item_on_item")
            return
        }
        if (def.animation.isNotEmpty()) {
            player.anim(player.toolAnimation(def.animation, def.requiresOne.map { it.id }))
        }
        if (def.graphic.isNotEmpty()) {
            player.gfx(def.graphic)
        }
        if (def.sound.isNotEmpty()) {
            player.sound(def.sound)
        }
        player.weakQueue("item_on_item_delay", if (count == 0) def.delay else def.ticks) {
            replaceItems(def, player, skill, amount, count)
        }
    }

    suspend fun replaceItems(
        def: ItemOnItemDefinition,
        player: Player,
        skill: Skill?,
        amount: Int,
        count: Int,
    ) {
        val success = skill == null || Level.success(player.levels.get(skill), def.chance)
        val transaction = player.inventory.transaction
        val message = transaction.removeItems(def, success)
        if (!transaction.commit()) {
            player.message(message)
            player.softTimers.stop("item_on_item")
            return
        }
        if (success) {
            if (def.message.isNotEmpty()) {
                player.message(def.message, ChatType.Filter)
            }
            if (skill != null) {
                // Recipes made with a tool earn bonus experience from sacred clay versions of it
                player["clay_tool_used"] = def.requiresOne.isNotEmpty()
                player.exp(skill, def.xp)
                player.clear("clay_tool_used")
            }
            Items.craft(player, def)
        } else {
            if (def.failure.isNotEmpty()) {
                player.message(def.failure, ChatType.Filter)
            }
        }
        useItemOnItem(player, skill, def, amount, count + 1)
    }

    fun makeImmediately(player: Player, overlaps: List<ItemOnItemDefinition>, maximum: Int, inventory: Inventory): Boolean {
        if (overlaps.size != 1) {
            return false
        }
        val definition = overlaps.first()
        val stackable = definition.maximum == -1 && definition.remove.all { inventory.stackable(it.id) } && definition.one.all { inventory.stackable(it.id) }
        return stackable || maximum <= 1 || player["selecting_amount", false] || player.underAttack
    }

    fun getMaximum(overlaps: List<ItemOnItemDefinition>, player: Player): Int {
        var max = 0
        for (overlap in overlaps) {
            val min = overlap.remove.distinct().minOf { item ->
                val count = player.inventory.count(item.id)
                val required = overlap.remove.filter { it.id == item.id }.sumOf { it.amount }
                if (required == 0) 0 else count / required
            }
            if (min > max) {
                max = min
            }
            if (overlap.maximum in 1..<max) {
                max = overlap.maximum
            }
        }
        return max
    }

    fun Transaction.removeItems(def: ItemOnItemDefinition, success: Boolean): String {
        // Ingredients are checked with the requirements so a missing one is reported the same way
        for (item in def.requires + def.remove) {
            if (!inventory.contains(item.id, item.amount)) {
                error = TransactionError.Deficient(item.amount)
                return def.requiresMessage.ifEmpty {
                    "You need a ${item.def.name.lowercase()} to ${def.type} this."
                }
            }
        }
        if (def.requiresOne.isNotEmpty() && def.requiresOne.none { inventory.contains(it.id, it.amount) }) {
            val first = def.requiresOne.first()
            error = TransactionError.Deficient(first.amount)
            return def.requiresMessage.ifEmpty {
                "You need a ${first.def.name.lowercase()} to ${def.type} this."
            }
        }
        for (item in def.remove) {
            remove(item.id, item.amount)
            if (failed) {
                return "You don't have enough ${item.def.name.lowercase().plural(item.amount)} to ${def.type} this."
            }
        }
        var removedOne = def.one.isEmpty()
        for (item in def.one) {
            if (inventory.contains(item.id, item.amount)) {
                remove(item.id, item.amount)
                removedOne = true
            }
        }
        if (!removedOne || failed) {
            val first = def.one.first()
            return "You don't have enough ${first.def.name.lowercase().plural(first.amount)} to ${def.type} this."
        }

        for (add in if (success) def.add else def.fail) {
            val index = inventory.freeIndex()
            add(add.id, add.amount)
            val charges = add.charges()
            if (charges != 0) {
                // Charged items can't be stackable or amount > 1 so we can assume the free index is the correct one.
                setCharge(index, charges)
            }
            if (failed) {
                return when (error) {
                    is TransactionError.Deficient -> "You don't have enough items ${def.type} this."
                    is TransactionError.Full -> "You don't have enough inventory space to ${def.type} this."
                    else -> "Unknown error creating item."
                }
            }
        }
        return ""
    }
}
