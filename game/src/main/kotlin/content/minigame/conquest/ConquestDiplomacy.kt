package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.enterBattle
import content.minigame.conquest.ConquestBattle.Companion.finishConquest
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.openConquestCamera
import content.minigame.conquest.ConquestBoard.Companion.opponent
import content.minigame.conquest.ConquestBoard.Companion.opposite
import content.minigame.conquest.ConquestBoard.Companion.reopenCommands
import content.quest.joinInstance
import content.quest.setInstanceLogout
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * Ending a Conquest early: resigning, agreeing a truce, or an opponent logging out.
 * A player who logs out has ten minutes to return, meanwhile their turns run out of time and their opponent may take the victory.
 * Logging out of a staked Conquest forfeits it straight away.
 */
class ConquestDiplomacy : Script {

    init {
        // The tutorial exits with the same button
        interfaceOption("Resign", "conquest_diplomacy:resign") {
            if (!contains("conquest_battle")) {
                return@interfaceOption
            }
            if (conquestMatch?.absent != null) {
                takeVictory()
                return@interfaceOption
            }
            interfaces.sendText("conquest_diplomacy", "confirm_text", "Are you sure you wish to resign from the Conquest?")
            confirmResign(true)
        }

        interfaceOption(id = "conquest_diplomacy:confirm_yes") {
            if (contains("conquest_battle")) {
                message("Resignation accepted, please wait...")
                finishConquest(opposite(get("conquest_team", "dark")), resigned = true)
            }
        }

        interfaceOption(id = "conquest_diplomacy:confirm_no") {
            confirmResign(false)
        }

        interfaceOption("Offer Truce", "conquest_diplomacy:offer_truce") {
            if (!contains("conquest_battle")) {
                return@interfaceOption
            }
            val opponent = opponent()
            message("Truce offer sent.")
            if (conquestMatch?.absent != null) {
                // Nobody is there to answer
                return@interfaceOption
            }
            if (opponent == null) {
                // The bot never accepts, wording guessed
                message("Your opponent has declined your offer of a truce.")
            } else if (!opponent["conquest_ignore_truces", false]) {
                opponent.open("conquest_truce_offer")
            }
        }

        interfaceOption("Toggle", "conquest_diplomacy:ignore_truce") {
            toggle("conquest_ignore_truces")
        }

        interfaceOption("Ignore", "conquest_truce_offer:ignore") {
            toggle("conquest_ignore_truces")
        }

        interfaceOption("Accept", "conquest_truce_offer:accept") {
            close("conquest_truce_offer")
            if (contains("conquest_battle") && opponent() != null) {
                finishConquest(null)
            }
        }

        interfaceOption("Decline", "conquest_truce_offer:decline") {
            close("conquest_truce_offer")
            // Wording guessed
            opponent()?.message("Your opponent has declined your offer of a truce.")
        }

        interfaceOption("Take Victory", "conquest_opponent_logged_out:take_victory") {
            takeVictory()
        }

        timerStart("conquest_opponent_logout") { 1 }

        timerTick("conquest_opponent_logout") {
            if (!contains("conquest_battle") || conquestMatch?.absent == null) {
                return@timerTick Timer.CANCEL
            }
            if (inc("conquest_opponent_logout_ticks") >= RETURN_TICKS) {
                takeVictory()
                return@timerTick Timer.CANCEL
            }
            Timer.CONTINUE
        }

        playerDespawn {
            loggedOut()
        }

        playerSpawn {
            val waiting = Players.firstOrNull { it.conquestMatch?.absent == accountName && it.contains("conquest_battle") } ?: return@playerSpawn
            queue("conquest_return", 1) {
                returned(waiting)
            }
        }
    }

    /**
     * The confirmation takes the place of the resign button
     */
    private fun Player.confirmResign(show: Boolean) {
        interfaces.sendVisibility("conquest_diplomacy", "resign_layer", !show)
        interfaces.sendVisibility("conquest_diplomacy", "resign_info", !show)
        interfaces.sendVisibility("conquest_diplomacy", "confirm_layer", show)
    }

