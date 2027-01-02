package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * "The traps are not terribly well built, so after killing two runners it will need to be repaired"
 * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
 */
class RunnerTraps : Script {
    init {
        objectOperate("Fix", "runner_trap_used,runner_trap_broken") { (target) ->
            repair(this, target)
        }

        itemOnObjectOperate("hammer,logs", "runner_trap_used,runner_trap_broken") { (target) ->
            repair(this, target)
        }
    }

    private suspend fun repair(player: Player, target: GameObject) {
        val wave = player.penanceWave ?: return
        if (!canBuild(player, wave)) {
            return
        }
        player.anim("runner_trap_repair")
        player.sound("runner_trap_repair")
        player.delay(REPAIR_TICKS)
        if (wave.over || wave.traps.getValue(target.tile) >= CHARGES || !player.inventory.remove("logs")) {
            return
        }
        wave.traps[target.tile] = CHARGES
        update(target.tile, CHARGES)
        player.message("You fixed the Penance runner trap.") // https://youtu.be/6r_1oR4SFFY?t=252
    }

    companion object {
        const val CHARGES = 2
        const val REPAIR_TICKS = 3 // https://youtu.be/6r_1oR4SFFY?t=246
        private val STAGES = listOf("runner_trap_broken", "runner_trap_used", "runner_trap")

        /**
         * "Defenders need the hammer spawn to repair the trap. At this time, the hammer in the toolbelt is unable to perform
         * this task" https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
         */
        fun canBuild(player: Player, wave: PenanceWave): Boolean {
            if (wave.role(player) != "defender") {
                player.message("Only the Defender can build things here.") // TODO proper message
                return false
            }
            if (!player.inventory.contains("hammer")) {
                player.message("You need a hammer to fix traps.") // https://youtu.be/6r_1oR4SFFY?t=66
                return false
            }
            if (!player.inventory.contains("logs")) {
                player.message("You need ordinary logs to fix traps.") // https://youtu.be/uZLw2UKfUds?t=56
                return false
            }
            return true
        }

        /**
         * A trap about to break still kills everything that has set it off
         */
        fun spring(wave: PenanceWave, trap: Tile, runners: Int) {
            val charges = (wave.traps.getValue(trap) - runners).coerceAtLeast(0)
            wave.traps[trap] = charges
            val obj = update(trap, charges) ?: return
            obj.anim("runner_trap_attack")
            areaSound("runner_trap_attack", trap, radius = 10)
            if (charges == 0) {
                // https://youtu.be/6r_1oR4SFFY?t=162
                wave.team.message("A Penance Runner broke the trap to the ${if (wave.local(trap).x > 32) "east" else "west"}!")
            }
        }

        private fun update(trap: Tile, charges: Int): GameObject? {
            val current = GameObjects.getLayer(trap, ObjectLayer.GROUND_DECORATION) ?: return null
            if (current.id == STAGES[charges]) {
                return current
            }
            return current.replace(STAGES[charges])
        }
    }
}
