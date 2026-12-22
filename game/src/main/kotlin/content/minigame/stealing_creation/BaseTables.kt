package content.minigame.stealing_creation

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import content.minigame.stealing_creation.StealingCreation.Companion.team
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Items deposited at the base's table count towards the depositor's score and are stored on the tables around it,
 * where anyone on the team can take them, lowering their own score.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Depositing
 */
class BaseTables : Script {

    init {
        objectOperate("Deposit-all", "stealing_creation_deposit_table") {
            if (!StealingCreationTutorial.refuses(this, "deposit")) {
                depositAll()
            }
        }

        itemOnObjectOperate(obj = "stealing_creation_deposit_table") { (_, item) ->
            if (!StealingCreationTutorial.refuses(this, "deposit")) {
                deposit(item.id, inventory.count(item.id))
            }
        }

        // What's in stock lies on the tables to be picked up
        taken("*_class_*,*_stealing_creation_*,elemental_rune,catalytic_rune,clay_deposit_scroll") { item ->
            val npc = controller(this) ?: return@taken
            val team = team(this) ?: return@taken
            if (table(npc, team, item.id) != item.tile) {
                return@taken
            }
            val stock = stock(npc, team)
            val left = stock.getOrDefault(item.id, 0) - item.amount
            if (left > 0) stock[item.id] = left else stock.remove(item.id)
            inc("stealing_creation_withdrawn", value(item.id) * item.amount)
            show(npc, team, item.id)
        }

        for (option in listOf("Take-clay", "Take-barrier", "Take-tool", "Take-weapon", "Take-armour", "Take-bow", "Take-potion", "Take-food", "Take-pouch")) {
            objectOperate(option, "stealing_creation_*_table") { (target) ->
                take(target.id.removePrefix("stealing_creation_").removeSuffix("_table"))
            }
        }
    }

    /**
     * Deposits everything except one of each gathering tool the player has the level to use
     */
    private fun Player.depositAll() {
        val keep = tools.flatMap { (tool, skill) -> (1..5).filter { levels.get(skill) >= (it - 1) * 20 }.map { "${tool}_class_$it" } }.toSet()
        val items = inventory.items.filter { it.isNotEmpty() }.map { it.id }.distinct().associateWith { inventory.count(it) - if (it in keep) 1 else 0 }.filterValues { it > 0 }
        if (items.keys.none { crate(it) != null }) {
            message("You have nothing to deposit.") // TODO proper message
            return
        }
        for ((id, amount) in items) {
            deposit(id, amount)
        }
    }

    private fun Player.deposit(id: String, amount: Int) {
        if (team(this) == null) {
            return
        }
        if (amount <= 0 || crate(id) == null) {
            message("You can't deposit that.") // TODO proper message
            return
        }
        if (!inventory.remove(id, amount)) {
            return
        }
        store(this, id, amount)
    }

    private suspend fun Player.take(crate: String) {
        val npc = controller(this) ?: return
        val team = team(this) ?: return
        val stock = stock(npc, team)
        val available = Tables.itemList("stealing_creation_crates.$crate.items").filter { stock.getOrDefault(it, 0) > 0 }
        if (available.isEmpty()) {
            message("There's nothing on this table.") // TODO proper message
            return
        }
        val kinds = available.map { kind(it) }.distinct()
        val kind = kinds.getOrNull(pick(kinds.map { it.replace("_", " ").replaceFirstChar(Char::uppercase) }) ?: return) ?: return
        val id = tier(kind, available.filter { kind(it) == kind }) ?: return
        val amount = amount(crate, stock.getValue(id)) ?: return
        val space = if (ItemDefinitions.get(id).stackable == 1) Int.MAX_VALUE else inventory.spaces
        val taken = amount.coerceAtMost(stock.getOrDefault(id, 0)).coerceAtMost(space)
        if (taken <= 0) {
            return
        }
        if (!inventory.add(id, taken)) {
            message("You don't have enough inventory space.") // TODO proper message
            return
        }
        stock[id] = stock.getValue(id) - taken
        if (stock.getValue(id) <= 0) {
            stock.remove(id)
        }
        inc("stealing_creation_withdrawn", value(id) * taken)
        show(npc, team, id)
    }

    /**
     * Asks which of [labels] is wanted, a page at a time when there are more than a dialogue can list
     */
    private suspend fun Player.pick(labels: List<String>): Int? {
        if (labels.size == 1) {
            return 0
        }
        var offset = 0
        while (true) {
            val paged = labels.size > OPTIONS
            val shown = labels.drop(offset).take(if (paged) OPTIONS - 1 else OPTIONS)
            val index = choice(if (paged) shown + "More..." else shown)
            if (!paged || index <= shown.size) {
                return if (index in 1..shown.size) offset + index - 1 else null
            }
            offset = if (offset + shown.size >= labels.size) 0 else offset + shown.size
        }
    }

