package content.bot.behaviour.action

import FakeRandom
import content.bot.Bot
import content.bot.FakeBehaviour
import content.bot.FakeWorld
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.BotHasClock
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.AreaDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.setRandom

class BotGoToTest {

    private lateinit var player: Player
    private lateinit var bot: Bot

    @BeforeEach
    fun setup() {
        setRandom(FakeRandom())
        Areas.clear()
        player = Player(tile = Tile(1234, 1234))
        bot = Bot(player)
    }

    @Test
    fun `Start fails if area missing`() {
        val action = BotGoTo("missing")

        val state = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(
            BehaviourState.Failed(Reason.Invalid("No areas found with id 'missing'.")),
            state,
        )
    }

    @Test
    fun `Start returns success if already inside area`() {
        Areas.set(mapOf("home" to AreaDefinition("home", player.tile.toCuboid(2))))

        val action = BotGoTo("home")

        val state = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Success, state)
    }

    @Test
    fun `Start returns success if condition fails`() {
        val action = BotGoTo("missing", BotHasClock("nope"))

        val state = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Success, state)
    }

    @Test
    fun `Start continues if condition passes`() {
        player.start("yes", 10)

        val action = BotGoTo("missing", BotHasClock("yes"))

        val state = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertTrue(state is BehaviourState.Failed)
    }

    @Test
    fun `Parse go_to with if condition`() {
        val action = ActionParser.parse(
            listOf("go_to" to mapOf("area" to "home", "if" to mapOf("clock" to mapOf("id" to "a")))),
            "test",
        ).single()

        assertEquals(BotGoTo("home", BotHasClock("a")), action)
    }

    @Test
    fun `Update fails if route not found`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(999, 999, 999, 999))))

        val world = FakeWorld(find = { _, _, _ -> false })

        val action = BotGoTo("home")

        val state = action.update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Failed(Reason.NoRoute), state)
    }

    @Test
    fun `Update queues actions and returns running`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(999, 999, 999, 999))))

        val world = FakeWorld(
            find = { _, list, _ ->
                list.add(1)
                true
            },
            actions = { _ ->
                listOf(BotCloseInterface)
            },
        )

        val action = BotGoTo("home")

        val state = action.update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
        assertTrue(bot.frames.isNotEmpty())
    }

    @Test
    fun `Routes starting far away walk to the start first`() {
        assertEquals(listOf(BotWalkTo(1250, 1234), BotCloseInterface), route(Tile(1250, 1234)))
    }

    @Test
    fun `Routes starting nearby don't walk to the start first`() {
        assertEquals(listOf(BotCloseInterface), route(Tile(1244, 1234)))
    }

    @Test
    fun `Routes which can start anywhere don't walk to the start first`() {
        assertEquals(listOf(BotCloseInterface), route(null))
    }

    private fun route(start: Tile?): List<BotAction> {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(999, 999, 999, 999))))
        val world = FakeWorld(
            find = { _, list, _ -> list.add(1) },
            actions = { listOf(BotCloseInterface) },
            startTile = { start },
        )
        BotGoTo("home").update(bot, world, BehaviourFrame(FakeBehaviour()))
        return bot.frame().behaviour.actions
    }

    @Test
    fun `Update returns running if bot not in empty mode`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(999, 999, 999, 999))))

        bot.mode = PauseMode

        val action = BotGoTo("home")

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
    }

    @Test
    fun `Spread walks on to another tile of the area once inside then succeeds`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(1230, 1230, 1238, 1238))))
        val walks = mutableListOf<Walk>()
        val world = FakeWorld(execute = { _, instruction -> (instruction as? Walk)?.let { walks.add(it) } != null })
        val action = BotGoTo("home", spread = true)

        val first = action.update(bot, world, BehaviourFrame(FakeBehaviour()))
        val second = action.update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, first)
        assertEquals(1, walks.size)
        assertEquals(BehaviourState.Success, second)
    }

    @Test
    fun `Scatter keeps running at start when already in the area`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(1230, 1230, 1238, 1238))))
        val world = FakeWorld()

        assertEquals(BehaviourState.Success, BotGoTo("home", spread = true).start(bot, world, BehaviourFrame(FakeBehaviour())))
        assertEquals(BehaviourState.Running, BotGoTo("home", scatter = true).start(bot, world, BehaviourFrame(FakeBehaviour())))
    }

    @Test
    fun `Scattering bots sometimes stay where they are`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(1230, 1230, 1238, 1238))))
        val walks = mutableListOf<Walk>()
        val world = FakeWorld(execute = { _, instruction -> (instruction as? Walk)?.let { walks.add(it) } != null })

        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 29
        })
        val stayed = BotGoTo("home", scatter = true).update(bot, world, BehaviourFrame(FakeBehaviour()))
        assertEquals(BehaviourState.Success, stayed)
        assertTrue(walks.isEmpty())

        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 30
        })
        val moved = BotGoTo("home", scatter = true).update(bot, world, BehaviourFrame(FakeBehaviour()))
        assertEquals(BehaviourState.Running, moved)
    }

    @Test
    fun `Without spread arriving in the area is enough`() {
        Areas.set(mapOf("home" to AreaDefinition("home", Rectangle(1230, 1230, 1238, 1238))))
        val walks = mutableListOf<Walk>()
        val world = FakeWorld(execute = { _, instruction -> (instruction as? Walk)?.let { walks.add(it) } != null })

        val state = BotGoTo("home").update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Success, state)
        assertTrue(walks.isEmpty())
    }
}
