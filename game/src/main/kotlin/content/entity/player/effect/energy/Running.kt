package content.entity.player.effect.energy

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendRunEnergy
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Rest
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType

class Running : Script {

    init {
        interfaceOpened("energy_orb") {
            sendRunEnergy(energyPercent())
            // The orb's option depends on varp 173, which isn't sent while it holds its default,
            // so an orb revealed later would otherwise show a stale run mode.
            sendVariable("movement")
        }

        interfaceOption(option = "Turn Run mode on", id = "energy_orb:*") {
            toggleRunMode()
        }

        interfaceOption("Toggle Run", "options:run") {
            toggleRunMode()
        }
    }

    private fun Player.toggleRunMode() {
        if (mode is Rest) {
            val walking = get("movement_temp", "walk") == "walk"
            toggleRun(this, !walking)
            set("movement_temp", if (walking) "run" else "walk")
            mode = EmptyMode
            return
        }
        toggleRun(this, running)
    }

    fun toggleRun(player: Player, run: Boolean) {
        val energy = player.energyPercent()
        if (energy == 0) {
            player.message("You don't have enough energy left to run!", ChatType.Filter)
        }
        player.running = !run && energy > 0
    }
}
