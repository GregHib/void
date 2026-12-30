package content.achievement

import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class ArdougneCloak : Script {

    init {
        itemOption("Teleport", "ardougne_cloak_1") {
            monastery()
        }

        itemOption("Kandarin Monastery", "ardougne_cloak_#", "worn_equipment") {
            monastery()
        }

        itemOption("Teleports", "ardougne_cloak_#") { (item) ->
            choice("Where would you like to go?") {
                option("Kandarin Monastery") {
                    monastery()
                }
                option("Ardougne Farm") {
                    farm(item.id)
                }
                option("Nowhere.")
            }
        }

        itemOption("Ardougne Farm", "ardougne_cloak_#", "worn_equipment") { (item) ->
            farm(item.id)
        }

        itemOption("Summoning-restore", "ardougne_cloak_4", "*") {
            restoreSummoning()
        }

        teleportRemoveItems("ardougne_farm") { cloak ->
            if (cloak == "ardougne_cloak_4" || useDailyPerk("ardougne_farm_teleport", 1)) {
                return@teleportRemoveItems true
            }
            message("You have already used your teleport to the farm today.") // TODO proper message
            false
        }
    }

    private fun Player.monastery() {
        Teleport.teleport(this, "ardougne_monastery_teleport", "ardougne_monastery")
    }

    private fun Player.farm(cloak: String) {
        Teleport.teleport(this, "ardougne_farm_teleport", "ardougne_farm", spell = cloak)
    }

    private fun Player.restoreSummoning() {
        if (levels.getOffset(Skill.Summoning) >= 0) {
            message("You already have full Summoning points.") // TODO proper message
            return
        }
        if (!useDailyPerk("ardougne_cloak_summoning", 1)) {
            message("You have already restored your Summoning points today.") // TODO proper message
            return
        }
        levels.clear(Skill.Summoning)
        gfx("ardougne_cloak_summoning_restore")
        message("You restore your Summoning points.") // TODO proper message
    }
}
