package content.minigame.great_orb_project

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItemLimit.removeToLimit
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Teams, the schedule of rounds and how active players are.
 * Timings, messages and dialogue are from recordings of the live game, unless noted otherwise.
 */
class GreatOrbProject : Script {
    private val games = mutableListOf<GreatOrbProjectGame>()

    init {
        // Tablets, spells and jewellery can't be used to leave a game
        blockTeleports("You can't teleport out of the Great Orb Project.") { get("gop_playing", false) } // TODO proper message

        exited("runecrafting_guild") {
            exitGuild()
        }

        playerSpawn {
            returnEquipment()
        }

        playerDespawn {
            leave()
        }

        destroyed("yellow_repeller,green_repeller,yellow_attractor,green_attractor,yellow_barrier_generator,green_barrier_generator") {
            leave()
        }

        variableSet("gop_team") { _, _, to ->
            if (to == null) {
                leave()
            }
        }

        npcSpawn("wizard_elriss") {
            softTimers.start("great_orb_project")
        }

        npcTimerStart("great_orb_project") {
            lobby = GreatOrbProjectGame()
            games.clear()
            1
        }

        npcTimerTick("great_orb_project") {
            tickGames()
            tickLobby()
            Timer.CONTINUE
        }

        timerStart("gop_activity") { ACTIVITY_TICKS }

        timerTick("gop_activity") {
            drainActivity()
        }
    }

