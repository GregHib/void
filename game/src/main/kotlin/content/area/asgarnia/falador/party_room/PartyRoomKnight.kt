package content.area.asgarnia.falador.party_room

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.timer.Timer

/**
 * Six knights dance on the table while one of them leads the song.
 * https://runescape.wiki/w/Knight_(Party_Room)
 */
class PartyRoomKnight : Script {

    init {
        npcOperate("Talk-to", "party_room_knight") {
            // https://oldschool.runescape.wiki/w/Transcript:Knight_(Falador_Party_Room)
            message("He is too busy dancing to talk!")
        }

        npcTimerStart("party_room_dance") { VERSE_TICKS }

        npcTimerTick("party_room_dance") { sing() }
    }

    private fun NPC.sing(): Int {
        val verse = inc("verse") - 1
        if (verse < SONG.size) {
            say(SONG[verse])
            return Timer.CONTINUE
        }
        for (knight in NPCs.at(tile.regionLevel).filter { it.id == id }) {
            NPCs.remove(knight)
        }
        return Timer.CANCEL
    }

    companion object {
        // https://youtu.be/CSx51lhWddA?t=47
        private const val VERSE_TICKS = 4

        private val SONG = listOf(
            "We're Knights of the Party Room",
            "We dance round and round like a loon",
            "Quite often we like to sing",
            "Unfortunately we make a din",
            "We're Knights of the Party Room",
            "Do you like our helmet plumes?",
            "Everyone's happy now we can move",
            "Like a party animal in the groove",
        )
    }
}
