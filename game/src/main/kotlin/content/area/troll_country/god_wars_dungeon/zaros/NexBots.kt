package content.area.troll_country.god_wars_dungeon.zaros

import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.isStandIn
import content.entity.player.bank.BankDeposit
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue

/**
 * What the bots standing in for players against Nex need outside of [content.bot.behaviour.action.BotFightNex]
 */
class NexBots : Script {

    init {
        adminCommand("nex_loadout", desc = "Bank everything you have on you and get the gear, supplies and pack yak bots use against Nex", handler = ::loadout)

        playerDeath {
            if (isStandIn && tile in Areas["nex_chamber"]) {
                // Out until the next kill
                this["nex_bot_sit_out"] = true
            }
        }
    }

    private suspend fun loadout(player: Player, @Suppress("UNUSED_PARAMETER") args: List<String>) {
        for (carried in listOf(player.inventory, player.equipment)) {
            for (index in carried.indices) {
                val item = carried[index]
                if (item.isNotEmpty()) {
                    BankDeposit.deposit(player, carried, item, item.amount, index, check = false)
                }
            }
            if (!carried.isEmpty()) {
                return
            }
        }
        LoadoutDefinitions.get("nex_ranger").equip(player)
        if (player.follower == null) {
            InterfaceApi.itemOption(player, ItemOption(Item("pack_yak_pouch"), player.inventory.indexOf("pack_yak_pouch"), "inventory", "Summon"))
        }
        // Familiars take a couple of ticks to arrive
        player.queue("nex_loadout", 3) {
            if (follower?.id == "pack_yak_familiar") {
                LoadoutDefinitions.get("nex_pack_yak").fillFamiliar(this)
            }
        }
    }
}
