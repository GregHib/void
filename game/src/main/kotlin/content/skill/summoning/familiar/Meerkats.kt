package content.skill.summoning.familiar

import content.activity.treasure_trails.TreasureTrail
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.strongQueue

/**
 * Dig up clues without needing any tools, and with a scroll without disturbing what guards them.
 * https://runescape.wiki/w/Meerkats
 */
class Meerkats(val trail: TreasureTrail) : Script {
    init {
        npcOperate("Interact", "meerkats_familiar") {
            choice {
                option("Chat") {
                    chat()
                }
                option("Dig") {
                    dig()
                }
            }
        }

        FamiliarSpecialMoves.instant("meerkats_familiar") {
            val clue = trail.buried(this)
            if (clue == null) {
                message("There is nothing for your meerkats to fetch here.") // TODO proper message
                return@instant false
            }
            follower?.anim("meerkats_dig")
            strongQueue("fetch_casket") {
                delay(DIG_TICKS)
                trail.complete(this, clue)
            }
            true
        }
    }

    private suspend fun Player.dig() {
        follower?.anim("meerkats_dig")
        val clue = trail.buried(this)
        delay(DIG_TICKS)
        if (clue == null) {
            message("Your meerkats find nothing.") // TODO proper message
        } else if (trail.unguarded(this, clue)) {
            trail.complete(this, clue)
        }
    }

    private suspend fun Player.chat() {
        npc<Neutral>("Chatter Chatter. Chatter chatter chatter chatter chatter. Chatter! (We're pretty unlucky. Often, we hit a box when we try to burrow where you tell us. Very suspicious!)")
        player<Happy>("Well, if we remove all the boxes, you'll be able to burrow anywhere!")
        npc<Neutral>("Chatter chatter chatter! (Then the boxes must be removed!)")
        npc<Neutral>("Chatter! (Agreed!)")
        npc<Neutral>("Chatter chatter chatter! (Let's dig out those boxes!)")
        player<Happy>("That's the spirit!")
    }

    private companion object {
        private const val DIG_TICKS = 4
    }
}
