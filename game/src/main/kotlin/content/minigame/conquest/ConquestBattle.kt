package content.minigame.conquest

import content.entity.world.music.playTrack
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.clearBattle
import content.minigame.conquest.ConquestBoard.Companion.clearHighlights
import content.minigame.conquest.ConquestBoard.Companion.closeConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.combat
import content.minigame.conquest.ConquestBoard.Companion.commanders
import content.minigame.conquest.ConquestBoard.Companion.enemiesInRange
import content.minigame.conquest.ConquestBoard.Companion.highlight
import content.minigame.conquest.ConquestBoard.Companion.highlightMoves
import content.minigame.conquest.ConquestBoard.Companion.inRange
import content.minigame.conquest.ConquestBoard.Companion.moveError
import content.minigame.conquest.ConquestBoard.Companion.moveTroop
import content.minigame.conquest.ConquestBoard.Companion.obstacles
import content.minigame.conquest.ConquestBoard.Companion.openConquestCamera
import content.minigame.conquest.ConquestBoard.Companion.openConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.opposite
import content.minigame.conquest.ConquestBoard.Companion.reopenCommands
import content.minigame.conquest.ConquestBoard.Companion.selectTroop
import content.minigame.conquest.ConquestBoard.Companion.selectedTroop
import content.minigame.conquest.ConquestBoard.Companion.setBattle
import content.minigame.conquest.ConquestBoard.Companion.showTroopDetails
import content.minigame.conquest.ConquestBoard.Companion.sidePlayer
import content.minigame.conquest.ConquestBoard.Companion.spawnTroop
import content.minigame.conquest.ConquestBoard.Companion.startTurn
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.quest.clearInstance
import content.quest.instanceOffset
import content.quest.joinInstance
import content.quest.setInstanceLogout
import content.quest.smallInstance
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.random
import kotlin.math.absoluteValue
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A Conquest battle: players take turns selecting one troop to move and attack with until one side has no troops left.
 * The dark side starts on the south of the board and the light side on the north, commanded by another player or the [ConquestBot].
 */
class ConquestBattle : Script {

