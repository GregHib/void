package content.minigame.great_orb_project

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.random

class GreatOrbProjectPortals : Script {
    init {
        npcOperate("Enter", "rcguild_portal_teleporter,rcguild_portal") { (target) ->
            enter(target)
        }

        variableSet("gop_stage") { _, _, to ->
            if (to == "portal") {
                portalOpened()
            }
        }

        npcDespawn("rcguild_portal_teleporter,rcguild_portal") {
            pullPlayers()
        }
    }

    private suspend fun Player.enter(portal: NPC) {
        val game: GreatOrbProjectGame? = get("gop_game")
        if (game == null || game.portal != portal) {
            message("The portal is only for members of the Great Orb Project.") // TODO proper message
            return
        }
        message("You enter the portal.")
        teleport(game)
    }

    private fun Player.portalOpened() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        val portal = game.portal ?: return
        markHint(portal.tile, height = 32)
        if (game.altar != 0) {
            return
        }
        closeInterfaces()
        strongQueue("gop_portal_open") {
            announce()
        }
    }

    /**
     * Anyone left behind is taken through as the portal closes
     */
    private fun NPC.pullPlayers() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        for (player in game.players) {
            if (game.inTemple(player.tile)) {
                continue
            }
            // Queues wait on open dialogue, which would leave idle players behind
            player.closeInterfaces()
            player.strongQueue("gop_pulled") {
                pull(game)
            }
        }
    }

    private suspend fun Player.pull(game: GreatOrbProjectGame) {
        if (get<GreatOrbProjectGame>("gop_game") != game || game.inTemple(tile)) {
            return
        }
        message("You are pulled through the portal.")
        teleport(game)
    }

    private suspend fun Player.teleport(game: GreatOrbProjectGame) {
        val altar = game.altar
        anim("teleport_rc_guild")
        gfx("teleport_rc_guild")
        delay(4)
        if (get<GreatOrbProjectGame>("gop_game") != game || game.altar != altar) {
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
            val line = when (random.nextInt(2)) {
                0 -> "Don't just stand there. Get into the Air Altar!"
                else -> "The portal to the first altar is open. Go get those yellow orbs!"
            }
            npc<Happy>("wizard_vief", line)
            return
        }
        val line = when (random.nextInt(3)) {
            0 -> "Quick, get in there and stop Vief's team! Go in the portal and defend the altar."
            1 -> "Ah, the portal to the first altar has opened. Better get going!"
            else -> "Stop dawdling and enter the portal to the Air Altar." // https://youtu.be/On1sAphh1Bo?t=83
        }
        npc<Happy>("wizard_acantha", line)
    }
}
