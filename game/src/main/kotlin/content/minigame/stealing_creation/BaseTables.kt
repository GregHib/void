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
        taken("*_class_*,*_stealing_creation_*") { item ->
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
     * Deposits everything except the best tool carried for each gathering skill
     */
    private fun Player.depositAll() {
        val keep = tools.mapNotNull { tool -> (5 downTo 1).map { "${tool}_class_$it" }.firstOrNull { inventory.contains(it) } }.toSet()
        val items = inventory.items.filter { it.isNotEmpty() && it.id !in keep }.map { it.id }.distinct()
        if (items.none { crate(it) != null }) {
            message("You have nothing to deposit.") // TODO proper message
            return
        }
        for (id in items) {
            deposit(id, inventory.count(id))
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
        val available = Tables.itemList("stealing_creation_crates.$crate.items").filter { stock.getOrDefault(it, 0) > 0 }.reversed()
        if (available.isEmpty()) {
            message("There's nothing on this table.") // TODO proper message
            return
        }
        val id = pick(available, stock) ?: return
        val amount = if (stock.getValue(id) > 1) intEntry("How many would you like to take?") else 1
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
     * Asks which of [available] to take, a page at a time when there are more kinds than a dialogue can list
     */
    private suspend fun Player.pick(available: List<String>, stock: Map<String, Int>): String? {
        if (available.size == 1) {
            return available.first()
        }
        var offset = 0
        while (true) {
            val paged = available.size > OPTIONS
            val shown = available.drop(offset).take(if (paged) OPTIONS - 1 else OPTIONS)
            val labels = shown.map { "${ItemDefinitions.get(it).name} (${stock.getValue(it)})" }
            val index = choice(if (paged) labels + "More..." else labels)
            if (!paged || index <= shown.size) {
                return shown.getOrNull(index - 1)
            }
            offset = if (offset + shown.size >= available.size) 0 else offset + shown.size
        }
    }

    companion object {
        private const val OPTIONS = 5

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
        private fun value(id: String) = Item(id).def.cost
    }

    private val tools = listOf("pickaxe", "hatchet", "harpoon", "butterfly_net")
}
