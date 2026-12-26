package content.area.kandarin.ardougne

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

class BrotherOmad : Script {

    init {
        npcOperate("Talk-to", "brother_omad_monastery") {
            if (!questCompleted("monks_friend")) {
                npc<Sad>("*yawn*...oh, hello...*yawn* I'm sorry! I'm just so tired! I haven't slept in a week!") // TODO Monk's Friend
                return@npcOperate
            }
            player<Happy>("Hello, how are you?")
            npc<Happy>("Much better now I'm sleeping well! Would you like to party some more?") // TODO proper message
            choice {
                option<Happy>("Yes, let's party!") {
                    // TODO proper message
                    party()
                }
                option<Neutral>("Not right now, thanks.") // TODO proper message
            }
        }

        objectOperate("Burst", "party_balloon_*") { (target) ->
            anim("prison_pete_stomp")
            areaSound("prison_pete_balloon_pop", target.tile)
            target.remove()
            set("party_pooper_task", true)
        }
    }

    private fun Player.party() {
        anim("emote_dance")
        repeat(BALLOONS) {
            val spot = PARTY_AREA.random(this) ?: return@repeat
            GameObjects.add("${BALLOON_COLOURS.random(random)}", spot, ObjectShape.CENTRE_PIECE_STRAIGHT, random.nextInt(4), ticks = TimeUnit.MINUTES.toTicks(1))
        }
    }

    private companion object {
        const val BALLOONS = 8 // TODO unknown, guessed
        val BALLOON_COLOURS = listOf("party_balloon_yellow", "party_balloon_red", "party_balloon_blue", "party_balloon_green", "party_balloon_purple", "party_balloon_white")
        val PARTY_AREA = Tile(2602, 3208).toCuboid(8, 5)
    }
}
