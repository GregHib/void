package content.area.asgarnia.falador.party_room

import FakeRandom
import WorldTest
import containsMessage
import content.skill.magic.book.modern.teleBlockCounter
import content.social.trade.exchange.history.ExchangeHistory
import dialogueContinue
import dialogueOption
import interfaceOnFloorItem
import interfaceOption
import itemOnItem
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import java.io.File
import kotlin.random.Random

internal class PartyRoomTest : WorldTest() {

    private lateinit var pete: NPC

    private val chest get() = PartyRoomChest.chest
    private val dropping get() = PartyRoomChest.dropping

    private val file: File
        get() = File(Settings["storage.players.path"]).resolve(Settings["storage.partyRoom.path"])

    @BeforeEach
    fun setup() {
        pete = createNPC("party_pete", Tile(3052, 3373))
    }

    @AfterEach
    fun teardown() {
        chest.clear()
        dropping.clear()
        file.delete()
    }

    @Test
    fun `Chest is opened, viewed and shut`() {
        val player = createPlayer(CHEST.addX(-1))
        player.objectOption(createObject("party_room_chest_closed", CHEST), "Open")
        tick(2)
        val open = GameObjects.find(CHEST, "party_room_chest_open")

        player.objectOption(open, "Deposit")
        tick(2)
        assertTrue(player.hasOpen("party_room_dropping"))
        assertTrue(player.hasOpen("party_room_side"))

        player.close("party_room_dropping")
        assertFalse(player.hasOpen("party_room_side"))
        player.objectOption(open, "Shut")
        tick(2)
        assertTrue(GameObjects.findOrNull(CHEST, "party_room_chest_closed") != null)
    }

    @Test
    fun `Accepted items belong to the room`() {
        val player = viewer()
        player.inventory.add("coins", 5000)
        player.inventory.add("rune_scimitar", 2)

        player.offer("coins", "Deposit-All")
        player.offer("rune_scimitar", "Deposit")
        assertEquals(0, chest.count)
        player.interfaceOption("party_room_dropping", "accept", "Accept")
        tick()
        player.close("party_room_dropping")

        assertEquals(5000, chest.count("coins"))
        assertEquals(1, chest.count("rune_scimitar"))
        assertEquals(0, player.inventory.count("coins"))
        assertEquals(1, player.inventory.count("rune_scimitar"))
    }

    @Test
    fun `Offers can be withdrawn and are returned on closing`() {
        val player = viewer()
        player.inventory.add("coins", 100)
        player.offer("coins", "Deposit-All")

        player.interfaceOption("party_room_dropping", "offered", "Withdraw-10", item = Item("coins", 100), slot = 0)
        tick()
        assertEquals(10, player.inventory.count("coins"))

        player.close("party_room_dropping")
        assertEquals(100, player.inventory.count("coins"))
        assertTrue(chest.isEmpty())
    }

    @Test
    fun `Offers are returned after disconnecting`() {
        val player = createPlayer(CHEST.addX(-1))
        player.inventories.inventory("partyroom_tempinv").add("coins", 100)

        Spawn.player(player)

        assertEquals(100, player.inventory.count("coins"))
        assertTrue(player.inventories.inventory("partyroom_tempinv").isEmpty())
    }

    @Test
    fun `Untradeable items are refused`() {
        val player = viewer()
        player.inventory.add("fire_cape")

        player.offer("fire_cape", "Deposit")

        assertEquals(1, player.inventory.count("fire_cape"))
        assertTrue(player.inventories.inventory("partyroom_tempinv").isEmpty())
    }

    @Test
    fun `Items which don't fit in the chest aren't taken`() {
        chest.add("rune_scimitar", 215)
        val player = viewer()
        player.inventory.add("rune_scimitar", 3)
        player.offer("rune_scimitar", "Deposit-All")

        player.interfaceOption("party_room_dropping", "accept", "Accept")
        tick()
        player.close("party_room_dropping")

        assertEquals(216, chest.count("rune_scimitar"))
        assertEquals(2, player.inventory.count("rune_scimitar"))
    }

