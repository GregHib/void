package content.minigame.conquest

import content.entity.world.music.playTrack
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.clearHighlights
import content.minigame.conquest.ConquestBoard.Companion.closeConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.combat
import content.minigame.conquest.ConquestBoard.Companion.enemiesInRange
import content.minigame.conquest.ConquestBoard.Companion.highlight
import content.minigame.conquest.ConquestBoard.Companion.highlightMoves
import content.minigame.conquest.ConquestBoard.Companion.inRange
import content.minigame.conquest.ConquestBoard.Companion.moveTroop
import content.minigame.conquest.ConquestBoard.Companion.movementTiles
import content.minigame.conquest.ConquestBoard.Companion.openConquestCamera
import content.minigame.conquest.ConquestBoard.Companion.openConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.opposite
import content.minigame.conquest.ConquestBoard.Companion.reopenCommands
import content.minigame.conquest.ConquestBoard.Companion.selectTroop
import content.minigame.conquest.ConquestBoard.Companion.selectedTroop
import content.minigame.conquest.ConquestBoard.Companion.showTroopDetails
import content.minigame.conquest.ConquestBoard.Companion.spawnTroop
import content.minigame.conquest.ConquestBoard.Companion.startTurn
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.quest.clearInstance
import content.quest.setInstanceLogout
import content.quest.smallInstance
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * A Conquest battle: players take turns selecting one troop to move and attack with until one side has no troops left.
 * The player commands the dark side from the south of the board against the [ConquestBot] commanding the light side.
 * TODO battles against other players from the challenge and auto-matching chambers
 */
class ConquestBattle : Script {

    init {
        adminCommand("conquest", desc = "Start a Conquest against a bot") {
            if (contains("conquest_tutorial") || contains("conquest_battle")) {
                message("You are already in a Conquest.")
                return@adminCommand
            }
            startBattle()
        }

        variableSet("conquest_turn") { _, _, _ ->
            if (contains("conquest_battle")) {
                turnStarted()
            }
        }

        timerStart("conquest_turn") { 1 }

        timerTick("conquest_turn") { turnTick() }

        npcApproach("Select", "conq_*_dark,conq_*_light") { (target) ->
            select(target)
        }

        npcApproach("Details", "conq_*") { (target) ->
            if (contains("conquest_battle")) {
                showTroopDetails(target)
            }
        }

        npcApproach("Attack", "conq_*_dark,conq_*_light") { (target) ->
            attack(target)
        }

        interfaceOption("End Phase", "conquest_turn_options:end_phase") {
            endPhase()
        }

        interfaceOption("End Turn", "conquest_turn_options:end_turn") {
            if (yourTurn()) {
                passTurn()
            }
        }

        interfaceOption("Resign", "conquest_diplomacy:resign") {
            if (!contains("conquest_battle")) {
                return@interfaceOption
            }
            interfaces.sendText("conquest_diplomacy", "confirm_text", "Are you sure you want to resign?") // TODO proper message
            interfaces.sendVisibility("conquest_diplomacy", "confirm_layer", true)
        }

        interfaceOption(id = "conquest_diplomacy:confirm_yes") {
            if (contains("conquest_battle")) {
                endBattle(won = false)
            }
        }

        interfaceOption(id = "conquest_diplomacy:confirm_no") {
            interfaces.sendVisibility("conquest_diplomacy", "confirm_layer", false)
        }

        interfaceOption("Offer Truce", "conquest_diplomacy:offer_truce") {
            if (contains("conquest_battle")) {
                // TODO truces, the bot never accepts
                message("Your opponent has declined your offer of a truce.") // TODO proper message
            }
        }
    }

