package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * "Once the paint is bought, it can be used an unlimited amount of times. To re-colour an item, it must first be cleaned with
 * a cleaning cloth" https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Weapons
 */
class EggPaint : Script {
    init {
        for (weapon in WEAPONS) {
            for (colour in COLOURS) {
                itemOnItem("cleaning_cloth", "${weapon}_$colour") { _, painted, _, slot ->
                    if (inventory.replace(slot, painted.id, weapon)) {
                        message("You clean the paint off.") // TODO proper message
                    }
                }
            }
        }
    }

    companion object {
        private const val COST = 50
        private val WEAPONS = listOf("abyssal_whip", "dark_bow")
        private val COLOURS = listOf("yellow", "blue", "white", "green")

        suspend fun buy(player: Player, colour: String) {
            if (!player["penance_paint_$colour", false]) {
                val role = AssaultRewards.spend(player, COST) ?: return
                player.dec("barbarian_assault_${role}_points", COST)
                player["penance_paint_$colour"] = true
                return
            }
            val slot = player.inventory.items.indexOfFirst { it.id in WEAPONS }
            if (slot == -1) {
                player.message("You need to have an abyssal whip or a dark bow with you.") // TODO proper message
                return
            }
            val weapon = player.inventory[slot].id
            player.inventory.replace(slot, weapon, "${weapon}_$colour")
        }
    }
}
