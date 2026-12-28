package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.random

/**
 * Three rows of four tiles where only one in each row isn't a trap
 */
class SuspiciousGrooves : Script {

    init {
        objectOperate("Investigate", "suspicious_grooves_##_*") { (target) ->
            anim("human_pickupfloor")
            delay(1)
            if (trapped(target)) {
                target.anim("investigate_grooves_trap")
                message("It definitely looks like there is a trap here. You set it off from a distance.")
            } else {
                message("There's definitely no trap here.")
            }
            investigated(target)
        }

        objectOperate("Step-onto", "suspicious_grooves_investigated_##_*") { (target) ->
            walkOverDelay(target.tile)
        }

        objectOperate("Step-onto", "suspicious_grooves_##_*") { (target) ->
            val direction = target.tile.delta(tile).toDirection()
            walkOverDelay(target.tile)
            if (!trapped(target)) {
                investigated(target)
                return@objectOperate
            }
            target.anim("investigate_grooves_trap")
            message("The trap gets you.")
            anim("trap_knock_back", delay = 11)
            exactMove(target.tile.add(direction), delay = 60, direction = direction.inverse(), startDelay = 30)
            investigated(target)
            delay(2)
            puzzleDamage(30..35)
        }
    }

    // TODO 634 doesn't have the triggered and disarmed tiles used by the recordings
    private fun investigated(target: GameObject) {
        target.replace(target.id.replace("suspicious_grooves", "suspicious_grooves_investigated"))
    }

    private fun Player.trapped(target: GameObject): Boolean {
        val room = dungeonMap?.room(target.tile) ?: return false
        val index = target.id.removePrefix("suspicious_grooves_").substringBefore("_").toInt() - 1
        val row = index / 4
        return index % 4 != (room.state shr (row * 2) and 0x3)
    }

    companion object {
        fun spawn(room: DungeonRoom) {
            // Column of the safe tile, two bits per row
            room.state = random.nextInt(64)
        }
    }
}
