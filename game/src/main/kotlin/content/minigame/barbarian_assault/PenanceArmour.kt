package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * "Wearing the full set of armour will make the player's prayer points increase automatically at a rate of 30 points per
 * minute" https://runescape.wiki/w/Penance_armour?oldid=4934459, out of 990 at level 99. Three levels a minute is also what it
 * takes to do as the page says and keep Rapid Heal going with more than +4 prayer bonus
 */
class PenanceArmour : Script {
    init {
        playerSpawn {
            check(this)
        }

        for (slot in listOf(EquipSlot.Hat, EquipSlot.Chest, EquipSlot.Legs, EquipSlot.Hands, EquipSlot.Feet)) {
            slotChanged("worn_equipment", slot) {
                check(this)
            }
        }

        // Dying stops it
        levelChanged(Skill.Prayer) { _, _, _ ->
            check(this)
        }

        timerStart("penance_armour") { TICKS }

        timerTick("penance_armour") {
            // "The boost will be lost when the first prayer restore occurs"
            if (levels.getOffset(Skill.Prayer) > 0) {
                levels.clear(Skill.Prayer)
            } else {
                levels.restore(Skill.Prayer, RESTORED)
            }
            Timer.CONTINUE
        }
    }

    private fun check(player: Player) {
        if (complete(player)) {
            player.softTimers.startIfAbsent("penance_armour")
        } else {
            player.softTimers.stop("penance_armour")
        }
    }

    private fun complete(player: Player) = player.equipped(EquipSlot.Hat).id in HATS &&
        player.equipped(EquipSlot.Chest).id == "fighter_torso" &&
        player.equipped(EquipSlot.Legs).id == "penance_skirt" &&
        player.equipped(EquipSlot.Hands).id.startsWith("penance_gloves") &&
        player.equipped(EquipSlot.Feet).id == "runner_boots"

    companion object {
        private const val TICKS = 33
        private const val RESTORED = 1
        private val HATS = setOf("fighter_hat", "ranger_hat", "runner_hat", "healer_hat")
    }
}
