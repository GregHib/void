package content.entity.player.effect.energy

import content.minigame.fist_of_guthix.fogMatch
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.sendRunEnergy
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Interpolation
import world.gregs.voidps.engine.timer.Timer

const val MAX_RUN_ENERGY = 10000

fun Player.energyPercent() = (runEnergy / MAX_RUN_ENERGY.toDouble() * 100).toInt()

var Player.runEnergy: Int
    get() = this["energy", MAX_RUN_ENERGY]
    set(value) {
        this["energy"] = value.coerceIn(0, MAX_RUN_ENERGY)
        softTimers.startIfAbsent("energy_restore")
        sendRunEnergy(energyPercent())
    }

class Energy : Script {

    init {
        playerSpawn {
            if (runEnergy < MAX_RUN_ENERGY) {
                softTimers.start("energy_restore")
            }
        }

        moved {
            if (visuals.runStep == -1 || get("last_energy_drain", -1) == GameLoop.tick || get("magic_carpet", false) || !energyDrain) {
                return@moved
            }
            set("last_energy_drain", GameLoop.tick)
            if (visuals.runStep != -1 && !get("god_mode", false) && !infiniteRunEnergy) {
                runEnergy -= getDrainAmount(this)
                walkWhenOutOfEnergy(this)
            }
        }

        timerTick("energy_restore") {
            if (runEnergy >= MAX_RUN_ENERGY) {
                return@timerTick Timer.CANCEL
            }
            // Energy only recovers when not running; drains the tick before restores run
            if (get("last_energy_drain", -1) == GameLoop.tick - 1) {
                return@timerTick Timer.CONTINUE
            }
            runEnergy += getRestoreAmount(this)
            return@timerTick Timer.CONTINUE
        }
    }

    fun getRestoreAmount(player: Player): Int {
        val agility = player.levels.get(Skill.Agility)
        // https://www.tip.it/runescape/pages/view/fist_of_guthix.htm
        val multiplier = if (player.fogMatch != null && player.tile in Areas["fist_of_guthix_charge_28"]) 3 else 1
        // Approximations based on wiki
        return when (player["movement", "walk"]) {
            "rest" -> Interpolation.interpolate(agility, 168, 310, 1, 99)
            "music" -> Interpolation.interpolate(agility, 240, 400, 1, 99)
            else -> Interpolation.interpolate(agility, 27, 157, 1, 99) * multiplier
        }
    }

    fun getDrainAmount(player: Player): Int {
        val weight = player["weight", 0.0].toInt().coerceIn(0, 64)
        var decrement = 67 + ((67 * weight) / 64)
        if (player.hasClock("hamstring")) {
            decrement *= 4
        }
        return decrement
    }

    fun walkWhenOutOfEnergy(player: Player) {
        if (player.runEnergy == 0) {
            player["movement"] = "walk"
            player.running = false
        }
    }

    private companion object {
        val energyDrain by Settings.bool("players.energy.drain", true)
        val infiniteRunEnergy by Settings.bool("world.players.infiniteRunEnergy", false)
    }
}