    @Test
    fun `Chest is saved and loaded`() {
        chest.add("coins", 1234)
        dropping.add("rune_scimitar", 2)
        PartyRoomChest.save()
        chest.clear()
        dropping.clear()
        chest.add("bones")

        reload()

        assertEquals(1234, chest.count("coins"))
        assertEquals(0, chest.count("bones"))
        assertEquals(2, dropping.count("rune_scimitar"))
    }

    @Test
    fun `Missing file and unknown items are ignored`() {
        file.delete()
        reload()
        assertTrue(chest.isEmpty())

        file.parentFile.mkdirs()
        file.writeText("[partyroom_chestinv]\n0 = [\"not_an_item\", 1]\n1 = [\"coins\", 5]\n[partyroom_dropinv]\n")
        reload()
        assertEquals(1, chest.count)
        assertEquals(5, chest.count("coins"))
    }

    @ParameterizedTest
    @CsvSource("0,17", "50000,17", "50001,100", "150000,100", "150001,500", "999999,500", "1000000,1000", "2000000000,1000")
    fun `Value of the items decides the countdown`(value: Int, ticks: Int) {
        if (value > 0) {
            chest.add("coins", value)
        }

        pete.softTimers.start("party_room_drop")

        assertEquals(ticks, PartyRoomDrop.countdown)
        assertEquals(value >= 1_000_000, PartyRoomDrop.teleports)
        assertTrue(chest.isEmpty())
        assertEquals(value, dropping.count("coins"))
    }

    @Test
    fun `Countdown ends if Party Pete is removed`() {
        chest.add("coins", 1_000_000)
        pete.softTimers.start("party_room_drop")
        assertTrue(PartyRoomDrop.teleports)

        NPCs.clear()

        assertEquals(0, PartyRoomDrop.countdown)
        assertFalse(PartyRoomDrop.teleports)
    }

    @Test
    fun `Noted items are worth as much as unnoted ones`() {
        val price = get<ExchangeHistory>().marketPrice("rune_platebody")
        val amount = 1_000_000 / price + 1
        chest.add("rune_platebody_noted", amount)

        pete.softTimers.start("party_room_drop")

        assertEquals(1000, PartyRoomDrop.countdown)
    }

    @Test
    fun `Balloon bonanza takes exact coins and only runs once at a time`() {
        val player = createPlayer(LEVER.addX(-1))
        player.inventory.add("coins", 2500)
        val lever = createObject("party_room_lever", LEVER)

        player.pull(lever, "line1")
        assertEquals(1500, player.inventory.count("coins"))
        assertTrue(pete.softTimers.contains("party_room_drop"))

        tick(3)
        player.pull(lever, "line1")
        assertEquals(1500, player.inventory.count("coins"))
    }

    @Test
    fun `Lever does nothing without enough coins`() {
        val player = createPlayer(LEVER.addX(-1))
        player.inventory.add("coins", 499)
        val lever = createObject("party_room_lever", LEVER)

        player.pull(lever, "line1")
        player.dialogueContinue()
        player.pull(lever, "line2")

        assertEquals(499, player.inventory.count("coins"))
        assertFalse(pete.softTimers.contains("party_room_drop"))
        assertEquals(0, knights())
    }

