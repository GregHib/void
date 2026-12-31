package content.skill.summoning.familiar

import content.activity.treasure_trails.ClueDigging.Companion.buriedClue
import content.activity.treasure_trails.ClueDigging.Companion.unguardedClue
import content.activity.treasure_trails.ClueScroll.Companion.completeClue
import content.activity.treasure_trails.Sextant
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * Dig up clues without needing any tools, and with a scroll without disturbing what guards them.
 * https://runescape.wiki/w/Meerkats
 */
class Meerkats : Script {
    init {
        npcOperate("Interact", "meerkats_familiar") { (target) ->
            if (target != follower) {
                message("That's not your familiar.")
                return@npcOperate
            }
            choice {
                option("Chat") {
                    chat()
                }
                option("Get sextant coordinate") {
                    locate()
                }
                option("Dig") {
                    dig()
                }
            }
        }

        FamiliarSpecialMoves.instant("meerkats_familiar") {
            val clue = buriedClue()
            if (clue == null) {
                message("The meerkats find nothing of interest.")
                return@instant false
            }
            follower?.anim("meerkats_dig")
            strongQueue("fetch_casket") {
                delay(DIG_TICKS)
                completeClue(clue)
            }
            true
        }
    }

    private suspend fun Player.dig() {
        follower?.anim("meerkats_dig")
        val clue = buriedClue()
        delay(DIG_TICKS)
        if (clue == null) {
            message("The meerkats find nothing of interest.")
        } else if (unguardedClue(clue)) {
            completeClue(clue)
        }
    }

    private suspend fun Player.locate() {
        if (!Sextant.onSurface(tile)) {
            statement("The meerkats look confused. They cannot plot a coordinate here.")
            return
        }
        val (north, east) = Sextant.minutes(tile)
        val latitude = "${degrees(north)} ${if (north < 0) "south" else "north"}"
        val longitude = "${degrees(east)} ${if (east < 0) "west" else "east"}"
        message("The meerkats plot their coordinates and communicate the results to you:")
        message(latitude)
        message(longitude)
        statement("$latitude<br>$longitude")
    }

    private fun degrees(minutes: Int) = "${abs(minutes) / 60} degrees, ${abs(minutes) % 60} minutes"

    /**
     * https://runescape.wiki/w/Transcript:Meerkats
     */
    private suspend fun Player.chat() {
        when (random.nextInt(4)) {
            0 -> {
                npc<Neutral>("Chatter Chatter. Chatter chatter chatter chatter chatter. Chatter!<br>(We're pretty unlucky. Often, we hit a box when we try to burrow where you tell us. Very suspicious!)")
                player<Happy>("Well, if we remove all the boxes, you'll be able to burrow anywhere!")
                npc<Neutral>("Chatter chatter chatter!<br>(Then the boxes must be removed!)")
                npc<Neutral>("Chatter!<br>(Agreed!)")
                npc<Neutral>("Chatter chatter chatter!<br>(Let's dig out these boxes!)")
                player<Happy>("That's the spirit!")
            }
            1 -> {
                npc<Neutral>("Chatter chatter! Chatter chatter chatter chatter?<br>(We want to dig! Can you take us somewhere we can burrow?)")
                player<Neutral>("I'm sure I can manage something.")
                npc<Happy>("Squeak!<br>(Awesome!)")
            }
            2 -> {
                npc<Neutral>("Chatter chatter chatter?<br>(Any danger in the sky?)")
                npc<Neutral>("Chatter chatter!<br>(Nope, we're all good!)")
                npc<Neutral>("Chatter!<br>(Good, good!)")
                player<Happy>("At least you're not scared of me!")
            }
            else -> {
                npc<Neutral>("SQUEAK!<br>(DANGER!)")
                player<Quiz>("Where?")
                npc<Neutral>("Squeak squeak! Squeak!<br>(The danger speaks! Run!)")
                player<Neutral>("Riiiight.")
            }
        }
    }

    private companion object {
        private const val DIG_TICKS = 4
    }
}