    private fun Player.exitGuild() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        if (!game.inTemple(tile)) {
            leave()
        }
    }

    /**
     * Players who were still in a game when the server stopped
     */
    private fun Player.returnEquipment() {
        if (!equipped(EquipSlot.Hat).id.startsWith("runecrafter_hat_the_great_orb_project_")) {
            return
        }
        removeEquipment()
        returnToGuild()
    }

    private fun tickLobby() {
        if (!ready()) {
            if (lobby.clock != 0) {
                lobby.clock = 0
                setStage(lobby, "waiting")
            }
            return
        }
        if (lobby.clock == 0) {
            // Games follow one another through the altars and never share one
            if (games.any { it.altar == 0 || (it.altar == 1 && it.clock <= PORTAL_CLOSE) }) {
                return
            }
            lobby.clock = LOBBY_TICKS
            setStage(lobby, "countdown")
            return
        }
        lobby.clock--
        if (lobby.clock > 0) {
            return
        }
        val game = lobby
        lobby = GreatOrbProjectGame()
        games.add(game)
        for (player in game.players) {
            player["gop_playing"] = true
        }
        openPortal(game)
    }

    private fun ready() = lobby.yellow.size >= minTeamSize && lobby.green.size >= minTeamSize && lobby.yellow.size - lobby.green.size in -1..1

    private fun tickGames() {
        for (game in games.toList()) {
            game.clock++
            when (game.clock) {
                ROUND_START -> startRound(game)
                PORTAL_CLOSE -> closePortal(game)
                ROUND_END - 2 -> game.orbs.forEach { it.anim("rcguild_orb_spawn") }
                ROUND_END - 1 -> clearOrbs(game)
                ROUND_END -> endRound(game)
                ROUND_END + 2 -> clearBarriers(game)
                NEXT_PORTAL -> if (game.altar == game.altars.lastIndex) {
                    end(game)
                } else {
                    openPortal(game)
                }
            }
        }
    }

    private fun setStage(game: GreatOrbProjectGame, stage: String) {
        for (player in game.players) {
            player["gop_stage"] = stage
        }
    }

    /**
     * Opens the portal to the next altar from the current one, or from the guild for the first
     */
    private fun openPortal(game: GreatOrbProjectGame) {
        val portal = if (game.started) {
            NPCs.add("rcguild_portal", game.current.tile("arrival"))
        } else {
            // Where the floor is marked, the live game's tile is behind a bookcase in this revision
            NPCs.add("rcguild_portal_teleporter", Tile(1696, 5473, 2))
        }
        portal["gop_game"] = game
        game.portal = portal
        game.altar++
        game.clock = 0
        setStage(game, "portal")
    }

    private fun closePortal(game: GreatOrbProjectGame) {
        NPCs.remove(game.portal)
        game.portal = null
    }

    private fun startRound(game: GreatOrbProjectGame) {
        game.yellowScore = 0
        game.greenScore = 0
        repeat(ORBS_PER_TEAM) {
            game.spawnOrb("yellow")
            game.spawnOrb("green")
        }
        setStage(game, "round")
    }

    private fun endRound(game: GreatOrbProjectGame) {
        val winner = when {
            game.yellowScore > game.greenScore -> "yellow"
            game.greenScore > game.yellowScore -> "green"
            else -> ""
        }
        game.winners.add(winner)
        for (player in game.players) {
            player.giveEssence(game)
        }
        setStage(game, "interval")
    }

    private fun Player.giveEssence(game: GreatOrbProjectGame) {
        val type = if (World.members) "pure_essence" else "rune_essence"
        val team = get("gop_team", "")
        val essence = max(0, game.score(team) - game.score(game.opponent(team)) / 2) + 1
        repeat(essence) {
            addOrDrop(type)
        }
    }

    private fun Player.drainActivity(): Int {
        val game: GreatOrbProjectGame? = get("gop_game")
        if (game == null || (game != lobby && game !in games)) {
            reset()
            return Timer.CANCEL
        }
        if (!game.inRound) {
            set("gop_activity", MAX_ACTIVITY)
            set("gop_activity_warned", false)
            return Timer.CONTINUE
        }
        val activity = max(0, get("gop_activity", MAX_ACTIVITY) - ACTIVITY_DRAIN)
        set("gop_activity", activity)
        if (activity == 0) {
            kick(game)
            return Timer.CANCEL
        }
        if (activity <= LOW_ACTIVITY && !get("gop_activity_warned", false)) {
            set("gop_activity_warned", true)
            message("<red>Warning</col>: Your activity bar is getting low! Help out with the project to refill it!")
        }
        return Timer.CONTINUE
    }

    private fun Player.kick(game: GreatOrbProjectGame) {
        closeInterfaces()
        strongQueue("gop_inactive", 1) {
            if (get<GreatOrbProjectGame>("gop_game") != game) {
                return@strongQueue
            }
            leave(abandon = false)
            delay(5)
            npc<Angry>("wizard_elriss", "Hmph! If you're not going to take part in the project then you shall not share in the rewards!")
        }
    }

    /**
     * Removes a player from their team, those who [abandon] a game after it has started have to wait before joining another
     */
    private fun Player.leave(abandon: Boolean = true) {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        if (abandon && game.started) {
            penalise(game)
        }
        removeFromTeam(game)
        if (game.started && (game.players.size < minTeamSize * 2 || game.yellow.isEmpty() || game.green.isEmpty())) {
            end(game)
        }
    }

    // Starts at 10 minutes, 15 for members, and shortens to 1 as the game goes on https://runescape.wiki/w/The_Great_Orb_Project
    private fun Player.penalise(game: GreatOrbProjectGame) {
        val longest = TimeUnit.MINUTES.toSeconds(if (World.members) 15 else 10).toInt()
        val shortest = TimeUnit.MINUTES.toSeconds(1).toInt()
        // Guessed that it shortens evenly with each altar
        val seconds = longest - (longest - shortest) * game.altar / game.altars.lastIndex
        start("gop_penalty", seconds, epochSeconds())
    }

    private fun end(game: GreatOrbProjectGame) {
        if (!games.remove(game)) {
            return
        }
        clearOrbs(game)
        clearBarriers(game)
        val finished = game.winners.size == game.altars.size
        for (player in game.players) {
            if (!finished) {
                player.message("You did not have enough players to continue the game.")
            }
            // Frees up space for the tokens before they're given
            player.removeEquipment()
            player.returnToGuild()
            player["gop_stage"] = "finished"
            player.removeFromTeam(game)
        }
        closePortal(game)
    }

    private fun Player.removeFromTeam(game: GreatOrbProjectGame) {
        game.yellow.remove(this)
        game.green.remove(this)
        reset()
        returnToGuild()
    }

    private fun Player.returnToGuild() {
        val temples = Tables.get("great_orb_project_altars").rows()
        if (tile in Areas["runecrafting_guild"] || temples.none { it.tile("altar").region == tile.region }) {
            return
        }
        tele(1696, 5464, 2)
    }

    private fun clearOrbs(game: GreatOrbProjectGame) {
        for (orb in game.orbs) {
            NPCs.remove(orb)
        }
        game.orbs.clear()
    }

    private fun clearBarriers(game: GreatOrbProjectGame) {
        for (barrier in game.barriers) {
            GameObjects.remove(barrier)
        }
        game.barriers.clear()
    }

    private fun Player.removeEquipment() {
        equipment.transaction {
            removeToLimit("green_repeller")
            removeToLimit("yellow_repeller")
            removeToLimit("green_attractor")
            removeToLimit("yellow_attractor")
            removeToLimit("runecrafter_hat_the_great_orb_project_green")
            removeToLimit("runecrafter_hat_the_great_orb_project_yellow")
        }
        inventory.transaction {
            removeToLimit("green_repeller")
            removeToLimit("yellow_repeller")
            removeToLimit("green_attractor")
            removeToLimit("yellow_attractor")
            removeToLimit("green_barrier_generator")
            removeToLimit("yellow_barrier_generator")
        }
    }

    private fun Player.reset() {
        // Cleared first as clearing the team would otherwise count as leaving
        clear("gop_game")
        removeEquipment()
        softTimers.stop("gop_activity")
        close("rc_guild_overlay")
        clearHints()
        for (altar in Tables.get("great_orb_project_altars").rows()) {
            clear("gop_contributed_${altar.rowId}")
        }
        clear("gop_team")
        clear("gop_stage")
        clear("gop_playing")
        clear("gop_activity")
        clear("gop_activity_warned")
        clear("gop_barrier")
        clear("gop_wand")
    }

    companion object {
        // Ticks after the portal to an altar opens
        const val ROUND_START = 25
        const val ROUND_END = 225
        private const val PORTAL_CLOSE = 75
        private const val NEXT_PORTAL = 235

        private const val LOBBY_TICKS = 100
        private const val ORBS_PER_TEAM = 3
        private const val ACTIVITY_TICKS = 5
        private const val ACTIVITY_DRAIN = 30
        private const val LOW_ACTIVITY = 250
        private const val MAX_ACTIVITY = 1000

        private val minTeamSize by Settings.int("greatOrbProject.minTeamSize", 2)

        /**
         * The game waiting for players to join
         */
        var lobby = GreatOrbProjectGame()
            private set

        fun cantJoin(player: Player): Boolean = player.inventory.spaces < 2 || player.equipped(EquipSlot.Hat).isNotEmpty() || player.equipped(EquipSlot.Weapon).isNotEmpty()

        fun penalised(player: Player): Boolean {
            if (!player.hasClock("gop_penalty", epochSeconds())) {
                return false
            }
            val minutes = TimeUnit.SECONDS.toMinutes(player.remaining("gop_penalty", epochSeconds()) + 59L)
            player.message("You left your last game early. You can't join another for $minutes more minutes.") // TODO proper message
            return true
        }

        fun join(player: Player, team: String): Boolean {
            if (player.contains("gop_game") || lobby.full(team)) {
                return false
            }
            player.inventory.transaction {
                add("${team}_repeller")
                add("${team}_barrier_generator")
            }
            if (player.inventory.transaction.error != TransactionError.None) {
                return false
            }
            player.equipment.transaction {
                set(EquipSlot.Hat.index, Item("runecrafter_hat_the_great_orb_project_$team"))
                set(EquipSlot.Weapon.index, Item("${team}_attractor"))
            }
            lobby.team(team).add(player)
            player["gop_game"] = lobby
            player["gop_team"] = team
            player["gop_activity"] = MAX_ACTIVITY
            player.softTimers.start("gop_activity")
            player.open("rc_guild_overlay")
            return true
        }

        fun addActivity(player: Player, amount: Int) {
            player["gop_activity"] = (player["gop_activity", 0] + amount).coerceAtMost(MAX_ACTIVITY)
        }
    }
}
