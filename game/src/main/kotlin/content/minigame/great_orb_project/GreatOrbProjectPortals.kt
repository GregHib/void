package content.minigame.great_orb_project

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class GreatOrbProjectPortals : Script {
    init {
        npcOperate("Enter", "rcguild_portal_teleporter,rcguild_portal") { (target) ->
            val game = GreatOrbProject.game(this)
            if (game == null || game.portal != target) {
                message("The portal is only for members of the Great Orb Project.") // TODO proper message
                return@npcOperate
            }
            message("You enter the portal.")
            enter(game)
        }
    }

    companion object {
        // Where the floor is marked, the live game's tile is behind a bookcase in this revision
        private val GUILD_PORTAL = Tile(1696, 5473, 2)
        private const val HINT_HEIGHT = 32

        /**
         * Opens the portal to the next altar from the current one, or from the guild for the first
         */
        fun open(game: GreatOrbProjectGame) {
            val tile = if (game.started) game.current.tile("arrival") else GUILD_PORTAL
            game.altar++
            game.clock = 0
            game.portal = NPCs.add(if (tile == GUILD_PORTAL) "rcguild_portal_teleporter" else "rcguild_portal", tile)
            GreatOrbProjectOverlay.update(game)
            for (player in game.players) {
                player.markHint(tile, height = HINT_HEIGHT)
                if (game.altar == 0) {
                    player.closeInterfaces()
                    player.strongQueue("gop_portal_open") {
                        announce()
                    }
                }
            }
        }

        /**
         * Pulls anyone left behind through and closes the portal
         */
        fun close(game: GreatOrbProjectGame) {
            remove(game)
            for (player in game.players) {
                if (game.inTemple(player.tile)) {
                    continue
                }
                // Queues wait on open dialogue, which would leave idle players behind
                player.closeInterfaces()
                player.strongQueue("gop_pulled") {
                    if (GreatOrbProject.game(this) != game || game.inTemple(this.tile)) {
                        return@strongQueue
                    }
                    message("You are pulled through the portal.")
                    enter(game)
                }
            }
        }

        fun remove(game: GreatOrbProjectGame) {
            NPCs.remove(game.portal)
            game.portal = null
        }

        /**
         * Asks a player before they quit through a temple's exit portal
         */
        suspend fun quit(player: Player) {
            player.statement("You will quit the game and be teleported back to the guild if you leave through this portal.")
            player.choice {
                option("Leave anyway.") {
                    GreatOrbProject.leave(this)
                }
                option("Stay.") {
                    message("You decide to stay in the temple.", ChatType.Filter)
                }
            }
        }

        private suspend fun Player.enter(game: GreatOrbProjectGame) {
            val altar = game.altar
            anim("teleport_rc_guild")
            gfx("teleport_rc_guild")
            delay(4)
            if (GreatOrbProject.game(this) != game || game.altar != altar) {
                return
            }
            tele(game.current.tile("arrival"))
            anim("teleport_land_rc_guild")
            gfx("teleport_land_rc_guild")
            clearHints()
            interfaces.sendVisibility("rc_guild_overlay", "portal_open", false)
        }

        private suspend fun Player.announce() {
            if (tile !in Areas["runecrafting_guild"]) {
                return
            }
            if (get("gop_team", "") == "yellow") {
                npc<Happy>(
                    "wizard_vief",
                    when (random.nextInt(2)) {
                        0 -> "Don't just stand there. Get into the Air Altar!"
                        else -> "The portal to the first altar is open. Go get those yellow orbs!"
                    },
                )
                return
            }
            npc<Happy>(
                "wizard_acantha",
                when (random.nextInt(3)) {
                    0 -> "Quick, get in there and stop Vief's team! Go in the portal and defend the altar."
                    1 -> "Ah, the portal to the first altar has opened. Better get going!"
                    else -> "Stop dawdling and enter the portal to the Air Altar." // https://youtu.be/On1sAphh1Bo?t=83
                },
            )
        }
    }
}
