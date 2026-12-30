package content.achievement

import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class FaladorShield : Script {

    init {
        itemOption("Prayer-restore", "falador_shield_#", "*") { (item) ->
            restorePrayer(item.id)
        }

        itemOption("Emote", "falador_shield_#", "worn_equipment") { (item) ->
            anim("${item.id}_emote")
            gfx("${item.id}_emote")
        }

        itemOption("Find-mole", "falador_shield_4", "worn_equipment") {
            val lair = Areas["giant_mole_lair"]
            if (tile !in lair) {
                message("You need to be in the giant mole's lair to do that.") // TODO proper message
                return@itemOption
            }
            val mole = NPCs.firstOrNull { it.id == "giant_mole" && it.tile in lair && !it.dead && !it.hide }
            if (mole == null) {
                message("Your shield can't find the giant mole.") // TODO proper message
                return@itemOption
            }
            // TODO proper message
            message("Your shield points to the ${mole.tile.delta(tile).toDirection().name.toLowerSpaceCase()}.")
        }
    }

    /**
     * Restores a quarter of Prayer points with the first shield, half with the second and all of them with the others
     */
    private fun Player.restorePrayer(shield: String) {
        if (levels.getOffset(Skill.Prayer) >= 0) {
            message("You already have full Prayer points.") // TODO proper message
            return
        }
        if (!useDailyPerk("falador_shield_prayer", if (shield == "falador_shield_4") 2 else 1)) {
            message("Your shield has already restored your Prayer points today.") // TODO proper message
            return
        }
        val multiplier = when (shield) {
            "falador_shield_1" -> 0.25
            "falador_shield_2" -> 0.5
            else -> 1.0
        }
        levels.restore(Skill.Prayer, multiplier = multiplier)
        gfx("falador_shield_restore")
        message("Your shield restores your Prayer points.") // TODO proper message
    }
}
