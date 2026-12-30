package content.area.kandarin.catherby

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Pet fish are caught from the tanks in Harry's shop.
 */
class Aquarium : Script {

    init {
        objectOperate("Fish-in", "aquarium_catherby") {
            fish()
        }

        itemOnObjectOperate("tiny_net", "aquarium_catherby") {
            fish()
        }
    }

    private suspend fun Player.fish() {
        if (!inventory.contains("tiny_net")) {
            message("You see some tiny fish swimming around... but how to catch them?")
            return
        }
        if (!inventory.contains("fishbowl_seaweed")) {
            message("You need something to put your catch in!")
            return
        }
        // TODO sources disagree on whether a level is needed: https://runescape.wiki/w/Tiny_net?oldid=3567234
        if (!has(Skill.Fishing, 10, message = true)) {
            return
        }
        message("You wave the net around...")
        anim("fish_small_fishing_net") // TODO unconfirmed animation and timing
        delay(3)
        clearAnim()
        val fish = catch()
        if (!inventory.replace("fishbowl_seaweed", "fishbowl_$fish")) {
            return
        }
        exp(Skill.Fishing, 1.0)
        val name = when (fish) {
            "red" -> "Spinefish"
            "green" -> "Greenfish"
            else -> "Bluefish"
        }
        message("...and you catch a Tiny $name!")
    }

    /**
     * At level 99 bluefish and greenfish are 40% each and spinefish 20%, which need level 70
     * https://x.com/JagexAsh/status/644082134546804736
     * https://oldschool.runescape.wiki/w/Pet_fish#Fishing_chance
     */
    private fun Player.catch(): String {
        val level = levels.get(Skill.Fishing)
        val experienced = level >= 70
        return when {
            experienced && Level.success(level, 51..51) -> "red"
            Level.success(level, if (experienced) 128..128 else 25..112) -> "green"
            else -> "blue"
        }
    }
}
