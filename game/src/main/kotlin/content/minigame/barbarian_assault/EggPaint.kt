package content.minigame.barbarian_assault

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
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

        /**
         * Wording from https://youtu.be/Yr3-s-49-Ok?t=39
         */
        suspend fun buy(player: Player, colour: String) {
            if (!player["penance_paint_$colour", false]) {
                val role = AssaultRewards.spend(player, COST, "Which points") ?: return
                player.dec("barbarian_assault_${role}_points", COST)
                player["penance_paint_$colour"] = true
                player.statement("The painting option has been unlocked! You can use it as many times as you want for free.")
                player.open("barbarian_assault_rewards")
                return
            }
            val slot = player.inventory.items.indexOfFirst { it.id in WEAPONS }
            if (slot == -1) {
                player.message("You need to be carrying an abyssal whip or a dark bow in order to have it painted.")
                return
            }
            val weapon = player.inventory[slot].id
            if (player.choice(listOf("Yes please", "No thanks"), "Do you want to colour your ${weapon.toTitleCase()} $colour?") != 1) {
                return
            }
            val painted = "${weapon}_$colour"
            if (!player.inventory.replace(slot, weapon, painted)) {
                return
            }
            player.item(painted, "Commander Connad painted your weapon using the yolk of a penance egg.")
            player.npc<Neutral>("commander_connad_barbarian_outpost", "If you want to remove the dye, you can always use a cleaning cloth, which is silk soaked in Karamja rum.")
        }
    }
}
