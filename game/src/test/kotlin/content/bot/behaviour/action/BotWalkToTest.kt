package content.bot.behaviour.action

import content.bot.Bot
import content.bot.FakeBehaviour
import content.bot.FakeWorld
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.Reason
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.rsmod.game.pathfinder.LineValidator
import org.rsmod.game.pathfinder.PathFinder
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.move.Movement
import world.gregs.voidps.engine.entity.character.mode.move.target.TileTargetStrategy
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

class BotWalkToTest {

    private lateinit var player: Player
    private lateinit var bot: Bot

    @BeforeEach
    fun setup() {
        player = Player(tile = Tile(3200, 3200))
        bot = Bot(player)
        GameLoop.tick = 0
        bot.mode = EmptyMode
        bot.steps.last = 0
        bot.steps.clear()
        bot.steps.blocked = false
    }

    @AfterEach
    fun teardown() {
        stopKoin()
    }

    private fun blockedWalk(target: Tile) {
        startKoin {
            modules(
                module {
                    single { mockk<StepValidator>(relaxed = true) }
                    single { mockk<LineValidator>(relaxed = true) }
                    single { mockk<PathFinder>(relaxed = true) }
                },
            )
        }
        bot.mode = Movement(player, TileTargetStrategy(target))
        bot.steps.queueStep(target)
        bot.steps.blocked = true
    }

    @Test
    fun `Start sends walk instruction and returns running`() {
        val action = BotWalkTo(3200, 3200)

        val state = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
    }

    @Test
    fun `Update returns success when within radius`() {
        val action = BotWalkTo(player.tile.x, player.tile.y)

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Success, state)
    }

    @Test
    fun `Returns running when not yet arrived`() {
        val action = BotWalkTo(player.tile.x + 10, player.tile.y + 10)

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
    }

    @Test
    fun `Fails as stuck when idle without moving for a while`() {
        val action = BotWalkTo(player.tile.x + 10, player.tile.y + 10)
        GameLoop.tick = 11

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Failed(Reason.Stuck), state)
    }

    @Test
    fun `Fails as stuck and stops walking when steps have been blocked for a while`() {
        val target = player.tile.add(10, 10)
        val action = BotWalkTo(target.x, target.y)
        blockedWalk(target)
        GameLoop.tick = 11

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Failed(Reason.Stuck), state)
        assertEquals(EmptyMode, bot.mode)
        assertEquals(0, bot.steps.size)
    }

    @Test
    fun `Keeps running when steps have only just been blocked`() {
        val target = player.tile.add(10, 10)
        val action = BotWalkTo(target.x, target.y)
        blockedWalk(target)
        GameLoop.tick = 5

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
    }
}
