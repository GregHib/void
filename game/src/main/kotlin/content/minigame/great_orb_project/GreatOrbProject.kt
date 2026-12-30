package content.minigame.great_orb_project

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import content.minigame.great_orb_project.GreatOrbProjectGame.Companion.opponent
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
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Teams, the schedule of rounds and how active players are.
 * Timings, messages and dialogue are from recordings of the live game, unless noted otherwise.
 */
class GreatOrbProject : Script {
    init {
        // Tablets, spells and jewellery can't be used to leave a game
        blockTeleports("You can't teleport out of the Great Orb Project.") { playing(this) } // TODO proper message

        exited("runecrafting_guild") {
            val game = game(this) ?: return@exited
            if (!game.inTemple(tile)) {
                leave(this)
            }
        }

        playerSpawn {
            if (hasEquipment(this)) {
                removeEquipment(this)
                returnToGuild(this)
            }
        }

        playerDespawn {
            leave(this)
        }

        destroyed("*_repeller,*_attractor,*_barrier_generator") {
            leave(this)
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
            for (game in games.toList()) {
                tick(game)
            }
            tickLobby()
            Timer.CONTINUE
        }

        timerStart("gop_activity") { ACTIVITY_TICKS }

        timerTick("gop_activity") {
            drainActivity()
        }
    }

    private fun tickLobby() {
        if (!lobby.ready()) {
            if (lobby.clock != 0) {
                lobby.clock = 0
                GreatOrbProjectOverlay.update(lobby)
            }
            return
        }
        if (lobby.clock == 0) {
            // Games follow one another through the altars and never share one
            if (games.any { it.altar == 0 || (it.altar == 1 && it.clock <= PORTAL_CLOSE) }) {
                return
            }
            lobby.clock = LOBBY_TICKS
            GreatOrbProjectOverlay.update(lobby)
            return
        }
        lobby.clock--
        GreatOrbProjectOverlay.updateClock(lobby)
        if (lobby.clock > 0) {
            return
        }
        val game = lobby
        lobby = GreatOrbProjectGame()
        games.add(game)
        GreatOrbProjectPortals.open(game)
    }

    private fun GreatOrbProjectGame.ready() = yellow.size >= minTeamSize && green.size >= minTeamSize && yellow.size - green.size in -1..1

    private fun tick(game: GreatOrbProjectGame) {
        game.clock++
        when (game.clock) {
            ROUND_START -> startRound(game)
            PORTAL_CLOSE -> GreatOrbProjectPortals.close(game)
            ROUND_END - 2 -> game.orbs.forEach { it.anim("rcguild_orb_spawn") }
            ROUND_END - 1 -> clearOrbs(game)
            ROUND_END -> endRound(game)
            ROUND_END + 2 -> clearBarriers(game)
            NEXT_PORTAL -> if (game.altar == game.altars.lastIndex) {
                end(game)
            } else {
                GreatOrbProjectPortals.open(game)
            }
        }
        if (game.inRound) {
            GreatOrbProjectOverlay.updateClock(game)
        }
    }

    private fun startRound(game: GreatOrbProjectGame) {
        game.yellowScore = 0
        game.greenScore = 0
        for (i in 0 until ORBS_PER_TEAM) {
            GreatOrbProjectOrbs.spawn(game, "yellow")
            GreatOrbProjectOrbs.spawn(game, "green")
        }
        GreatOrbProjectOverlay.update(game)
    }

    private fun endRound(game: GreatOrbProjectGame) {
        game.winners.add(
            when {
                game.yellowScore > game.greenScore -> "yellow"
                game.greenScore > game.yellowScore -> "green"
                else -> ""
            },
        )
        val type = if (World.members) "pure_essence" else "rune_essence"
        for (player in game.players) {
            val team = player["gop_team", ""]
            val essence = max(0, game.score(team) - game.score(opponent(team)) / 2) + 1
            repeat(essence) {
                player.addOrDrop(type)
            }
        }
        GreatOrbProjectOverlay.update(game)
    }

    private fun Player.drainActivity(): Int {
        val game = game(this)
        if (game == null) {
            removeEquipment(this)
            reset(this)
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
            closeInterfaces()
            strongQueue("gop_inactive", 1) {
                if (game(this) != game) {
                    return@strongQueue
                }
                leave(this, abandon = false)
                delay(5)
                npc<Angry>("wizard_elriss", "Hmph! If you're not going to take part in the project then you shall not share in the rewards!")
            }
            return Timer.CANCEL
        }
        if (activity <= LOW_ACTIVITY && !get("gop_activity_warned", false)) {
            set("gop_activity_warned", true)
            message("<red>Warning</col>: Your activity bar is getting low! Help out with the project to refill it!")
        }
        return Timer.CONTINUE
    }

