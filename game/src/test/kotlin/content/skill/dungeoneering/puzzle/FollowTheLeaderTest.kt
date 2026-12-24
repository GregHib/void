package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import dialogueOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC

class FollowTheLeaderTest : DungeonPuzzleTest() {

    @Test
    fun `Copy three emotes in a row`() {
        openRoom("follow_the_leader", "ns", rotation = 1)
        val leader = npc("rand_follow_the_leader_statue_${dungeon.theme}")
        stepOnPad()

        answer(leader, 1)
        assertFalse(room.solved)
        assertMessage("One of your party angers the statues")
        tick(10)
        repeat(3) {
            assertFalse(room.solved)
            answer(leader, 0)
            tick(5)
        }

        assertTrue(room.solved)
        assertTrue(leader.transform.startsWith("rand_follow_the_leader_statue_dormant"))
    }

    private fun stepOnPad() {
        player.tele(tile(7, 6))
        tick()
        player.walk(tile(7, 8))
        tick(4)
        assertEquals(tile(7, 8), player.tile)
    }

    private fun answer(leader: NPC, offset: Int) {
        val emotes = listOf("emote_think", "emote_yes", "emote_no", "emote_laugh", "emote_cry")
        val index = emotes.indexOf(leader.get<String>("leader_emote"))
        player.dialogueOption((index + offset) % 5 + 1)
        tick(4)
    }
}