    private suspend fun Player.startBattle() {
        val squad = squad()
        if (squad.isEmpty()) {
            message("You need to recruit some troops from Knight Dorian first.") // TODO proper message
            return
        }
        smallInstance(Region(10637), levels = 2)
        setInstanceLogout(lobby)
        delay(1)
        tele(boardTile(2668, 9051))
        // Hides the player from everyone including themselves, except staff (rights >= 2) who always see players
        appearance.hidden = true
        flagAppearance()
        playTrack("conflict_avoidant") // TODO guessed, the tutorial's track
        set("conquest_battle", true)
        set("conquest_bot", "light")
        set("conquest_camera_limits", 0)
        for (row in Tables.get("conquest_default_commands").rows()) {
            set("conquest_bot_${row.stringId.substringAfterLast(".")}", row.string("command"))
        }
        set("conquest_command_points", START_POINTS)
        set("conquest_bot_command_points", START_POINTS)
        openConquestInterfaces("dark")
        interfaces.sendVisibility("conquest_diplomacy", "confirm_layer", false)
        for ((troop, position) in squad) {
            spawnTroop("conq_${troop}_dark", 2659 + (position - 1) % 20, 9043 - (position - 1) / 20, "dark")
        }
        for (row in Tables.get("conquest_default_squad").rows()) {
            val position = row.int("position")
            spawnTroop("conq_${row.string("troop")}_light", 2678 - (position - 1) % 20, 9058 + (position - 1) / 20, "light")
        }
        // The camera centres on the player's position as the client knows it, so wait for the teleport to arrive
        delay(1)
        openConquestCamera(boardTile(2668, 9045))
        reopenCommands()
        // TODO who goes first is unknown
        startTurn("dark")
    }

    /**
     * The squad's troops and their formation squares 1-60, numbered left to right from the formation board's top row,
     * which is the side's front row facing the opponent.
     */
    private fun Player.squad(): List<Pair<String, Int>> {
        val troops = (1..10).map { get("conquest_troop_$it", "none") to get("conquest_position_$it", 0) }.filter { it.first != "none" }
        val taken = troops.map { it.second }.toMutableSet()
        return troops.map { (troop, position) ->
            if (position != 0) {
                return@map troop to position
            }
            // TODO guessed, unplaced troops fill the first free squares
            val free = (1..60).first { it !in taken }
            taken.add(free)
            troop to free
        }
    }

    private fun Player.turnStarted() {
        clear("conquest_selected")
        clear("conquest_busy")
        clearHighlights()
        set("conquest_turn_time_remaining", TURN_TICKS)
        softTimers.start("conquest_turn")
    }

    private fun Player.turnTick(): Int {
        if (!contains("conquest_battle")) {
            return Timer.CANCEL
        }
        if (get("conquest_busy", false)) {
            return Timer.CONTINUE
        }
        val remaining = dec("conquest_turn_time_remaining")
        if (remaining > 0) {
            return Timer.CONTINUE
        }
        if (yourTurn()) {
            message("You have run out of time for this turn.") // TODO proper message
            passTurn()
        }
        return Timer.CANCEL
    }

    private fun Player.select(troop: NPC) {
        if (!yourTurn()) {
            return
        }
        val phase: String = get("conquest_phase", "selection")
        when {
            troop["conquest_side", ""] != get("conquest_team", "dark") -> return
            phase != "selection" && phase != "movement" -> wrong("You can only select a troop during the Selection phase.")
            troop["conquest_chastised", false] -> wrong("That troop has been chastised and can't act this turn.") // TODO proper message
            else -> {
                clearHighlights()
                selectTroop(troop)
                highlightMoves(troop)
            }
        }
    }

    private fun Player.attack(target: NPC) {
        if (!yourTurn()) {
            return
        }
        val troop = selectedTroop()
        val phase: String = get("conquest_phase", "selection")
        when {
            target["conquest_side", ""] == get("conquest_team", "dark") -> return
            troop == null -> wrong("You need to select a troop to attack with first.") // TODO proper message
            phase != "movement" && phase != "combat" -> wrong("Your troop has already attacked this turn.") // TODO proper message
            !inRange(troop, target) -> wrong("That troop is not within your troop's attack range.") // TODO proper message
            else -> {
                // A valid attack order skips the rest of the Movement phase
                set("conquest_busy", true)
                clearHighlights()
                set("conquest_phase", "combat")
                queue("conquest_combat") {
                    combat(troop, target)
                    set("conquest_phase", "rally")
                    clear("conquest_busy")
                    battleOver()
                }
            }
        }
    }