    companion object {
        /**
         * Ticks after the portal to an altar opens
         */
        const val ROUND_START = 25
        const val PORTAL_CLOSE = 75
        const val ROUND_END = 225
        private const val NEXT_PORTAL = 235

        private const val LOBBY_TICKS = 100
        private const val MAX_TEAM_SIZE = 5 // https://runescape.wiki/w/The_Great_Orb_Project
        private const val ORBS_PER_TEAM = 3
        private const val ACTIVITY_TICKS = 5
        private const val ACTIVITY_DRAIN = 30
        private const val LOW_ACTIVITY = 250
        private const val MAX_ACTIVITY = 1000

        private val minTeamSize by Settings.int("greatOrbProject.minTeamSize", 2)

        private var lobby = GreatOrbProjectGame()
        private val games = mutableListOf<GreatOrbProjectGame>()

        fun game(player: Player): GreatOrbProjectGame? = when (player) {
            in lobby.yellow, in lobby.green -> lobby
            else -> games.firstOrNull { player in it.yellow || player in it.green }
        }

        /**
         * Whether [player] is in a game which has left the guild for the first altar
         */
        fun playing(player: Player) = game(player)?.started == true

        fun cantJoin(player: Player): Boolean = player.inventory.spaces < 2 || player.equipped(EquipSlot.Hat).isNotEmpty() || player.equipped(EquipSlot.Weapon).isNotEmpty()

        /**
         * Teams can't have more members than each other
         */
        fun full(team: String): Boolean {
            val size = lobby.team(team).size
            return size >= MAX_TEAM_SIZE || size > lobby.team(opponent(team)).size
        }

        /**
         * The team with the fewest members
         */
        fun smallestTeam(): String = when {
            lobby.yellow.size < lobby.green.size -> "yellow"
            lobby.green.size < lobby.yellow.size -> "green"
            else -> if (random.nextBoolean()) "yellow" else "green"
        }

        fun penalised(player: Player): Boolean {
            if (!player.hasClock("gop_penalty", epochSeconds())) {
                return false
            }
            val minutes = TimeUnit.SECONDS.toMinutes(player.remaining("gop_penalty", epochSeconds()) + 59L)
            player.message("You left your last game early. You can't join another for $minutes more minutes.") // TODO proper message
            return true
        }

        fun join(player: Player, team: String): Boolean {
            if (game(player) != null || full(team)) {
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
            player["gop_team"] = team
            player["gop_activity"] = MAX_ACTIVITY
            player.softTimers.start("gop_activity")
            player.open("rc_guild_overlay")
            return true
        }

        /**
         * Removes a player from their team, those who [abandon] a game after it has started have to wait before joining another
         */
        fun leave(player: Player, abandon: Boolean = true) {
            val game = game(player) ?: return
            if (abandon && game.started) {
                penalise(player, game)
            }
            remove(player, game)
            if (game.started && (game.players.size < minTeamSize * 2 || game.yellow.isEmpty() || game.green.isEmpty())) {
                end(game)
            }
        }

        fun addActivity(player: Player, amount: Int) {
            player["gop_activity"] = (player["gop_activity", 0] + amount).coerceAtMost(MAX_ACTIVITY)
        }

        // Starts at 10 minutes, 15 for members, and shortens to 1 as the game goes on https://runescape.wiki/w/The_Great_Orb_Project
        private fun penalise(player: Player, game: GreatOrbProjectGame) {
            val longest = TimeUnit.MINUTES.toSeconds(if (World.members) 15 else 10).toInt()
            val shortest = TimeUnit.MINUTES.toSeconds(1).toInt()
            // Assumed to shorten evenly with each altar
            val seconds = longest - (longest - shortest) * game.altar / game.altars.lastIndex
            player.start("gop_penalty", seconds, epochSeconds())
        }

        private fun end(game: GreatOrbProjectGame) {
            if (!games.remove(game)) {
                return
            }
            clearOrbs(game)
            clearBarriers(game)
            GreatOrbProjectPortals.remove(game)
            val finished = game.winners.size == game.altars.size
            for (player in game.players) {
                if (!finished) {
                    player.message("You did not have enough players to continue the game.")
                }
                // Frees up space for the tokens before they're given
                removeEquipment(player)
                returnToGuild(player)
                GreatOrbProjectRewards.give(player, game)
                remove(player, game)
            }
        }

        private fun remove(player: Player, game: GreatOrbProjectGame) {
            game.yellow.remove(player)
            game.green.remove(player)
            removeEquipment(player)
            reset(player)
            returnToGuild(player)
        }

        private fun returnToGuild(player: Player) {
            val temples = Tables.get("great_orb_project_altars").rows()
            if (player.tile !in Areas["runecrafting_guild"] && temples.any { it.tile("altar").region == player.tile.region }) {
                player.tele(1696, 5464, 2)
            }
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

        private fun hasEquipment(player: Player) = player.equipped(EquipSlot.Hat).id.startsWith("runecrafter_hat_the_great_orb_project_")

        private fun removeEquipment(player: Player) {
            player.equipment.transaction {
                removeToLimit("green_repeller")
                removeToLimit("yellow_repeller")
                removeToLimit("green_attractor")
                removeToLimit("yellow_attractor")
                removeToLimit("runecrafter_hat_the_great_orb_project_green")
                removeToLimit("runecrafter_hat_the_great_orb_project_yellow")
            }
            player.inventory.transaction {
                removeToLimit("green_repeller")
                removeToLimit("yellow_repeller")
                removeToLimit("green_attractor")
                removeToLimit("yellow_attractor")
                removeToLimit("green_barrier_generator")
                removeToLimit("yellow_barrier_generator")
            }
        }

        private fun reset(player: Player) {
            player.softTimers.stop("gop_activity")
            player.close("rc_guild_overlay")
            player.clearHints()
            for (altar in Tables.get("great_orb_project_altars").rows()) {
                player.clear("gop_contributed_${altar.rowId}")
            }
            player.clear("gop_team")
            player.clear("gop_activity")
            player.clear("gop_activity_warned")
            player.clear("gop_barrier")
            player.clear("gop_wand")
        }
    }
}