    @Test
    fun `Bankers offer teleports to valuable drops`() {
        chest.add("coins", 1_000_000)
        pete.softTimers.start("party_room_drop")
        val tile = Tile(3012, 3355)
        val player = createPlayer(tile)
        val banker = createNPC("banker_falador", tile.addY(-1))

        player.npcOption(banker, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        assertEquals("dialogue_multi5", player.dialogue)
        player.dialogueOption("line3")
        player.skipDialogues()
        player.dialogueOption("line1")
        player.dialogueContinue()
        tick()

        assertTrue(player.tile in Areas["falador_party_room_teleport"])
        assertTrue(player.dialogue!!.startsWith("dialogue_npc_chat"))
    }

    @Test
    fun `Bankers don't teleport teleblocked players`() {
        chest.add("coins", 1_000_000)
        pete.softTimers.start("party_room_drop")
        val tile = Tile(3012, 3355)
        val player = createPlayer(tile)
        player.teleBlockCounter = 100
        val banker = createNPC("banker_falador", tile.addY(-1))

        player.npcOption(banker, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        player.dialogueOption("line3")
        player.skipDialogues()
        player.dialogueOption("line1")
        player.dialogueContinue()
        tick()

        assertEquals(tile, player.tile)
        assertTrue(player.containsMessage("A magical force has stopped you from teleporting."))
    }

    @ParameterizedTest
    @CsvSource("830,8 minutes", "200,2 minutes", "199,1 minute", "51,1 minute", "50,50", "3,3")
    fun `Time left is rounded down until the end`(ticks: Int, time: String) {
        chest.add("coins", 1_000_000)
        pete.softTimers.start("party_room_drop")

        tick(1000 - ticks)

        assertEquals(ticks, PartyRoomDrop.countdown)
        assertEquals(time, PartyRoomDrop.time())
    }

    @Test
    fun `Adverts say what's left once the balloons drop`() {
        val lucy = createNPC("lucy", Tile(3046, 3383, 1))
        chest.add("coins", 658_000)
        pete.softTimers.start("party_room_drop")
        tick()
        assertEquals("658K drop in the party room in 5 minutes!", lucy.visuals.say.text)

        tickIf(limit = 600) { PartyRoomDrop.countdown > 0 }
        dropping.clear()
        dropping.add("coins", 74_500)
        tick(2)

        assertEquals("74K drop in the party room happening now!", lucy.visuals.say.text)
    }

    @Test
    fun `Familiars can't be summoned in the party room`() {
        val player = createPlayer(Tile(3046, 3376))
        assertTrue(player.contains("no_summoning_message"))

        player.tele(Tile(3046, 3360))
        tick(2)

        assertFalse(player.contains("no_summoning_message"))
    }

    @Test
    fun `Knights sing then leave`() {
        val player = createPlayer(LEVER.addX(-1))
        player.inventory.add("coins", 1000)
        val lever = createObject("party_room_lever", LEVER)

        player.pull(lever, "line2")
        assertEquals(500, player.inventory.count("coins"))
        assertEquals(6, knights())
        tick(3)
        player.pull(lever, "line2")
        assertEquals(500, player.inventory.count("coins"))

        tickIf { knights() > 0 }
    }

    @Test
    fun `Knights are only summoned once in a tick`() {
        val first = createPlayer(LEVER.addX(-1))
        val second = createPlayer(LEVER.addX(-1))
        first.inventory.add("coins", 500)
        second.inventory.add("coins", 500)
        val lever = createObject("party_room_lever", LEVER)

        first.objectOption(lever, "Pull")
        second.objectOption(lever, "Pull")
        tickIf { first.dialogue == null || second.dialogue == null }
        first.dialogueOption("line2")
        second.dialogueOption("line2")
        tick(2)

        assertEquals(500, first.inventory.count("coins") + second.inventory.count("coins"))
        assertEquals(6, knights())
    }

    @Test
    fun `Balloons drop once the countdown ends`() {
        createPlayer(LEVER.addX(-1))
        pete.softTimers.start("party_room_drop")
        tick(17)
        assertEquals(0, balloons().size)

        tick(45)
        assertTrue(balloons().size > 150) { "${balloons().size} balloons" }

        tick(205)
        assertEquals(0, balloons().size)
        assertFalse(pete.softTimers.contains("party_room_drop"))
    }

    @Test
    fun `Only one player gets the item in a balloon`() {
        dropping.add("rune_scimitar")
        val tile = Tile(3046, 3376)
        val balloon = createObject("party_balloon_red", tile)
        val first = createPlayer(tile.addX(-1), "first")
        val second = createPlayer(tile.addX(1), "second")

        first.objectOption(balloon, "Burst")
        second.objectOption(balloon, "Burst")
        tick(6)

        assertEquals(1, FloorItems.at(tile).sumOf { it.amount })
        assertTrue(dropping.isEmpty())
        assertEquals(null, GameObjects.getLayer(tile, ObjectLayer.GROUND))
    }

    @Test
    fun `A balloon outside the Party Room is empty`() {
        dropping.add("rune_scimitar")
        val tile = Tile(3221, 3218)
        val balloon = createObject("party_balloon_red", tile)
        val player = createPlayer(tile.addX(-1), "outside")

        player.objectOption(balloon, "Burst")
        tick(6)

        assertEquals(null, GameObjects.getLayer(tile, ObjectLayer.GROUND))
        assertTrue(FloorItems.at(tile).isEmpty())
        assertFalse(dropping.isEmpty())
    }

    @Test
    fun `Stacks are split without losing any`() {
        setRandom(Random(1))
        dropping.add("lobster_noted", 1000)
        val tile = Tile(3046, 3376)
        val player = createPlayer(tile.addX(-1))
        repeat(10) {
            player.objectOption(createObject("party_balloon_blue", tile), "Burst")
            tick(5)
            assertEquals(1000, dropping.count("lobster_noted") + FloorItems.at(tile).sumOf { it.amount })
        }
        assertTrue(dropping.count("lobster_noted") < 1000)
    }

    @Test
    fun `Balloons can be empty`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        dropping.add("rune_scimitar")
        val tile = Tile(3046, 3376)
        val player = createPlayer(tile.addX(-1))

        player.objectOption(createObject("party_balloon_white", tile), "Burst")
        tick(5)

        assertEquals(1, dropping.count("rune_scimitar"))
        assertTrue(FloorItems.at(tile).isEmpty())
    }

    @Test
    fun `Fires can't be lit in the party room`() {
        val player = createPlayer(Tile(3046, 3376))
        player.levels.set(Skill.Firemaking, 99)
        player.inventory.add("tinderbox")
        player.inventory.add("logs")

        player.itemOnItem(0, 1)
        tick(2)

        assertTrue(player.containsMessage("Lighting a fire in the party room would be a safety hazard!"))
        assertEquals(1, player.inventory.count("logs"))
    }

    @Test
    fun `Items can't be telegrabbed in the party room`() {
        val player = createPlayer(Tile(3046, 3376))
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("law_rune", 1)
        player.inventory.add("air_rune", 1)
        val item = createFloorItem("bones", Tile(3048, 3376))

        player.interfaceOnFloorItem("modern_spellbook", "telekinetic_grab", item)
        tick(6)

        assertEquals(1, player.inventory.count("law_rune"))
        assertEquals(1, FloorItems.at(item.tile).size)
    }

    @Test
    fun `Talking to Party Pete completes the Falador task`() {
        val player = createPlayer(pete.tile.addX(1))

        player.npcOption(pete, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()

        assertTrue(player["going_along_with_the_fro_task", false])
    }

    @Test
    fun `Lucy sells beer`() {
        val player = createPlayer(Tile(3045, 3376))
        val lucy = createNPC("lucy", Tile(3046, 3376))
        player.inventory.add("coins", 2)

        player.npcOption(lucy, "Talk-to")
        tick(2)
        player.dialogueContinue(5)
        player.dialogueOption("line1")
        player.dialogueContinue(3)

        assertEquals(1, player.inventory.count("beer"))
        assertEquals(0, player.inventory.count("coins"))
    }

    private fun viewer(): Player {
        val player = createPlayer(CHEST.addX(-1))
        player.objectOption(createObject("party_room_chest_open", CHEST), "Deposit")
        tick(2)
        assertTrue(player.hasOpen("party_room_dropping"))
        return player
    }

    private fun Player.offer(id: String, option: String) {
        val slot = inventory.indexOf(id)
        interfaceOption("party_room_side", "inventory", option, item = inventory[slot], slot = slot)
        tick()
    }

    private fun Player.pull(lever: GameObject, option: String) {
        objectOption(lever, "Pull")
        tickIf { dialogue == null }
        dialogueOption(option)
        tick()
    }

    private fun reload() {
        Spawn.world(configFiles)
    }

    private fun knights() = NPCs.at(LEVER.regionLevel).count { it.id == "party_room_knight" }

    private fun balloons() = Areas["falador_party_room"].mapNotNull { GameObjects.getLayer(it, ObjectLayer.GROUND) }.filter { it.id.startsWith("party_balloon") }

    companion object {
        private val CHEST = Tile(3054, 3376)
        private val LEVER = Tile(3054, 3378)
    }
}
