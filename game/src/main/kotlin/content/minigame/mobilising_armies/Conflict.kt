package content.minigame.mobilising_armies

import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Conflict: two commanders, red against blue, and the only way to win is to defeat every enemy squad.
 */
internal object Conflict : Scenario {

    override fun hud(player: Player, game: NPC) {
        player.interfaces.sendText("mobilising_armies_status_overlay", "title_spec", "Squads in play:")
        player.interfaces.sendText("mobilising_armies_status_overlay", "tally_spec", Squads.squads(game).size.toString())
    }
}
