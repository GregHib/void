package content.bot

import WorldTest
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.Reason
import content.bot.behaviour.action.BotWalkTo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile

/**
 * Collision is only allocated for tiles 0..23 so everything here stays inside that square
 */
class BotBlockedMovementTest : WorldTest() {

    private val manager = BotManager(world = FakeWorld())

    private fun createBot(tile: Tile): Bot {
        val bot = Bot(createPlayer(tile))
        bot.queue(BehaviourFrame(FakeBehaviour()))
        bot.frame().state = BehaviourState.Wait(1000, BehaviourState.Success)
        return bot
    }

    private fun run(bot: Bot, ticks: Int) {
        repeat(ticks) {
            manager.tick(bot)
            tick()
        }
    }

    private fun wall(add: Boolean) {
        for (y in 0..23) {
            if (add) {
                Collisions.add(12, y, 0, CollisionFlag.FLOOR)
            } else {
                Collisions.remove(12, y, 0, CollisionFlag.FLOOR)
            }
        }
    }

    private fun walk(player: Player) = get<InstructionHandlers>().handle(player, Walk(20, player.tile.y))

    @Test
    fun `Blocked walk is stopped and fails as stuck`() {
        val bot = createBot(Tile(4, 4))
        val frame = BehaviourFrame(FakeBehaviour())
        walk(bot.player)
        run(bot, 2)
        wall(add = true)

        run(bot, 20)

        assertEquals(EmptyMode, bot.mode)
        assertEquals(0, bot.steps.size)
        assertEquals(BehaviourState.Failed(Reason.Stuck), BotWalkTo(20, 4).update(bot, FakeWorld(), frame))
        wall(add = false)
    }

    @Test
    fun `Blocked object interaction is stopped`() {
        val bot = createBot(Tile(4, 8))
        val tree = createObject("tree", Tile(20, 8))
        get<InstructionHandlers>().handle(bot.player, InteractObject(tree.intId, tree.x, tree.y, 1))
        run(bot, 2)
        wall(add = true)

        run(bot, 20)

        assertEquals(EmptyMode, bot.mode)
        assertEquals(0, bot.steps.size)
        wall(add = false)
    }

    @Test
    fun `New walk after giving up isn't stopped`() {
        val bot = createBot(Tile(4, 16))
        walk(bot.player)
        run(bot, 2)
        wall(add = true)
        run(bot, 20)
        assertEquals(EmptyMode, bot.mode)

        wall(add = false)
        walk(bot.player)
        run(bot, 20)

        assertEquals(Tile(20, 16), bot.tile)
    }

    @Test
    fun `Walk carries on if the way clears in time`() {
        val bot = createBot(Tile(4, 12))
        walk(bot.player)
        run(bot, 2)
        wall(add = true)
        run(bot, 8)
        assertTrue(bot.steps.blocked)

        wall(add = false)
        run(bot, 15)

        assertEquals(Tile(20, 12), bot.tile)
    }
}
