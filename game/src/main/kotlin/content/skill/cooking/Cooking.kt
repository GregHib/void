package content.skill.cooking

import content.achievement.Tasks
import content.area.misthalin.tutorial_island.inTutorial
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.makeAmount
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class Cooking : Script {

    val GameObject.cookingRange: Boolean
        get() = id.startsWith("cooking_range") || id == "steel_range" || id == "fancy_range"

    init {
        itemOnObjectOperate(obj = "fire_*,cooking_range*,firepit,firepit_with_hook,firepit_with_pot,small_oven,large_oven,steel_range,fancy_range,sulphur_vent") { (target, item) ->
            val start = GameLoop.tick
            var sinew = false
            if (item.id == "raw_beef" && target.id.startsWith("cooking_range")) {
                val choice = choice(listOf("Dry the meat into sinew.", "Cook the meat."))
                sinew = choice == 1
            }
            val definition = if (sinew) {
                ItemDefinitions.get("sinew")
            } else if (item.id == "sinew") {
                return@itemOnObjectOperate
            } else {
                item.def
            }
            val row = Rows.getOrNull("cooking.${definition.stringId}") ?: return@itemOnObjectOperate
            var amount = inventory.count(item.id)
            if (amount != 1) {
                val type = row.string("type")
                amount = makeAmount(
                    listOf(item.id),
                    type = type.toSentenceCase(),
                    maximum = inventory.count(item.id),
                    text = "How many would you like to $type?",
                ).second
            }
            val offset = (4 - (GameLoop.tick - start)).coerceAtLeast(0)
            closeDialogue()
            softTimers.start("cooking")
            cook(row, item, amount, target, offset)
        }

        // Ranges and fires can be clicked directly rather than using an item on them.
        objectOperate("Use", "fire_*,cooking_range*") { (target) ->
            val cookable = inventory.items.map { it.id }.distinct().filter { Rows.getOrNull("cooking.$it") != null }
            if (cookable.isEmpty()) {
                if (inTutorial) {
                    statement("You have nothing to cook.")
                }
                message("You have nothing to cook.")
                return@objectOperate
            }
            val maximum = cookable.maxOf { inventory.count(it) }
            val (id, amount) = makeAmount(cookable, type = "Cook", maximum = maximum, text = "How many would you like to cook?")
            val row = Rows.getOrNull("cooking.$id") ?: return@objectOperate
            val item = inventory.items.first { it.id == id }
            closeDialogue()
            softTimers.start("cooking")
            cook(row, item, amount, target)
        }
    }

    fun Player.cook(row: RowDefinition, item: Item, count: Int, obj: GameObject, offset: Int? = null) {
        if (count <= 0 || GameObjects.findOrNull(obj.tile, obj.id) == null) {
            softTimers.stop("cooking")
            return
        }

        val level = row.int("level")
        if (!has(Skill.Cooking, level, true)) {
            softTimers.stop("cooking")
            return
        }

        val leftover = row.itemOrNull("leftover")
        if (leftover != null && inventory.isFull()) {
            inventoryFull()
            softTimers.stop("cooking")
            return
        }

        val rangeOnly = row.bool("range_only")
        if (rangeOnly && !obj.cookingRange) {
            noInterest()
            softTimers.stop("cooking")
            return
        }
        if (row.bool("fire_only") && !obj.id.startsWith("fire")) {
            noInterest()
            softTimers.stop("cooking")
            return
        }
        face(obj)
        anim("cook_${if (obj.id.startsWith("fire_")) "fire" else "range"}")
        weakQueue("cooking", offset ?: 4) {
            if (!GameObjects.contains(obj)) {
                return@weakQueue
            }
            val level = levels.get(Skill.Cooking)
            val chance = when {
                obj.id == "cooking_range_tutorial_island" -> 255..255
                obj.id == "cooking_range_lumbridge_castle" -> row.intRange("chance_range")
                equipped(EquipSlot.Hands).id == "cooking_gauntlets" -> row.intRange("chance_cook_o_matic")
                obj.cookingRange -> row.intRange("chance_range")
                else -> row.intRange("chance_fire")
            }
            val cooked = Level.success(level, chance)
            if (failedToReplace(row, item, cooked)) {
                return@weakQueue
            }
            completeTasks(item.id, cooked, obj)
            if (leftover != null && !inventory.add(leftover)) {
                return@weakQueue
            }
            cook(row, item, count - 1, obj)
        }
    }

    private fun Player.completeTasks(raw: String, cooked: Boolean, obj: GameObject) {
        if (raw == "raw_rat_meat" && obj.id.startsWith("fire_") && tile in Areas["lumbridge_swamp"]) {
            set("ratatouille_task", true) // Burning it counts as well
        }
        if (!cooked) {
            return
        }
        when (raw) {
            "raw_rocktail" -> if (tile in Areas["tasks_falador"]) {
                set("youd_best_come_a_cookin_task", true)
            }
            "raw_shark" -> {
                if (obj.id == "sulphur_vent") {
                    set("crunchy_coating_task", true)
                }
                if (tile in Areas["greater_catherby"] && equipped(EquipSlot.Hands).id == "cooking_gauntlets") {
                    Tasks.count(this, "gonna_need_a_bigger_range_task", 5)
                }
            }
            "raw_bass" -> if (tile in Areas["greater_catherby"]) {
                Tasks.step(this, "all_your_bass_task", "bass")
            }
            "raw_karambwan" -> set("drop_it_like_its_hot_task", true)
            "spider_on_stick_raw", "spider_on_shaft_raw" -> set("arachnophagia_task", true)
            "raw_admiral_pie" -> if (tile in Areas["seers_village"] || tile in Areas["greater_catherby"]) {
                Tasks.step(this, "its_a_trap_no_wait_its_a_pie_task", "admiral_pie")
            }
            "raw_summer_pie" -> if (tile in Areas["cooking_guild"]) {
                Tasks.step(this, "red_red_pies_of_summer_task", "summer_pie")
            }
        }
    }

    suspend fun Player.failedToReplace(row: RowDefinition, item: Item, cooked: Boolean): Boolean {
        val id = row.item(if (cooked) "cooked" else "burnt")
        val itemId = id.ifEmpty { item.id.replace("raw", if (cooked) "cooked" else "burnt") }
        if (!replaceOne(item.id, itemId)) {
            return true
        }
        sound("cook")
        val xp = row.int("xp") / 10.0
        exp(Skill.Cooking, if (cooked) xp else 0.0)
        val message = row.string(if (cooked) "cooked_message" else "burnt_message")
        if (message.isNotEmpty()) {
            if (inTutorial) {
                statement(message)
            }
            message(message, ChatType.Filter)
        }
        return false
    }

    /**
     * Replacing a stack would cook all of it at once
     */
    private fun Player.replaceOne(raw: String, cooked: String): Boolean {
        if (!inventory.stackable(raw)) {
            return inventory.replace(raw, cooked)
        }
        inventory.transaction {
            remove(raw)
            add(cooked)
        }
        if (inventory.transaction.error is TransactionError.Full) {
            inventoryFull()
        }
        return inventory.transaction.error == TransactionError.None
    }
}
