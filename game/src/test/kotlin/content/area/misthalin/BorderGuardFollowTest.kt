package content.area.misthalin

import WorldTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.get
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile

internal class BorderGuardFollowTest : WorldTest() {

    @Test
    fun `Follower passes through a border behind their leader`() {
        val leader = createPlayer(Tile(3283, 3334), "leader")
        val follower = createPlayer(Tile(3283, 3335), "follower")
        tick()

        follower.mode = Follow(follower, leader)
        get<InstructionHandlers>().walk(Walk(3283, 3323), leader)
        tick(20)

        assertTrue(follower.tile.y <= 3325, "Follower stopped at ${follower.tile}")
    }
}