    private fun Player.takeVictory() {
        if (contains("conquest_battle") && conquestMatch?.absent != null) {
            close("conquest_opponent_logged_out")
            finishConquest(get("conquest_team", "dark"), rewards = false)
        }
    }

    private fun Player.loggedOut() {
        val match = conquestMatch ?: return
        if (match.stage != ConquestMatch.Stage.Battle || !contains("conquest_battle")) {
            return
        }
        val opponent = opponent()
        if (opponent == null) {
            // Both players have gone
            match.stage = ConquestMatch.Stage.Finished
            return
        }
        if (match.staked) {
            opponent.finishConquest(opponent["conquest_team", "dark"], resigned = true)
            return
        }
        // The opponent looks after this side until its commander returns
        for (key in sideVariables()) {
            val value: Any = get("conquest_$key") ?: continue
            opponent["conquest_bot_$key"] = value
        }
        match.absent = accountName
        // Whatever this player's troop was doing won't be finished
        opponent.clear("conquest_busy")
        opponent["conquest_opponent_logout_ticks"] = 0
        opponent["conquest_opponent_logged_out"] = true
        opponent.open("conquest_opponent_logged_out")
        opponent.softTimers.start("conquest_opponent_logout")
        if (!opponent.softTimers.contains("conquest_turn")) {
            opponent.softTimers.start("conquest_turn")
        }
    }

    /**
     * Back into the battle [waiting] is still in, with the side they left
     */
    private suspend fun Player.returned(waiting: Player) {
        val match = waiting.conquestMatch ?: return
        // The battle may have ended whilst this player was still logging in
        if (match.stage != ConquestMatch.Stage.Battle || match.absent != accountName || !waiting.contains("conquest_battle") || Players.indexed(waiting.index) !== waiting) {
            return
        }
        val instance: Int = waiting["instance"] ?: return
        match.replace(accountName, this)
        set("conquest_match", match)
        joinInstance(Region(instance))
        set("instance_offset", waiting["instance_offset", 0L])
        set("instance_logout", true)
        setInstanceLogout(lobby)
        val side = opposite(waiting["conquest_team", "dark"])
        // Their troops are still on the board
        enterBattle(side, 0, spawn = false)
        for (key in sideVariables()) {
            val value: Any = waiting.remove("conquest_bot_$key") ?: continue
            set("conquest_$key", value)
        }
        // The turn is already under way, so it is restored without its start of turn effects
        set("conquest_returning", true)
        set("conquest_turn", waiting["conquest_turn", 0])
        clear("conquest_returning")
        for (key in listOf("conquest_turn_ticks", "conquest_actions", "conquest_obstacles", "conquest_turn_time_remaining", "conquest_current_team", "conquest_phase")) {
            val value: Any = waiting[key] ?: continue
            set(key, value)
        }
        match.absent = null
        waiting.softTimers.stop("conquest_opponent_logout")
        waiting["conquest_opponent_logged_out"] = false
        waiting.close("conquest_opponent_logged_out")
        delay(2)
        tele(boardTile(2668, 9051))
        delay(1)
        if (side == "dark") {
            openConquestCamera(boardTile(2668, 9045))
        } else {
            openConquestCamera(boardTile(2668, 9056), yaw = 1024)
        }
        reopenCommands()
        val playerTurn = get("conquest_current_team", "dark") == side
        set("conquest_my_turn", playerTurn)
        interfaces.sendVisibility("conquest_turn_options", "buttons_layer", playerTurn)
        interfaces.sendVisibility("conquest_turn_options", "opponent_layer", !playerTurn)
    }

    private fun sideVariables(): List<String> {
        val commands = Tables.get("conquest_commands").rows().map { it.stringId.substringAfterLast(".") }
        return listOf("command_points") + commands.map { "cooldown_$it" } + (1..4).map { "command_$it" }
    }

    companion object {
        private val lobby = Tile(2630, 9051)
        private const val RETURN_TICKS = 1000
    }
}
