package content.minigame.fishing_trawler

import content.entity.player.bank.BankDeposit
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.drop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInterfaceSettings
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.swap
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.type.random

/**
 * A crew member's share of the trip, waiting for them in the net at Port Khazard
 */
class TrawlerCatch : Script {

    init {
        objectOperate("Inspect", "fishing_trawler_net_catch") {
            if (catch.isEmpty()) {
                player<Neutral>("I'd better not steal other people's fish!")
                return@objectOperate
            }
            anim("human_pickupfloor")
            sendInventory(catch)
            open("fishing_trawler_catch")
        }

        interfaceOpened("fishing_trawler_catch") { id ->
            val items = InterfaceDefinitions.getComponent(id, "items") ?: return@interfaceOpened
            sendInterfaceSettings(items.id, 0, catch.size, ITEM_SETTINGS)
            for (component in listOf("deposit_box", "deposit_text")) {
                sendInterfaceSettings(InterfaceDefinitions.getComponent(id, component)?.id ?: continue, -1, -1, DROP_TARGET)
            }
        }

        interfaceOption("Withdraw", "fishing_trawler_catch:items") {
            withdraw(it.itemSlot, 1)
        }

        interfaceOption("Withdraw-All", "fishing_trawler_catch:items") {
            withdraw(it.itemSlot, Int.MAX_VALUE)
        }

        interfaceOption("Examine", "fishing_trawler_catch:items") {
            message(catch.getOrNull(it.itemSlot)?.def?.getOrNull<String>("examine") ?: return@interfaceOption)
        }

        interfaceSwap("fishing_trawler_catch:items", "fishing_trawler_catch:items") { _, _, fromSlot, toSlot ->
            catch.swap(fromSlot, toSlot)
        }

        interfaceSwap("fishing_trawler_catch:items", "fishing_trawler_catch:deposit_*") { _, _, fromSlot, _ ->
            val item = catch.getOrNull(fromSlot) ?: return@interfaceSwap
            if (item.isNotEmpty()) {
                BankDeposit.deposit(this, catch, item, item.amount, fromSlot, check = false)
                refresh()
            }
        }

        interfaceOption("Close", "fishing_trawler_catch:close") {
            close("fishing_trawler_catch")
        }

        interfaceClosed("fishing_trawler_catch") {
            // As the interface warns
            for (item in catch.items) {
                repeat(item.amount) {
                    drop(tile, item.id)
                }
            }
            catch.clear()
        }
    }

    private fun Player.withdraw(slot: Int, amount: Int) {
        val item = catch.getOrNull(slot) ?: return
        if (item.isEmpty()) {
            return
        }
        val requested = amount.coerceAtMost(item.amount)
        var moved = 0
        catch.transaction {
            moved = moveToLimit(item.id, requested, this@withdraw.inventory)
        }
        if (moved < requested) {
            message("You don't have enough inventory space.")
        }
        refresh()
    }

    private fun Player.refresh() {
        sendInventory(catch)
        if (catch.isEmpty()) {
            close("fishing_trawler_catch")
        }
    }

    companion object {
        // Withdraw, Withdraw-All and Examine, draggable anywhere on the interface and onto each other
        private const val DROP_TARGET = 1 shl 21
        private const val ITEM_SETTINGS = (1 shl 1) or (1 shl 2) or (1 shl 10) or (2 shl 18) or DROP_TARGET

        private val FISH_CHANCE = 150..200

        private val Player.catch: Inventory
            get() = inventories.inventory("trawler_rewardinv")

        /**
         * Whatever was left in the net is gone once it's back in the sea
         */
        fun discard(player: Player) {
            player.catch.clear()
        }

        /**
         * Rolls what each of a [player]'s share of [fish] turned out to be, along with some junk.
         * Experience is given for all of it no matter what the player goes on to take.
         * https://runescape.wiki/w/Fishing_Trawler?oldid=3802035
         */
        fun land(player: Player, fish: Int) {
            if (fish <= 0) {
                return
            }
            val level = player.levels.get(Skill.Fishing)
            val available = Tables.get("fishing_trawler_fish").rows().filter { level >= it.int("level") }
            var experience = 0
            repeat(fish) {
                val row = available.firstOrNull { Level.success(level, FISH_CHANCE) } ?: available.lastOrNull() ?: return@repeat
                player.catch.add(row.rowId)
                experience += row.int("xp")
            }
            // https://oldschool.runescape.wiki/w/Fishing_Trawler?oldid=15438764#Fish
            val junk = when (random.nextInt(100)) {
                in 0 until 16 -> 2
                in 16 until 53 -> 1
                else -> 0
            }
            repeat(junk) {
                player.catch.add(Tables.get("fishing_trawler_junk").rows().random(random).rowId)
                // https://runescape.wiki/w/Broken_arrow?oldid=3920405
                experience += 50
            }
            player.exp(Skill.Fishing, experience / 10.0)
        }
    }
}
