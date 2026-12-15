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
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Items deposited at the base's table count towards the depositor's score and are stored on the tables around it,
 * where anyone on the team can take them, lowering their own score.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Depositing
 */
class BaseTables : Script {

    init {
        objectOperate("Deposit-all", "stealing_creation_deposit_table") {
            depositAll()
        }

        itemOnObjectOperate(obj = "stealing_creation_deposit_table") { (_, item) ->
            deposit(item.id, inventory.count(item.id))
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
        val amount = if (ItemDefinitions.get(id).stackable == 1) intEntry("How many would you like to take?") else 1
        val taken = amount.coerceAtMost(stock.getOrDefault(id, 0))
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

    private fun crate(id: String): String? = Tables.get("stealing_creation_crates").rows().firstOrNull { id in it.itemList("items") }?.stringId?.substringAfterLast('.')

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
        }

        private fun stock(npc: NPC, team: String): MutableMap<String, Int> = npc.getOrPut("stealing_creation_${team}_stock") { mutableMapOf() }

        /**
         * Worth of a deposited item towards the score
         */
        private fun value(id: String) = Item(id).def.cost
    }

    private val tools = listOf("pickaxe", "hatchet", "harpoon", "butterfly_net")
}