    init {
        adminCommand("conquest", desc = "Start a Conquest against a bot") {
            if (contains("conquest_tutorial") || contains("conquest_battle")) {
                message("You are already in a Conquest.")
                return@adminCommand
            }
            if (canStartConquest()) {
                startConquest(null, DEFAULT_TURN_TIME)
            }
        }

        variableSet("conquest_turn") { _, _, _ ->
            if (contains("conquest_battle") && !contains("conquest_returning")) {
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

        interfaceOption(id = "conquest_turn_options:confirm_yes") {
            interfaces.sendVisibility("conquest_turn_options", "confirm_layer", false)
            if (yourTurn() && get("conquest_phase", "selection") == "selection") {
                passTurn()
            }
        }

        interfaceOption(id = "conquest_turn_options:confirm_no") {
            interfaces.sendVisibility("conquest_turn_options", "confirm_layer", false)
        }
    }

    private fun Player.turnStarted() {
        clear("conquest_selected")
        clear("conquest_busy")
        clearHighlights()
        interfaces.sendVisibility("conquest_turn_options", "confirm_layer", false)
        set("conquest_turn_time_remaining", get("conquest_turn_ticks", TURN_TIME_TICKS * (DEFAULT_TURN_TIME + 1)))
        // One player keeps the time for both
        if (commanders().none { it.softTimers.contains("conquest_turn") }) {
            softTimers.start("conquest_turn")
        }
    }

    private fun Player.turnTick(): Int {
        if (!contains("conquest_battle")) {
            return Timer.CANCEL
        }
        if (get("conquest_busy", false)) {
            return Timer.CONTINUE
        }
        val remaining = get("conquest_turn_time_remaining", 0) - 1
        setBattle("conquest_turn_time_remaining", remaining)
        if (remaining > 0) {
            return Timer.CONTINUE
        }
        val commander = sidePlayer(get("conquest_current_team", "dark"))
        commander?.message("You have run out of time for this turn.") // Guessed wording
        (commander ?: this).passTurn()
        return Timer.CONTINUE
    }

    private fun Player.select(troop: NPC) {
        if (!contains("conquest_battle") || get("conquest_busy", false)) {
            return
        }
        val phase: String = get("conquest_phase", "selection")
        when {
            troop["conquest_side", ""] != get("conquest_team", "dark") -> return
            get("conquest_current_team", "dark") != get("conquest_team", "dark") -> wrong("You cannot select a troop during your opponent's turn.")
            phase != "selection" && phase != "movement" -> wrong("You can only select a troop in the Selection phase.")
            troop["conquest_chastised", false] -> wrong("That troop has been chastised and can't act this turn.") // Guessed wording
            else -> {
                clearHighlights()
                selectTroop(troop)
                highlightMoves(troop)
                message("Unit selected.")
            }
        }
    }

    private fun Player.attack(target: NPC) {
        if (!contains("conquest_battle") || get("conquest_busy", false)) {
            return
        }
        val troop = selectedTroop()
        val phase: String = get("conquest_phase", "selection")
        when {
            target["conquest_side", ""] == get("conquest_team", "dark") -> return
            get("conquest_current_team", "dark") != get("conquest_team", "dark") -> wrong("It is not currently your turn.")
            troop == null -> wrong("You do not have a troop selected to launch an attack.")
            phase != "movement" && phase != "combat" -> wrong("Your troop has already attacked this turn.") // Guessed wording
            !inRange(troop, target) -> wrong("This enemy troop is outside of your troop's attack range.")
            else -> {
                // A valid attack order skips the rest of the Movement phase
                setBattle("conquest_busy", true)
                clearHighlights()
                setBattle("conquest_phase", "combat")
                // Strong so an open interface can't hold the battle up
                strongQueue("conquest_combat") {
                    combat(troop, target)
                    setBattle("conquest_phase", "rally")
                    clearBattle("conquest_busy")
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
            "selection" -> interfaces.sendVisibility("conquest_turn_options", "confirm_layer", true)
            "movement" -> {
                clearHighlights()
                combatPhase()
            }
            "combat" -> {
                clearHighlights()
                setBattle("conquest_phase", "rally")
            }
            else -> passTurn()
        }
    }

    private fun Player.passTurn() {
        clear("conquest_selected")
        clearHighlights()
        startTurn(opposite(get("conquest_current_team", "dark")))
    }

    companion object {
        private val lobby = Tile(2630, 9051)
        private const val TURN_TIME_TICKS = 50
        private const val DEFAULT_TURN_TIME = 1
        private const val END_TICKS = 4
        private const val MIN_COMBAT_LEVEL = 40
        private const val MAX_COMMENDATIONS = 500

        // Guessed: games shorter than this many moves, attacks and Commands aren't rewarded or ranked
        private const val MIN_ACTIONS = 11

        // Guessed: observed ranking changes of 16 to 39 fit an Elo rating with this factor
        private const val RANKING_FACTOR = 50.0

        // Guessed: one base Commendation for every three turns a player takes, up to ten
        private const val TURNS_PER_COMMENDATION = 6
        private val barricades = Rectangle(2659, 9047, 2678, 9054)

        /**
         * Whether the player may take part in a Conquest, telling them why not
         */
        fun Player.canStartConquest(): Boolean {
            message(conquestProblem() ?: return true)
            return false
        }

        /**
         * Why the player can't take part in a Conquest, if anything. Wording guessed.
         */
        fun Player.conquestProblem(): String? {
            val troops = (1..10).filter { get("conquest_troop_$it", "none") != "none" }
            return when {
                combatLevel < MIN_COMBAT_LEVEL -> "You need a combat level of at least $MIN_COMBAT_LEVEL to take part in a Conquest."
                troops.isEmpty() -> "You need to recruit some troops from Knight Dorian before you can start a Conquest."
                troops.any { get("conquest_position_$it", 0) == 0 } -> "You need to place all of your troops in a formation before you can start a Conquest."
                else -> null
            }
        }

        /**
         * Starts a battle against [opponent], or the bot, with turns of 30 seconds for each [turnTime] + 1.
         * Both squads and who goes first are chosen at random.
         */
        suspend fun Player.startConquest(opponent: Player?, turnTime: Int) {
            // Called off by a logout whilst loading
            if (opponent != null && conquestMatch?.stage != ConquestMatch.Stage.Battle) {
                return
            }
            var players = listOfNotNull(this, opponent)
            val dark = random.nextBoolean()
            val first = if (random.nextBoolean()) "dark" else "light"
            val match = conquestMatch
            if (match != null) {
                match.stage = ConquestMatch.Stage.Battle
                for (player in players) {
                    match.rankings[player.accountName] = player["conquest_ranking", 1000]
                }
            }
            val instance = smallInstance(Region(10637), levels = 2)
            if (opponent != null) {
                opponent.joinInstance(instance)
                opponent["instance_offset"] = get("instance_offset", 0L)
                opponent["instance_logout"] = true
            }
            for (player in players) {
                player.setInstanceLogout(lobby)
            }
            delay(1)
            if (opponent != null && conquestMatch?.stage != ConquestMatch.Stage.Battle) {
                clearInstance()
                return
            }
            for (player in players) {
                player.enterBattle(if ((player == this) == dark) "dark" else "light", turnTime)
            }
            if (opponent == null) {
                val bot = opposite(get("conquest_team", "dark"))
                set("conquest_bot", bot)
                for (row in Tables.get("conquest_default_commands").rows()) {
                    set("conquest_bot_${row.stringId.substringAfterLast(".")}", row.string("command"))
                }
                for (row in Tables.get("conquest_default_squad").rows()) {
                    spawnFormation(row.string("troop"), row.int("position"), bot)
                }
            }
            placeBarricades()
            delay(2)
            // The opponent may have logged out since
            if (!contains("conquest_battle")) {
                return
            }
            players = commanders()
            for (player in players) {
                player.tele(boardTile(2668, 9051))
            }
            // The camera centres on the player's position as the client knows it, so wait for the teleport to arrive
            delay(1)
            if (!contains("conquest_battle")) {
                return
            }
            players = commanders()
            for (player in players) {
                val side: String = player["conquest_team", "dark"]
                if (side == "dark") {
                    player.openConquestCamera(boardTile(2668, 9045))
                } else {
                    player.openConquestCamera(boardTile(2668, 9056), yaw = 1024)
                }
                player.reopenCommands()
                player.message("You will be playing as the $side squad.")
                player.message(if (side == first) "You will be taking the first turn." else "Your opponent will be taking the first turn.")
            }
            startTurn(first)
        }

        /**
         * Moves the player onto the board commanding [side], with their own squad unless it's already there
         */
        fun Player.enterBattle(side: String, turnTime: Int, spawn: Boolean = true) {
            // Loading the map from here lays the client's scene out with the board where its edge scrolling expects it (cs2 412)
            tele(boardTile(2676, 9076))
            // Hides the player from everyone including themselves, except staff (rights >= 2) who always see players
            appearance.hidden = true
            flagAppearance()
            playTrack("unavoidable_conflict")
            set("conquest_battle", true)
            set("conquest_camera_limits", 0)
            set("conquest_command_points", 0)
            set("conquest_bot_command_points", 0)
            set("conquest_turn_ticks", TURN_TIME_TICKS * (turnTime + 1))
            openConquestInterfaces(side)
            interfaces.sendVisibility("conquest_diplomacy", "confirm_layer", false)
            interfaces.sendVisibility("conquest_diplomacy", "resign_layer", true)
            interfaces.sendVisibility("conquest_diplomacy", "resign_info", true)
            interfaces.sendVisibility("conquest_turn_options", "confirm_layer", false)
            if (!spawn) {
                return
            }
            for (slot in 1..10) {
                val troop: String = get("conquest_troop_$slot", "none")
                if (troop != "none") {
                    spawnFormation(troop, get("conquest_position_$slot", 0), side)
                }
            }
        }

        /**
         * Formation squares are numbered 1-60, left to right from the formation board's top row,
         * which is the side's front row facing the opponent.
         */
        private fun Player.spawnFormation(troop: String, position: Int, side: String) {
            if (side == "dark") {
                spawnTroop("conq_${troop}_dark", 2659 + (position - 1) % 20, 9043 - (position - 1) / 20, side)
            } else {
                spawnTroop("conq_${troop}_light", 2678 - (position - 1) % 20, 9058 + (position - 1) / 20, side)
            }
        }

        /**
         * One to three barricades block squares between the two squads
         */
        private fun Player.placeBarricades() {
            val tiles = mutableSetOf<Tile>()
            repeat(random.nextInt(1, 4)) {
                tiles.add(barricades.random().add(instanceOffset()).copy(level = tile.level))
            }
            for (tile in tiles) {
                GameObjects.add("conquest_barricade_${random.nextInt(1, 5)}", tile, shape = ObjectShape.CENTRE_PIECE_STRAIGHT, collision = false)
            }
            setBattle("conquest_obstacles", tiles.map { it.id })
        }

        fun Player.conquestBattleClick(tile: Tile) {
            if (get("conquest_busy", false)) {
                return
            }
            val troop = selectedTroop()
            val error = when {
                get("conquest_current_team", "dark") != get("conquest_team", "dark") -> "You cannot move troops during your opponent's turn."
                troop == null -> "You must select one of your troops first."
                get("conquest_phase", "selection") != "movement" -> "You can only move troops during the Movement phase."
                else -> moveError(troop, tile)
            }
            if (error != null || troop == null) {
                wrong(error ?: return)
                return
            }
            setBattle("conquest_busy", true)
            clearHighlights()
            for (player in commanders()) {
                player.inc("conquest_actions")
            }
            val ticks = moveTroop(troop, tile)
            // Strong so an open interface can't hold the battle up
            strongQueue("conquest_move", ticks + 1) {
                if (!contains("conquest_battle")) {
                    return@strongQueue
                }
                clearBattle("conquest_busy")
                combatPhase()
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
            val sides = troops().map { it["conquest_side", ""] }.toSet()
            when {
                "dark" !in sides && "light" !in sides -> finishConquest(null)
                "dark" !in sides -> finishConquest("light")
                "light" !in sides -> finishConquest("dark")
                else -> return false
            }
            return true
        }

        /**
         * Ends the battle with [winner] victorious, or in a draw, and sends everyone back to the lobby.
         * [resigned] when the losing side gave up, no [rewards] are given for a victory taken from a logged out opponent.
         */
        fun Player.finishConquest(winner: String?, resigned: Boolean = false, rewards: Boolean = true) {
            if (!contains("conquest_battle")) {
                return
            }
            val match = conquestMatch
            val players = commanders()
            val counted = get("conquest_actions", 0) >= MIN_ACTIONS
            val base = (get("conquest_turn", 0) / TURNS_PER_COMMENDATION).coerceIn(1, 10)
            // A victory taken from a logged out opponent isn't ranked, their loss couldn't be recorded
            val changes = if (match != null && counted && rewards) rankingChanges(match, players, winner) else emptyMap()
            for (player in players) {
                player["conquest_busy"] = true
                player.clear("conquest_battle")
                player.softTimers.stop("conquest_turn")
                player.softTimers.stop("conquest_opponent_logout")
                player.message(
                    when {
                        winner == null -> "The Conquest has ended in a draw." // Guessed wording
                        resigned -> "The ${opposite(winner)} squad resigned from the Conquest."
                        else -> "The $winner squad was victorious!"
                    },
                )
                if (rewards && counted) {
                    player.awardCommendations(base)
                }
                val change = changes[player] ?: 0
                if (change != 0) {
                    val ranking = (player["conquest_ranking", 1000] + change).coerceAtLeast(0)
                    player["conquest_ranking"] = ranking
                    player.message("Your Conquest ranking has ${if (change > 0) "increased" else "decreased"} by ${change.absoluteValue}. It is now $ranking.")
                }
                player.strongQueue("conquest_end", END_TICKS) {
                    leaveConquest()
                }
            }
            if (match != null) {
                match.stage = ConquestMatch.Stage.Finished
                if (match.staked) {
                    ConquestStake.settle(match, match.players.firstOrNull { winner != null && it["conquest_team", "dark"] == winner })
                }
                for (player in match.players) {
                    player.clear("conquest_match")
                }
            }
        }

        private fun rankingChanges(match: ConquestMatch, players: List<Player>, winner: String?): Map<Player, Int> {
            val changes = mutableMapOf<Player, Int>()
            for (player in players) {
                val own = match.rankings[player.accountName] ?: continue
                val other = match.rankings[match.opponent(player).accountName] ?: continue
                val score = when (winner) {
                    null -> 0.5
                    player["conquest_team", "dark"] -> 1.0
                    else -> 0.0
                }
                val expected = 1.0 / (1.0 + 10.0.pow((other - own) / 400.0))
                changes[player] = (RANKING_FACTOR * (score - expected)).roundToInt()
            }
            return changes
        }

        /**
         * Both players are awarded the same [base], multiplied for their combat level
         */
        private fun Player.awardCommendations(base: Int) {
            val multiplier = when {
                combatLevel >= 100 -> 4
                combatLevel >= 70 -> 3
                else -> 2
            }
            val amount = (base * multiplier).coerceAtMost(MAX_COMMENDATIONS - get("commendations", 0))
            if (amount <= 0) {
                return
            }
            inc("commendations", amount)
            message("You are awarded $amount Commendations for your participation in this Conquest!")
        }

        private val battleVariables = listOf(
            "conquest_selected", "conquest_details", "conquest_busy", "conquest_bot", "conquest_camera_tile", "conquest_action_camera_tile",
            "conquest_action_camera_pitch", "conquest_action_camera_yaw", "conquest_camera_limits", "conquest_phase", "conquest_current_team", "conquest_turn",
            "conquest_team", "conquest_command_points", "conquest_bot_command_points", "conquest_turn_time_remaining", "conquest_turn_ticks",
            "conquest_actions", "conquest_my_turn", "conquest_obstacles", "conquest_opponent_logged_out", "conquest_opponent_logout_ticks",
        )

        private fun Player.yourTurn() = contains("conquest_battle") && get("conquest_current_team", "dark") == get("conquest_team", "dark") && !get("conquest_busy", false)

        private fun Player.combatPhase() {
            setBattle("conquest_phase", "combat")
            val troop = selectedTroop() ?: return
            showTroopDetails(troop)
            highlight(enemiesInRange(troop).map { it.tile }, "red")
        }

        private fun Player.leaveConquest() {
            for (troop in NPCs.at(tile.regionLevel).filter { it.contains("conquest_side") }) {
                NPCs.remove(troop)
            }
            for (obstacle in obstacles()) {
                GameObjects.getLayer(obstacle, ObjectLayer.GROUND)?.remove()
            }
            val commands = Tables.get("conquest_commands").rows().map { it.stringId.substringAfterLast(".") }
            for (key in battleVariables + commands.flatMap { listOf("conquest_cooldown_$it", "conquest_bot_cooldown_$it") } + (1..4).map { "conquest_bot_command_$it" }) {
                clear(key)
            }
            closeMenu()
            closeConquestInterfaces()
            appearance.hidden = false
            flagAppearance()
            clearCamera()
            clearInstance()
            tele(lobby)
        }

        private fun Player.wrong(text: String) {
            message(text)
        }
    }
}