    private fun Player.endPhase() {
        if (!yourTurn()) {
            return
        }
        when (get("conquest_phase", "selection")) {
            "selection" -> wrong("You need to select a troop before ending the Selection phase.") // TODO proper message
            "movement" -> {
                clearHighlights()
                combatPhase()
            }
            "combat" -> {
                clearHighlights()
                set("conquest_phase", "rally")
            }
            else -> passTurn()
        }
    }

    private fun Player.passTurn() {
        clear("conquest_selected")
        clearHighlights()
        startTurn(opposite(get("conquest_team", "dark")))
    }

    companion object {
        private val lobby = Tile(2630, 9051)
        private const val START_POINTS = 100 // TODO guessed, the tutorial's
        private const val TURN_TICKS = 100 // TODO guessed
        private const val END_TICKS = 4

        fun Player.conquestBattleClick(tile: Tile) {
            if (!yourTurn()) {
                return
            }
            val troop = selectedTroop()
            when {
                troop == null || get("conquest_phase", "selection") != "movement" -> wrong("You need to select a troop to move first.") // TODO proper message
                tile !in movementTiles(troop) -> wrong("Your troop can't move there.") // TODO proper message
                else -> {
                    set("conquest_busy", true)
                    clearHighlights()
                    val ticks = moveTroop(troop, tile)
                    queue("conquest_move", ticks + 1) {
                        if (!contains("conquest_battle")) {
                            return@queue
                        }
                        clear("conquest_busy")
                        combatPhase()
                    }
                }
            }
        }

        /**
         * Ends the battle if either side has no troops left
         * @return whether the battle is over
         */
        fun Player.battleOver(): Boolean {
            if (!contains("conquest_battle")) {
                return true
            }
            val team: String = get("conquest_team", "dark")
            val sides = troops().map { it["conquest_side", ""] }.toSet()
            when {
                team !in sides -> endBattle(won = false)
                opposite(team) !in sides -> endBattle(won = true)
                else -> return false
            }
            return true
        }

        private val battleVariables = listOf(
            "conquest_selected", "conquest_details", "conquest_busy", "conquest_bot", "conquest_camera_tile", "conquest_action_camera_tile",
            "conquest_action_camera_pitch", "conquest_action_camera_yaw", "conquest_camera_limits", "conquest_phase", "conquest_current_team", "conquest_turn",
            "conquest_team", "conquest_command_points", "conquest_bot_command_points", "conquest_turn_time_remaining",
        )

        private fun Player.yourTurn() = contains("conquest_battle") && get("conquest_current_team", "dark") == get("conquest_team", "dark") && !get("conquest_busy", false)

        private fun Player.combatPhase() {
            set("conquest_phase", "combat")
            val troop = selectedTroop() ?: return
            showTroopDetails(troop)
            highlight(enemiesInRange(troop).map { it.tile }, "red")
        }

        private fun Player.endBattle(won: Boolean) {
            set("conquest_busy", true)
            clear("conquest_battle")
            softTimers.stop("conquest_turn")
            // TODO ranking and commendations, battles against the bot award neither
            message(if (won) "Congratulations! You have won the Conquest." else "You have been defeated.") // TODO proper message
            queue("conquest_end", END_TICKS) {
                leave()
            }
        }

        private fun Player.leave() {
            for (troop in troops()) {
                NPCs.remove(troop)
            }
            val commands = Tables.get("conquest_commands").rows().map { it.stringId.substringAfterLast(".") }
            for (key in battleVariables + commands.flatMap { listOf("conquest_cooldown_$it", "conquest_bot_cooldown_$it") } + (1..4).map { "conquest_bot_command_$it" }) {
                clear(key)
            }
            closeConquestInterfaces()
            appearance.hidden = false
            flagAppearance()
            clearCamera()
            clearInstance()
            tele(lobby)
        }

        private fun Player.wrong(text: String) {
            message(text)
            // TODO sound rs3 conq_wrong_click_01
        }
    }
}
