package content.skill.thieving

import FakeRandom
import WorldTest
import content.entity.combat.underAttack
import content.entity.effect.stunned
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class StallsTest : WorldTest() {

    @Test
    fun `Successfully steal from a stall`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(Tile(2666, 3310))
        player.levels.set(Skill.Thieving, 15)
        val stall = GameObjects.find(Tile(2667, 3310), "bakers_stall")

        player.objectOption(stall, "Steal-from")
        tick(3)

        assertEquals(player.inventory.count("bread"), 1)
        assertEquals(player.experience.get(Skill.Thieving), 16.0)
        assertFalse(player.stunned)
    }

    @Test
    fun `Steal from the Draynor seed stalls`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        for (tile in listOf(Tile(3075, 3249), Tile(3079, 3253))) {
            val player = createPlayer(tile.addY(-1), "thief_${tile.x}")
            player.levels.set(Skill.Thieving, 27)
            val stall = GameObjects.find(tile, "seed_stall")

            player.objectOption(stall, "Steal from")
            tick(5)

            assertEquals(10.0, player.experience.get(Skill.Thieving))
        }
    }

    @Test
    fun `Guard attacks a thief when a knight ignores the theft`() {
        val (player, stall) = thief()
        createNPC("knight_of_ardougne", Tile(2665, 3311))
        createNPC("guard_ardougne", Tile(2665, 3309))

        player.objectOption(stall, "Steal-from")
        tick(8)

        assertTrue(player.underAttack)
    }

    @Test
    fun `Guard picks out the thief among other players`() {
        val (player, stall) = thief()
        repeat(10) {
            createPlayer(Tile(2665, 3311), "bystander$it")
        }
        createNPC("guard_ardougne", Tile(2665, 3309))

        player.objectOption(stall, "Steal-from")
        tick(8)

        assertTrue(player.underAttack)
    }

    private fun thief(): Pair<Player, GameObject> {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(Tile(2666, 3310))
        player.levels.set(Skill.Thieving, 15)
        player.levels.set(Skill.Constitution, 990)
        return player to GameObjects.find(Tile(2667, 3310), "bakers_stall")
    }
}
