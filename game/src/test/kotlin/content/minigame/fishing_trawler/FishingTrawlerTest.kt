package content.minigame.fishing_trawler

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.player.bank.bank
import content.skill.summoning.follower
import dialogueOption
import equipItem
import interfaceOnItem
import interfaceOption
import itemOnItem
import itemOption
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FishingTrawlerTest : WorldTest() {

    private lateinit var murphy: NPC

    // Nothing left to chance happens
    private val calm = object : FakeRandom() {
        override fun nextInt(until: Int) = until - 1
        override fun nextInt(from: Int, until: Int) = until - 1
    }

    // Everything left to chance happens
    private val storm = object : FakeRandom() {
        override fun nextInt(until: Int) = 0
        override fun nextInt(from: Int, until: Int) = from
    }

    private val Player.catch: Inventory
        get() = inventories.inventory("trawler_rewardinv")

    @BeforeEach
    fun setup() {
        setRandom(calm)
        TrawlerLeaks.reset()
        TrawlerNet.reset()
        murphy = createNPC("murphy_fishing_trawler", Tile(1885, 4825))
        createNPC("murphy_fishing_trawler_2", Tile(2013, 4825))
    }

    private fun fisher(name: String = "fisher", tile: Tile = Tile(2676, 3170), fishing: Int = 99): Player = createPlayer(tile, name) {
        it.levels.set(Skill.Fishing, fishing)
        it.experience.set(Skill.Fishing, Level.experience(Skill.Fishing, fishing))
    }

    private fun gangplank() = GameObjects.at(Tile(2675, 3170, 0)).plus(GameObjects.at(Tile(2675, 3170, 1))).first { it.id == "fishing_trawler_gangplank_enter" }

    private fun board(player: Player) {
        player.objectOption(gangplank(), "Cross")
        tickIf { player.tile.level != 1 }
        tick(2)
    }

    /**
     * Skips to the first step of the trip
     */
    private fun sail(vararg players: Player) {
        for (player in players) {
            player.tele(2672, 3170, 1)
        }
        tick(2)
        murphy["trawler_departure"] = 1
        tickIf { !murphy.contains("trawler_step") }
        tickIf { murphy["trawler_step", 0] == 0 }
        for (player in players) {
            player.close("fishing_trawler_help")
        }
    }

    private fun step() {
        val step = murphy["trawler_step", 0]
        tickIf { murphy["trawler_step", -1] == step }
        tick(2)
    }

    private fun at(tile: Tile): GameObject? = GameObjects.getLayer(tile, ObjectLayer.GROUND)

    private fun leak(x: Int = 1888, y: Int = 4826): GameObject {
        at(Tile(x, y))!!.let { GameObjects.replace(it, "fishing_trawler_leak") }
        at(Tile(x + 128, y))!!.let { GameObjects.replace(it, "fishing_trawler_leak") }
        return at(Tile(x, y))!!
    }

    @Test
    fun `Fishing level is needed to board`() {
        val player = fisher(fishing = 14)
        player.objectOption(gangplank(), "Cross")
        tick(5)
        assertNotNull(player.dialogue)
        assertEquals(0, player.tile.level)
        assertFalse(murphy.softTimers.contains("fishing_trawler"))
    }

    @Test
    fun `Pets can't be brought aboard`() {
        val player = fisher()
        player.inventory.add("pet_kitten")
        player.objectOption(gangplank(), "Cross")
        tick(5)
        assertNotNull(player.dialogue)
        assertEquals(0, player.tile.level)
    }

    @Test
    fun `First player aboard starts the countdown`() {
        val player = fisher()
        board(player)
        assertTrue(player.tile in Areas["fishing_trawler_port"])
        assertTrue(player.containsMessage("Trawler will leave in 1 minute."))
        player.skipDialogues()
        tick(100)
        assertTrue(player.containsMessage("Trawler will leave in 30 seconds."))
        assertTrue(player.containsMessage("Trawler will leave in 20 seconds."))
        assertTrue(player.containsMessage("Trawler will leave in 10 seconds."))
        assertTrue(player.hasOpen("journey_ship"))
        tick(22)
        assertTrue(player.tile in Areas["fishing_trawler_hold"])
        assertFalse(player.hasOpen("journey_ship"))
        assertTrue(player.hasOpen("fishing_trawler_overlay"))
        assertTrue(player.hasOpen("fishing_trawler_help"))
        assertEquals(1000, player["fishing_trawler_activity", 0])
    }

    @Test
    fun `Trawler stays in port when everyone gets off`() {
        val player = fisher()
        board(player)
        player.skipDialogues()
        val exit = GameObjects.at(Tile(2673, 3170, 1)).plus(GameObjects.at(Tile(2673, 3170, 0))).first { it.id == "fishing_trawler_gangplank_exit" }
        player.objectOption(exit, "Cross")
        tickIf { player.tile.level != 0 }
        tick(2)
        assertEquals(Tile(2675, 3170), player.tile)
        assertFalse(murphy.softTimers.contains("fishing_trawler"))
    }

    @Test
    fun `Late arrivals wait for the next trip`() {
        val player = fisher()
        sail(player)
        val late = fisher("late")
        board(late)
        assertTrue(late.containsMessage("There is already someone on a fishing trip!"))
        assertFalse(late["fishing_trawler_crew", false])
        TrawlerWreck.sink(player)
        tickIf { murphy.contains("trawler_step") }
        assertTrue(late.containsMessage("Trawler will leave in 1 minute."))
        assertTrue(murphy["trawler_departure", 0] > 0)
    }

    @Test
    fun `Leaving as the ship sets sail stays ashore`() {
        val player = fisher()
        board(player)
        player.skipDialogues()
        player.levels.set(Skill.Magic, 99)
        Teleport.teleport(player, Tile(3213, 3424), "modern")
        murphy["trawler_departure"] = 1
        tickIf { !murphy.contains("trawler_step") }
        assertTrue(player["fishing_trawler_crew", false])
        tick(30)
        assertEquals(Tile(3213, 3424), player.tile)
        assertFalse(player["fishing_trawler_crew", false])
        assertFalse(player.hasOpen("fishing_trawler_overlay"))
        assertFalse(player.contains("no_summoning_message"))
    }

    @Test
    fun `Losing crew doesn't sink the ship`() {
        val player = fisher()
        val other = fisher("other")
        sail(player, other)
        murphy["trawler_water"] = 110
        TrawlerWreck.sink(other)
        step()
        assertTrue(player["fishing_trawler_crew", false])
        assertEquals(2, player["fishing_trawler_crew_size", 0])
    }

    @Test
    fun `Dying at sea is safe`() {
        val player = fisher()
        player.inventory.add("rope", 10)
        sail(player)
        player.directHit(player.levels.get(Skill.Constitution))
        tick(10)
        assertFalse(FishingTrawler.atSea(player))
        assertFalse(player["fishing_trawler_crew", false])
        assertEquals(10, player.inventory.count("rope"))
    }

    @Test
    fun `Dying on the barrel is safe`() {
        val player = fisher()
        player.inventory.add("rope", 10)
        sail(player)
        TrawlerWreck.sink(player)
        tick(2)
        player.levels.set(Skill.Constitution, 20)
        player.tele(1950, 4826)
        player.objectOption(at(Tile(1950, 4827))!!, "Climb-on")
        tick(2)
        player.skipDialogues()
        tick(10)
        assertFalse(player.containsMessage("You make it to the shore tired and weary."))
        assertFalse(FishingTrawler.atSea(player))
        assertEquals(10, player.inventory.count("rope"))
    }

    @Test
    fun `Familiars can't be summoned aboard`() {
        val player = fisher()
        player.levels.set(Skill.Summoning, 99)
        player.experience.set(Skill.Summoning, 14000000.0)
        player.inventory.add("spirit_wolf_pouch")
        board(player)
        player.skipDialogues()
        player.itemOption("Summon", "spirit_wolf_pouch")
        tick(4)
        assertTrue(player.containsMessage("You can't summon a familiar on the trawler."))
        sail(player)
        player.itemOption("Summon", "spirit_wolf_pouch")
        tick(4)
        assertNull(player.follower)
        assertTrue(player.inventory.contains("spirit_wolf_pouch"))
        player.tele(3221, 3218)
        tick()
        player.itemOption("Summon", "spirit_wolf_pouch")
        tick(4)
        assertNotNull(player.follower)
    }

    @Test
    fun `Changing weapon doesn't stop a player swimming`() {
        val player = fisher()
        player.inventory.add("bronze_sword")
        sail(player)
        TrawlerWreck.sink(player)
        tick(2)
        val swimming = player.appearance.emote
        player.equipItem("bronze_sword")
        tick()
        assertTrue(player.equipment.contains("bronze_sword"))
        assertEquals(swimming, player.appearance.emote)
    }

    @Test
    fun `Overlay counts down twelve minutes`() {
        val player = fisher()
        sail(player)
        assertEquals(1, player["fishing_trawler_crew_size", 0])
        assertEquals(11, player["fishing_trawler_minutes", 0])
        murphy["trawler_step"] = 219
        player["fishing_trawler_activity"] = 1000
        step()
        assertEquals(1, player["fishing_trawler_minutes", 0])
    }

    @Test
    fun `Leaks let in water until filled`() {
        val player = fisher()
        player.inventory.add("swamp_paste", 5)
        sail(player)
        val leak = leak()
        step()
        assertEquals(1, player["fishing_trawler_water_level", 0])
        player["fishing_trawler_activity"] = 500
        // Leaks on the north side are only reachable from the west
        player.tele(1887, 4826)
        player.objectOption(leak, "Fill")
        tick(3)
        assertEquals(4, player.inventory.count("swamp_paste"))
        assertEquals("fishing_trawler_leak_repaired", at(Tile(1888, 4826))?.id)
        assertEquals("fishing_trawler_leak_repaired", at(Tile(2016, 4826))?.id)
        assertTrue(player["fishing_trawler_activity", 0] > 500)
        val water = murphy["trawler_water", 0]
        step()
        assertEquals(water, murphy["trawler_water", 0])
    }

    @Test
    fun `Leaks can't be filled without paste`() {
        val player = fisher()
        sail(player)
        val leak = leak()
        player.tele(1888, 4825)
        player.objectOption(leak, "Fill")
        tick(3)
        assertTrue(player.containsMessage("You'll need some swamp paste to fill that."))
        assertEquals("fishing_trawler_leak", at(Tile(1888, 4826))?.id)
    }

    @Test
    fun `Paste is wasted on a leak somebody else fills first`() {
        val first = fisher("first")
        val second = fisher("second")
        first.inventory.add("swamp_paste", 1)
        second.inventory.add("swamp_paste", 1)
        sail(first, second)
        val leak = leak()
        first.tele(1887, 4826)
        second.tele(1887, 4826)
        first.objectOption(leak, "Fill")
        second.objectOption(leak, "Fill")
        tick(3)
        assertEquals(0, first.inventory.count("swamp_paste"))
        assertEquals(0, second.inventory.count("swamp_paste"))
    }

    @Test
    fun `Hull only springs so many leaks`() {
        setRandom(storm)
        TrawlerLeaks.spring(1)
        assertEquals(4, TrawlerLeaks.open())
        TrawlerLeaks.spring(10)
        assertEquals(9, TrawlerLeaks.open())
        TrawlerLeaks.reset()
        assertEquals(0, TrawlerLeaks.open())
        for (x in 1885..1892) {
            assertEquals("fishing_trawler_hull", at(Tile(x, 4823))?.id)
            assertEquals("fishing_trawler_hull", at(Tile(x + 128, 4826))?.id)
        }
    }

    @Test
    fun `Ripped net catches nothing until fixed with rope`() {
        val player = fisher()
        player.levels.set(Skill.Crafting, 99)
        sail(player)
        TrawlerNet.rip()
        setRandom(object : FakeRandom() {
            // Would be a catch, but no more rips
            override fun nextInt(until: Int) = if (until == 5) 0 else until - 1
        })
        step()
        assertTrue(player["fishing_trawler_net_ripped", false])
        assertEquals(0, murphy["trawler_catch", 0])
        player.tele(1883, 4826, 1)
        val net = at(Tile(1880, 4826, 1))!!
        assertEquals("fishing_trawler_net_ripped", net.id)
        player.objectOption(net, "Inspect")
        tickIf { !player.containsMessage("You'll need some rope to fix it.") }
        player.inventory.add("rope", 2)
        player["fishing_trawler_activity"] = 100
        player.objectOption(at(Tile(1880, 4826, 1))!!, "Inspect")
        tickIf { TrawlerNet.ripped() }
        assertTrue(player.containsMessage("You manage to fix the net."))
        assertEquals(1, player.inventory.count("rope"))
        assertTrue(player["fishing_trawler_activity", 0] > 250)
        assertEquals("fishing_trawler_net", at(Tile(2008, 4826, 1))?.id)
        assertEquals("fishing_trawler_net_2", at(Tile(2008, 4819, 1))?.id)
        step()
        assertTrue(murphy["trawler_catch", 0] > 0)
    }

    @Test
    fun `Net is difficult to repair`() {
        val player = fisher()
        player.inventory.add("rope", 1)
        sail(player)
        TrawlerNet.rip()
        player.tele(1883, 4826, 1)
        player.objectOption(at(Tile(1880, 4826, 1))!!, "Inspect")
        tickIf { !player.containsMessage("You fail to repair the net in the harsh conditions.") }
        assertTrue(TrawlerNet.ripped())
        assertEquals(1, player.inventory.count("rope"))
    }

    @Test
    fun `Ladders lead between the hold and deck`() {
        val player = fisher()
        sail(player)
        player.tele(1885, 4826)
        player.objectOption(at(Tile(1884, 4826))!!, "Climb-up")
        tick(3)
        assertEquals(Tile(1883, 4826, 1), player.tile)
        player.objectOption(at(Tile(1884, 4826, 1))!!, "Climb-down")
        tick(3)
        assertEquals(Tile(1885, 4826), player.tile)
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 3, 4])
    fun `Climbing while the ship floods leads to the right ship`(ticks: Int) {
        val player = fisher()
        sail(player)
        player.tele(1885, 4826)
        murphy["trawler_water"] = 30
        tickIf { murphy.softTimers.remaining("fishing_trawler") != ticks }
        player.objectOption(at(Tile(1884, 4826))!!, "Climb-up")
        tick(6)
        assertTrue(FishingTrawler.flooded())
        assertEquals(Tile(2008, 4816).region, player.tile.region)
    }

    @Test
    fun `Flooded hold can be bailed out`() {
        val player = fisher()
        player.inventory.add("bailing_bucket")
        sail(player)
        player.tele(1888, 4825)
        player.itemOption("Bail-with", "bailing_bucket")
        tick(2)
        assertTrue(player.containsMessage("I don't really need to bail yet."))
        leak()
        murphy["trawler_water"] = 29
        step()
        assertEquals(Tile(2016, 4825), player.tile)
        assertEquals("fishing_trawler_leak", at(Tile(2016, 4826))?.id)
        TrawlerLeaks.reset()
        player["fishing_trawler_activity"] = 500
        murphy["trawler_water"] = 1
        player.itemOption("Bail-with", "bailing_bucket")
        tick(2)
        assertTrue(player.inventory.contains("bailing_bucket_full"))
        assertEquals(0, murphy["trawler_water", -1])
        assertTrue(player["fishing_trawler_activity", 0] > 500)
        tickIf { player.tile.x > 1984 }
        assertEquals(Tile(1888, 4825), player.tile)
        player.itemOption("Empty", "bailing_bucket_full")
        tick(2)
        assertTrue(player.containsMessage("You tip the water over the side."))
        assertTrue(player.inventory.contains("bailing_bucket"))
    }

    @ParameterizedTest
    @CsvSource("1,100", "2,125", "3,150", "4,175", "6,175")
    fun `Bigger crews can take on more water`(crew: Int, capacity: Int) {
        val players = Array(crew) { fisher("fisher$it") }
        sail(*players)
        murphy["trawler_water"] = capacity - 1
        step()
        assertTrue(players.all { it["fishing_trawler_crew", false] })
        murphy["trawler_water"] = capacity
        tickIf { murphy.contains("trawler_step") }
        tick(2)
        assertTrue(players.all { it.tile in Areas["fishing_trawler_wreck"] })
        assertFalse(players.any { it["fishing_trawler_crew", false] })
        assertFalse(players.any { it.hasOpen("fishing_trawler_overlay") })
    }

    @Test
    fun `Barrel floats a sunken player to shore`() {
        val player = fisher()
        sail(player)
        TrawlerWreck.sink(player)
        tick(2)
        player.itemOption("Bail-with", "bailing_bucket")
        player.tele(1950, 4826)
        player.objectOption(at(Tile(1950, 4827))!!, "Climb-on")
        tick(2)
        player.skipDialogues()
        tick(3)
        assertTrue(player.tile in Areas["fishing_trawler_shore"])
        assertTrue(player.containsMessage("You make it to the shore tired and weary."))
        assertEquals(player.levels.getMax(Skill.Constitution) - 20, player.levels.get(Skill.Constitution))
        assertFalse(player["fishing_trawler_swimming", false])
    }

    @Test
    fun `Idle crew are thrown overboard`() {
        val player = fisher()
        sail(player)
        player["fishing_trawler_activity"] = 260
        step()
        assertTrue(player["fishing_trawler_activity_warning", false])
        assertTrue(player.containsMessage("activity bar is getting low"))
        player["fishing_trawler_activity"] = 25
        tickIf { player["fishing_trawler_crew", false] }
        tick(2)
        assertTrue(player.tile in Areas["fishing_trawler_wreck"])
    }

    @Test
    fun `Murphy can be made to turn back`() {
        val player = fisher()
        val other = fisher("other")
        sail(player, other)
        player.npcOption(murphy, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        tick(3)
        assertTrue(player.tile in Areas["fishing_trawler_wreck"])
        assertTrue(other["fishing_trawler_crew", false])
        assertTrue(murphy.contains("trawler_step"))
    }

    @Test
    fun `Can't teleport away from sea`() {
        val player = fisher()
        sail(player)
        assertFalse(Teleport.takeOff(player, "modern", "varrock_teleport"))
        assertTrue(player.containsMessage("You're too far from shore to teleport!"))
        player.tele(3221, 3218)
        tick()
        assertTrue(Teleport.takeOff(player, "modern", "varrock_teleport"))
        assertFalse(player["fishing_trawler_crew", false])
        assertFalse(player.hasOpen("fishing_trawler_overlay"))
    }

    @Test
    fun `Logging out leaves the crew`() {
        val player = fisher()
        sail(player)
        // Would pick the south east corner, which is water
        setRandom(object : FakeRandom() {
            private var picks = 0
            override fun nextInt(from: Int, until: Int) = if (picks++ < 2) (if (picks == 1) until - 1 else from) else from
        })
        Despawn.player(player)
        assertTrue(player.tile in Areas["fishing_trawler_shore"])
        assertFalse(player.tile == Tile(2675, 3221))
    }

    @Test
    fun `Catch is shared between the crew`() {
        val player = fisher()
        val other = fisher("other", fishing = 40)
        sail(player, other)
        murphy["trawler_catch"] = 40
        murphy["trawler_step"] = 239
        val experience = player.experience.get(Skill.Fishing)
        tickIf { murphy.contains("trawler_step") }
        tick(2)
        assertTrue(player.containsMessage("Murphy turns the boat towards shore."))
        assertTrue(player.hasOpen("journey_ship"))
        assertFalse(player.hasOpen("fishing_trawler_overlay"))
        // Never being lucky leaves everyone with the last fish available
        assertEquals(10, player.catch.count("raw_shrimps"))
        assertEquals(10, other.catch.count("raw_shrimps"))
        assertEquals(40.0, player.experience.get(Skill.Fishing) - experience)
        tick(25)
        assertTrue(player.tile in Areas["fishing_trawler_pier"])
        assertFalse(player.hasOpen("journey_ship"))
    }

    @ParameterizedTest
    @CsvSource("99,raw_manta_ray,46", "80,raw_sea_turtle,38", "76,raw_shark,44", "50,raw_swordfish,40", "40,raw_lobster,36", "35,raw_tuna,32", "16,oyster,4", "15,raw_anchovies,16")
    fun `Best fish depends on level`(level: Int, fish: String, xp: Double) {
        setRandom(storm)
        val player = fisher(fishing = level)
        player.experience.set(Skill.Fishing, 1000000.0)
        player.levels.set(Skill.Fishing, level)
        TrawlerCatch.land(player, 3)
        assertEquals(3, player.catch.count(fish))
        // Two bits of junk
        assertEquals(2, player.catch.count("broken_arrow"))
        assertEquals(xp * 3 + 10, player.experience.get(Skill.Fishing) - 1000000.0, 0.01)
    }

    private fun inspectNet(player: Player) {
        val net = GameObjects.at(Tile(2666, 3167, 1)).plus(GameObjects.at(Tile(2666, 3167))).first { it.id == "fishing_trawler_net_catch" }
        player.objectOption(net, "Inspect")
        tickIf(20) { !player.hasOpen("fishing_trawler_catch") && player.dialogue == null }
    }

    @Test
    fun `Can't take other people's fish`() {
        val player = fisher(tile = Tile(2667, 3161))
        inspectNet(player)
        assertNotNull(player.dialogue)
        assertFalse(player.hasOpen("fishing_trawler_catch"))
    }

    @Test
    fun `Catch can be withdrawn, banked and dropped`() {
        val player = fisher(tile = Tile(2667, 3161))
        player.catch.add("raw_manta_ray", 30)
        player.catch.add("raw_shark", 5)
        player.catch.add("old_boot", 2)
        inspectNet(player)
        assertTrue(player.hasOpen("fishing_trawler_catch"))
        player.interfaceOption("fishing_trawler_catch", "items", "Withdraw", item = player.catch[0], slot = 0)
        tick()
        assertEquals(1, player.inventory.count("raw_manta_ray"))
        player.interfaceOption("fishing_trawler_catch", "items", "Withdraw-All", item = player.catch[0], slot = 0)
        tick()
        assertEquals(28, player.inventory.count("raw_manta_ray"))
        assertEquals(2, player.catch.count("raw_manta_ray"))
        InterfaceApi.swap(player, "fishing_trawler_catch:items", "fishing_trawler_catch:deposit_box", 1, -1)
        assertEquals(5, player.bank.count("raw_shark"))
        assertEquals(0, player.catch.count("raw_shark"))
        player.close("fishing_trawler_catch")
        assertTrue(player.catch.isEmpty())
        assertEquals(4, FloorItems.at(player.tile).size)
    }

    @Test
    fun `Uncollected catch is lost on the next trip`() {
        val player = fisher()
        player.catch.add("raw_shark", 5)
        sail(player)
        assertTrue(player.catch.isEmpty())
    }

    @Test
    fun `Only fishing is trained at sea`() {
        val player = fisher()
        player.levels.set(Skill.Magic, 99)
        player.levels.set(Skill.Fletching, 99)
        player.experience.set(Skill.Magic, 14000000.0)
        player.experience.set(Skill.Fletching, 14000000.0)
        sail(player)
        player.inventory.add("feather", 15)
        player.inventory.add("bronze_bolts_unf", 10)
        player.inventory.add("bronze_dart_tip", 10)
        player.inventory.add("arrow_shaft", 15)
        player.inventory.add("headless_arrow", 15)
        player.inventory.add("bronze_arrowtips", 15)
        player.inventory.add("logs", "knife", "vial", "sapphire_ring")
        for ((from, to) in listOf("feather" to "bronze_bolts_unf", "feather" to "bronze_dart_tip", "feather" to "arrow_shaft", "bronze_arrowtips" to "headless_arrow", "knife" to "logs")) {
            val blocked = player.messagesCount()
            player.itemOnItem(from, to)
            tick()
            assertEquals(blocked + 1, player.messagesCount(), "$from on $to")
        }
        for (spell in listOf("high_level_alchemy", "low_level_alchemy", "enchant_level_1")) {
            val blocked = player.messagesCount()
            player.interfaceOnItem("modern_spellbook", spell, item = player.inventory[player.inventory.indexOf("sapphire_ring")], slot = player.inventory.indexOf("sapphire_ring"))
            tick()
            assertEquals(blocked + 1, player.messagesCount(), spell)
        }
        for ((book, spell) in listOf("lunar_spellbook" to "humidify", "modern_spellbook" to "enchant_crossbow_bolt")) {
            val blocked = player.messagesCount()
            player.open(book)
            player.interfaceOption(book, spell, "Cast")
            tick()
            assertEquals(blocked + 1, player.messagesCount(), spell)
        }
        assertEquals(14000000.0, player.experience.get(Skill.Fletching))
        player.tele(3221, 3218)
        tick()
        player.itemOnItem("feather", "bronze_bolts_unf")
        tick()
        assertEquals(10, player.inventory.count("bronze_bolts"))
    }

    private fun Player.messagesCount() = messages.count { it == "You can't do that on the trawler." }
}
