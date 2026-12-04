package content.bot.behaviour.action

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
import world.gregs.voidps.cache.config.data.InventoryDefinition
import world.gregs.voidps.cache.definition.data.ItemDefinition
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.restrict.ValidItemRestriction
import world.gregs.voidps.engine.inv.stack.ItemDependentStack
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC

class BotItemOnNpcTest {

    private lateinit var player: Player
    private lateinit var bot: Bot

    @BeforeEach
    fun setup() {
        NPCs.clear()
        NPCDefinitions.clear()
        ItemDefinitions.clear()

        player = Player()
        bot = Bot(player)

        player.inventories.validItemRule = ValidItemRestriction()
        player.inventories.player = player
        player.inventories.normalStack = ItemDependentStack
        player.inventories.inventory(
            InventoryDefinition(stringId = "inventory", length = 10),
        )

        ItemDefinitions.set(
            arrayOf(ItemDefinition(id = 1)),
            mapOf("bucket" to 0),
        )
        NPCDefinitions.set(
            arrayOf(NPCDefinition(options = arrayOf("Talk-to"))),
            mapOf("barricade" to 0),
        )
    }

    @Test
    fun `If condition failing skips action`() {
        val action = BotItemOnNpc("bucket", "barricade", condition = BotHasClock("missing"))

        assertEquals(BehaviourState.Success, action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour())))
        assertEquals(BehaviourState.Success, action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour())))
    }

    @Test
    fun `Success condition returns success`() {
        player.start("done", 10)

        val action = BotItemOnNpc("bucket", "barricade", success = BotHasClock("done"))

        assertEquals(BehaviourState.Success, action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour())))
        assertEquals(BehaviourState.Success, action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour())))
    }

    @Test
    fun `Fails if inventory item missing`() {
        val action = BotItemOnNpc("bucket", "barricade")

        val state = action.update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertTrue(state is BehaviourState.Failed)
        assertTrue((state as BehaviourState.Failed).reason is Reason.Invalid)
    }

    @Test
    fun `Uses item on matching npc`() {
        player.inventory.add("bucket")
        val npc = NPCs.add("barricade", player.tile)
        NPCs.run()

        var instruction: Any? = null
        val world = FakeWorld(
            execute = { _, value ->
                instruction = value
                true
            },
        )

        val state = BotItemOnNpc("bucket", "barr*").update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
        assertEquals(InteractInterfaceNPC(npc.index, 149, 0, 1, 0), instruction)
    }

    @Test
    fun `Execution failure returns failed`() {
        player.inventory.add("bucket")
        NPCs.add("barricade", player.tile)
        NPCs.run()

        val world = FakeWorld(execute = { _, _ -> false })

        val state = BotItemOnNpc("bucket", "barricade").update(bot, world, BehaviourFrame(FakeBehaviour()))

        assertTrue(state is BehaviourState.Failed)
    }

    @Test
    fun `No target without success returns failed`() {
        player.inventory.add("bucket")

        val state = BotItemOnNpc("bucket", "barricade").update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Failed(Reason.NoTarget), state)
    }

    @Test
    fun `No target with success keeps running`() {
        player.inventory.add("bucket")

        val state = BotItemOnNpc("bucket", "barricade", success = BotHasClock("done")).update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Running, state)
    }

    @Test
    fun `No target with success and delay waits`() {
        player.inventory.add("bucket")

        val state = BotItemOnNpc("bucket", "barricade", delay = 3, success = BotHasClock("done")).update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Wait(3, BehaviourState.Running), state)
    }

    @Test
    fun `Npc outside radius is ignored`() {
        player.inventory.add("bucket")
        NPCs.add("barricade", player.tile.addX(5))
        NPCs.run()

        val state = BotItemOnNpc("bucket", "barricade", radius = 2).update(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

        assertEquals(BehaviourState.Failed(Reason.NoTarget), state)
    }

    @Test
    fun `Parse item on npc`() {
        val action = ActionParser.parse(
            listOf(
                "item_on_npc" to mapOf(
                    "id" to "bucket",
                    "npc" to "barricade",
                    "radius" to 4,
                    "delay" to 2,
                    "if" to mapOf("clock" to mapOf("id" to "a")),
                    "success" to mapOf("clock" to mapOf("id" to "b")),
                ),
            ),
            "test",
        ).single()

        assertEquals(BotItemOnNpc("bucket", "barricade", 4, 2, BotHasClock("a"), BotHasClock("b")), action)
    }

    @Test
    fun `Parse item on npc defaults`() {
        val action = ActionParser.parse(listOf("item_on_npc" to mapOf("id" to "bucket", "npc" to "barricade")), "test").single()

        assertEquals(BotItemOnNpc("bucket", "barricade"), action)
    }
}