    /**
     * Asks which class of [kind] is wanted out of those in [stocked], classes with none left are listed but can't be taken.
     * Things made without a class, such as runes, are just taken.
     */
    private suspend fun Player.tier(kind: String, stocked: List<String>): String? {
        if (stocked.none { it.last().isDigit() }) {
            return stocked.firstOrNull()
        }
        val classes = (1..CLASSES).map { tier -> stocked.firstOrNull { it.endsWith("_$tier") } }
        val index = choice(classes.mapIndexed { tier, id -> if (id == null) "<col=666666>(Class ${tier + 1} not available)" else "Class ${tier + 1}" }, "Select class of ${kind.replace("_", " ")}")
        return classes.getOrNull(index - 1)
    }

    /**
     * Asks how many of the [stock] to take, barriers are offered by the wall and by three walls
     */
    private suspend fun Player.amount(crate: String, stock: Int): Int? {
        if (stock <= 1) {
            return stock
        }
        // Only the barrier table's amounts are known, 1, 5 and 10 for the others are an assumption
        val amounts = if (crate == "barrier") listOf(1, 4, 12) else listOf(1, 5, 10)
        return when (val index = choice(amounts.map { it.toString() } + "X" + "All", "Select an Option")) {
            in 1..amounts.size -> amounts[index - 1]
            amounts.size + 1 -> intEntry("How many would you like to take?")
            amounts.size + 2 -> stock
            else -> null
        }
    }

    /**
     * What an item is without its class, "barrier" for a class 3 barrier
     */
    private fun kind(id: String) = id.replace(classSuffix, "")

    companion object {
        private const val OPTIONS = 5
        private const val CLASSES = 5
        private val classSuffix = Regex("(_class|_stealing_creation)?_\\d$")

        /**
         * Value of everything [team] has stored in its base
         */
        fun stored(npc: NPC, team: String): Int = stock(npc, team).entries.sumOf { (id, amount) -> value(id) * amount }

        /**
         * Adds items to [player]'s team's store, scoring their value for the player
         */
        fun store(player: Player, id: String, amount: Int) {
            val npc = controller(player) ?: return
            val team = team(player) ?: return
            val stock = stock(npc, team)
            stock[id] = stock.getOrDefault(id, 0) + amount
            player.inc("stealing_creation_deposited", value(id) * amount)
            show(npc, team, id)
        }

        /**
         * Takes everything off the tables of a game that's over
         */
        fun clear(npc: NPC) {
            for (team in listOf("blue", "red")) {
                val stock = stock(npc, team)
                val ids = stock.keys.toList()
                stock.clear()
                for (id in ids) {
                    show(npc, team, id)
                }
            }
        }

        private fun crate(id: String): String? = Tables.get("stealing_creation_crates").rows().firstOrNull { id in it.itemList("items") }?.stringId?.substringAfterLast('.')

        /**
         * Where the table for the kind of thing [id] is stands in [team]'s base
         */
        private fun table(npc: NPC, team: String, id: String): Tile? {
            val table = "stealing_creation_${crate(id) ?: return null}_table"
            val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team))
            return (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE).firstNotNullOfOrNull { index ->
                GameObjects.at(origin.add(index % StealingCreation.PLOT_SIZE, index / StealingCreation.PLOT_SIZE)).firstOrNull { it.id == table }?.tile
            }
        }

        /**
         * Puts one of [id] on its table while there's any in stock, or the whole pile of anything that stacks
         */
        private fun show(npc: NPC, team: String, id: String) {
            val tile = table(npc, team, id) ?: return
            for (item in FloorItems.at(tile).filter { it.id == id }) {
                FloorItems.remove(item)
            }
            val amount = stock(npc, team).getOrDefault(id, 0)
            if (amount > 0) {
                FloorItems.add(tile, id, if (ItemDefinitions.get(id).stackable == 1) amount else 1, revealTicks = FloorItems.IMMEDIATE, disappearTicks = FloorItems.NEVER)
            }
        }

        private fun stock(npc: NPC, team: String): MutableMap<String, Int> = npc.getOrPut("stealing_creation_${team}_stock") { mutableMapOf() }

        /**
         * Worth of a deposited item towards the score
         */
        fun value(id: String) = Item(id).def.cost
    }

    private val tools = mapOf("pickaxe" to Skill.Mining, "hatchet" to Skill.Woodcutting, "harpoon" to Skill.Fishing, "butterfly_net" to Skill.Hunter)
}
