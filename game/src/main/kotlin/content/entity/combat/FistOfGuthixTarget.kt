package content.entity.combat

import content.minigame.fist_of_guthix.FogStage
import content.minigame.fist_of_guthix.fogMatch
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Who can be fought during a Fist of Guthix match
 */
object FistOfGuthixTarget {

    fun playing(player: Player?): Boolean = player?.fogMatch != null

    /**
     * Players and their familiars can only fight their opponent, and can't be reached inside the houses
     * @param attacker the player, or owner of the familiar, [source] is fighting for
     * @param defender the player, or owner of the familiar, being attacked
     */
    fun attackable(source: Character, attacker: Player?, defender: Player?, message: Boolean): Boolean {
        val match = attacker?.fogMatch
        if (match == null || defender == null || match.opponent(attacker) != defender) {
            if (message) (source as? Player)?.message("You can only attack your opponent!")
            return false
        }
        return match.stage == FogStage.Hunt && match.sides.all { it.house == null }
    }
}
