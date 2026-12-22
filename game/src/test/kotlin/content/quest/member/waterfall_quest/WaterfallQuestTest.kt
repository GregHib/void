package content.quest.member.waterfall_quest

import WorldTest
import containsMessage
import content.entity.player.modal.book.Books
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.praying
import dialogueOption
import interfaceOption
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.spyk
import io.mockk.unmockkObject
import io.mockk.verify
import itemOnObject
import itemOption
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.encode.zone.GraphicAddition
import world.gregs.voidps.network.login.protocol.encode.zone.ZoneUpdate
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WaterfallQuestTest : WorldTest() {
    override var loadNpcs = true

    private val pillars = listOf(Tile(2562, 9910), Tile(2562, 9912), Tile(2562, 9914), Tile(2569, 9910), Tile(2569, 9912), Tile(2569, 9914))
    private val runes = listOf("air_rune", "water_rune", "earth_rune")
    private val allRunes = (1 shl 18) - 1

    private fun finishDialogue(player: Player) {
        repeat(20) {
            tick()
            if (player.dialogue != null) player.skipDialogues()
        }
    }

    private fun journalLines(player: Player): List<String> {
        val interfaces = spyk(player.interfaces)
        player.interfaces = interfaces
        val lines = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(lines)) } answers { callOriginal() }
        InterfaceApi.openQuestJournal(player, "waterfall_quest")
        player.interfaces.close("quest_scroll")
        return lines
    }

    private fun hadleyText(player: Player): List<String> {
        val interfaces = spyk(player.interfaces)
        player.interfaces = interfaces
        val lines = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(lines)) } answers { callOriginal() }
        player.npcOption(NPCs.find(player.tile.regionLevel, "hadley"), "Talk-to")
        tick(8)
        player.skipDialogues()
        return lines
    }

    @Test
    fun `Read tombstone opens stone inscription and close dismisses it`() {
        val player = createPlayer(Tile(2558, 3443))
        player.objectOption(GameObjects.find(Tile(2558, 3444), "glarials_tombstone"), "Read")
        tick(6)
        assertTrue(player.dialogue != null)
        player.skipDialogues()
        tick()
        assertTrue(player.hasOpen("glarials_tombstone_inscription"))
        player.interfaceOption("glarials_tombstone_inscription", "close", "Close")
        tick()
        assertFalse(player.hasOpen("glarials_tombstone_inscription"))
    }

    @Test
    fun `Hudon cannot hear from bank and Gerald waits for Talk-to after swimming downstream`() {
        val player = createPlayer(Tile(2511, 3483))
        player["god_mode"] = true
        player["waterfall_quest"] = "started"
        player.npcOption(NPCs.find(player.tile.regionLevel, "hudon"), "Talk-to")
        tick(2)
        assertEquals("dialogue_message2", player.dialogue)
        player.skipDialogues()
        assertEquals("started", player["waterfall_quest", "unstarted"])
        player.tele(2511, 3481)
        player["waterfall_quest"] = "found_hudon"
        val standing = player.appearance.emote
        player.objectOption(GameObjects.find(Tile(2512, 3468), "waterfall_rock"), "Swim to")
        tickIf(30) { player.tile != Tile(2527, 3413) }
        assertEquals(Tile(2527, 3413), player.tile)
        assertEquals("dialogue_message1", player.dialogue)
        assertEquals(standing, player.appearance.emote)
        player.skipDialogues()
        assertEquals(null, player.dialogue)
        player.npcOption(NPCs.find(player.tile.regionLevel, "gerald"), "Talk-to")
        tick(2)
        assertTrue(player.dialogue != null)
        finishDialogue(player)
        assertEquals(null, player.dialogue)
        assertEquals("found_hudon", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Almera and Hudon return visits preserve quest progress`() {
        val player = createPlayer(Tile(2522, 3497))
        val almera = NPCs.find(player.tile.regionLevel, "almera")
        for (stage in listOf("started", "found_hudon", "read_book", "entered_tomb", "entered_dungeon", "completed")) {
            player.tele(2522, 3497)
            player["waterfall_quest"] = stage
            player.npcOption(almera, "Talk-to")
            tick(2)
            player.skipDialogues()
            assertEquals(stage, player["waterfall_quest", "unstarted"])
            player.tele(2511, 3481)
            player.npcOption(NPCs.find(player.tile.regionLevel, "hudon"), "Talk-to")
            tick(2)
            player.skipDialogues()
            assertEquals(if (stage == "started") "found_hudon" else stage, player["waterfall_quest", "unstarted"])
        }
    }

    @Test
    fun `Waterfall entrance accepts carried or worn amulet`() {
        val player = createPlayer(Tile(2511, 3463))
        player["waterfall_quest"] = "entered_tomb"
        player["god_mode"] = true
        player.inventory.add("glarials_amulet")
        player.inventory.add("glarials_urn")
        val entrance = GameObjects.find(Tile(2511, 3464), "waterfall_entrance")
        player.objectOption(entrance, "Enter")
        tick(6)
        assertEquals(Tile(2575, 9861), player.tile)
        assertEquals("entered_dungeon", player["waterfall_quest", "unstarted"])
        player.tele(2511, 3463)
        player["waterfall_quest"] = "entered_tomb"
        player.inventory.remove("glarials_amulet")
        player.equipment.add("glarials_amulet")
        player.objectOption(entrance, "Enter")
        tick(6)
        assertEquals(Tile(2575, 9861), player.tile)
        assertEquals("entered_dungeon", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Declining start leaves quest unstarted and Hadley topics return to choices`() {
        val player = createPlayer(Tile(2522, 3497))
        player.npcOption(NPCs.find(player.tile.regionLevel, "almera"), "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        assertEquals("unstarted", player["waterfall_quest", "unstarted"])
        assertEquals(null, player.dialogue)
        player.npcOption(NPCs.find(player.tile.regionLevel, "almera"), "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals("started", player["waterfall_quest", "unstarted"])
        player.tele(2520, 3427)
        player.npcOption(NPCs.find(player.tile.regionLevel, "hadley"), "Talk-to")
        tick(8)
        player.skipDialogues()
        player.dialogueOption(2) // Where else is worth visiting
        player.skipDialogues()
        player.dialogueOption(2) // I don't like nature, it gives me a rash!
        player.skipDialogues()
        assertEquals(null, player.dialogue)
    }

    @Test
    fun `Accept quest and talk to Hudon across river from crash island`() {
        val player = createPlayer(Tile(2522, 3497))
        player.npcOption(NPCs.find(player.tile.regionLevel, "almera"), "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals("started", player["waterfall_quest", "unstarted"])
        player.tele(2510, 3493)
        player.objectOption(GameObjects.find(Tile(2509, 3493), "waterfall_raft"), "Board")
        tick(8)
        val crashIsland = Tile(2512, 3481)
        assertEquals(crashIsland, player.tile)
        player.npcOption(NPCs.find(player.tile.regionLevel, "hudon"), "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals("found_hudon", player["waterfall_quest", "unstarted"])
        assertEquals(crashIsland, player.tile)
    }

    @Test
    fun `Read history free Golrie and recover lost pebble`() {
        val player = createPlayer(Tile(2519, 3427, 1))
        player["waterfall_quest"] = "found_hudon"
        val genericBookcase = GameObjects.find(Tile(2520, 3430, 1), "yanille_bookcase")
        player.objectOption(genericBookcase, "Search")
        tick(12)
        assertTrue(player.messages.any { it in setOf("None of them look very interesting.", "You find nothing to interest you.", "You don't find anything that you'd ever want to read.") })
        val bookcase = GameObjects.find(Tile(2520, 3426, 1), "waterfall_bookcase")
        player.objectOption(bookcase, "Search")
        tickIf(20) { !player.inventory.contains("book_on_baxtorian") }
        assertTrue(player.inventory.contains("book_on_baxtorian"), "${player.tile}: ${player.messages}")
        assertTrue(player.messages.any { it == "You search the bookcase..." })
        assertTrue(player.messages.any { it.contains("You find a book named 'Book on Baxtorian'") })
        player.objectOption(bookcase, "Search")
        tick(12)
        assertEquals(1, player.inventory.count("book_on_baxtorian"))
        assertTrue(player.messages.contains("You find nothing of interest."))
        player.itemOption("Read", "book_on_baxtorian")
        tick(2)
        assertEquals("book_on_baxtorian", player["book", ""])
        assertEquals("read_book", player["waterfall_quest", "unstarted"])
        player.tele(2548, 9564, 0)
        player.objectOption(GameObjects.find(Tile(2548, 9565), "crate_10"), "Search")
        tick(12)
        assertTrue(player.inventory.contains("a_key"), "${player.tile}: ${player.messages}")
        player.tele(2515, 9574)
        player.itemOnObject(GameObjects.find(Tile(2515, 9575), "golrie_gate_waterfall_quest_closed"), player.inventory.indexOf("a_key"))
        finishDialogue(player)
        assertTrue(player["waterfall_golrie_freed", false])
        tickIf(20) { player.tile != Tile(2515, 9576) }
        assertEquals(Tile(2515, 9576), player.tile)
        val golrie = NPCs.find(player.tile.regionLevel, "golrie")
        player.npcOption(golrie, "Talk-to")
        finishDialogue(player)
        assertEquals("read_book", player["waterfall_quest", "unstarted"])
        assertTrue(player.inventory.contains("glarials_pebble"))
        assertFalse(player.inventory.contains("a_key"))
        assertTrue(player["waterfall_golrie_key_given", false])
        player.inventory.remove("glarials_pebble")
        player.npcOption(golrie, "Talk-to")
        finishDialogue(player)
        assertEquals(1, player.inventory.count("glarials_pebble"))
        player.tele(2515, 9576)
        player.objectOption(GameObjects.find(Tile(2515, 9575), "golrie_gate_waterfall_quest_closed"), "Open")
        tickIf(20) { player.tile != Tile(2515, 9575) }
        assertEquals(Tile(2515, 9575), player.tile)
    }

    @Test
    fun `Future Glouphrie dialogue gives missing items and returns to its choices`() {
        val player = createPlayer(Tile(2515, 9576))
        player["waterfall_quest"] = "completed"
        player["path_of_glouphrie"] = "completed"
        player.npcOption(NPCs.find(player.tile.regionLevel, "golrie"), "Talk-to")
        tick(2)
        finishDialogue(player)
        player.dialogueOption(1)
        finishDialogue(player)
        assertTrue(player.inventory.contains("cadarn_lineage"))
        player.dialogueOption(3)
        finishDialogue(player)
        assertTrue(player.inventory.contains("a_key"))
        player.dialogueOption(2)
        finishDialogue(player)
        assertTrue(player.inventory.contains("glarials_pebble"))
        player.dialogueOption(1)
        finishDialogue(player)
        assertTrue(player["golrie_device_explained", false])
        player.dialogueOption(2) // Crystal bowl
        finishDialogue(player)
        player.dialogueOption(2) // I'd better get going
        finishDialogue(player)
        assertEquals(null, player.dialogue)
    }

    @Test
    fun `Golrie gate visibly opens closes and requires key to enter`() {
        val player = createPlayer(Tile(2515, 9574))
        player["waterfall_quest"] = "started"
        val gate = GameObjects.find(Tile(2515, 9575), "golrie_gate_waterfall_quest_closed")
        player.objectOption(gate, "Open")
        finishDialogue(player)
        assertTrue(player.tile.y <= 9575)
        assertFalse(player["waterfall_golrie_freed", false])
        assertEquals(gate, GameObjects.find(gate.tile, "golrie_gate_waterfall_quest_closed"))
        player.inventory.add("a_key")
        player.tele(2515, 9574)
        player.objectOption(gate, "Open")
        tickIf(10) { player.dialogue == null }
        player.skipDialogues()
        assertTrue(player.tile.y <= 9575)
        assertEquals(null, GameObjects.findOrNull(gate.tile, "golrie_gate_waterfall_quest_closed"))
        tickIf(20) { player.tile != Tile(2515, 9576) }
        assertEquals(Tile(2515, 9576), player.tile)
        assertTrue(player["waterfall_golrie_freed", false])
        tickIf(10) { GameObjects.findOrNull(gate.tile, "golrie_gate_waterfall_quest_closed") == null }
        assertEquals(gate, GameObjects.find(gate.tile, "golrie_gate_waterfall_quest_closed"))
        player.inventory.remove("a_key")
        player.objectOption(gate, "Open")
        tickIf(20) { player.tile != Tile(2515, 9575) }
        assertEquals(null, player.dialogue)
        tickIf(10) { GameObjects.findOrNull(gate.tile, "golrie_gate_waterfall_quest_closed") == null }
        assertEquals(gate, GameObjects.find(gate.tile, "golrie_gate_waterfall_quest_closed"))
    }

    @Test
    fun `Golrie takes the key you found when you talk to him`() {
        val player = createPlayer(Tile(2515, 9576))
        player["waterfall_quest"] = "started"
        player.inventory.add("a_key")
        val interfaces = spyk(player.interfaces)
        player.interfaces = interfaces
        val lines = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(lines)) } answers { callOriginal() }
        player.npcOption(NPCs.find(player.tile.regionLevel, "golrie"), "Talk-to")
        finishDialogue(player)
        assertTrue(player.inventory.contains("glarials_pebble"))
        assertFalse(lines.any { it.contains("look for a key") })
        assertFalse(player.inventory.contains("a_key"))
        assertTrue(player["waterfall_golrie_key_given", false])
    }

    @Test
    fun `Golrie warns before quest and locks himself in after completion`() {
        val player = createPlayer(Tile(2515, 9575))
        val gate = GameObjects.find(Tile(2515, 9575), "golrie_gate_waterfall_quest_closed")
        player.inventory.add("a_key")
        player.objectOption(gate, "Open")
        tick(2)
        finishDialogue(player)
        assertFalse(player["waterfall_golrie_freed", false])
        assertTrue(player.inventory.contains("a_key"))
        player.inventory.remove("a_key")
        player["waterfall_quest"] = "completed"
        player["waterfall_golrie_key_given"] = true
        player.objectOption(gate, "Open")
        tick(2)
        assertTrue(player.messages.contains("Golrie has locked himself in."))
        assertEquals(gate, GameObjects.find(gate.tile, "golrie_gate_waterfall_quest_closed"))
    }

    @Test
    fun `Golrie gives pebble before book reading without skipping book progress`() {
        val player = createPlayer(Tile(2515, 9576))
        player["waterfall_quest"] = "found_hudon"
        player["waterfall_golrie_freed"] = true
        player.inventory.add("a_key")
        val golrie = NPCs.find(player.tile.regionLevel, "golrie")
        player.npcOption(golrie, "Talk-to")
        tick(2)
        finishDialogue(player)
        assertTrue(player.inventory.contains("glarials_pebble"))
        assertEquals("found_hudon", player["waterfall_quest", "unstarted"])
        player.npcOption(golrie, "Talk-to")
        tick(2)
        finishDialogue(player)
        assertEquals(1, player.inventory.count("glarials_pebble"))
        player.inventory.add("book_on_baxtorian")
        player.itemOption("Read", "book_on_baxtorian")
        tick(2)
        assertEquals("read_book", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Rope route enters waterfall and exit returns to ledge`() {
        val player = createPlayer(Tile(2510, 3493))
        player["waterfall_quest"] = "entered_tomb"
        player.inventory.add("rope")
        player.equipment.add("glarials_amulet")
        player.inventory.add("glarials_urn")
        player.objectOption(GameObjects.find(Tile(2509, 3493), "waterfall_raft"), "Board")
        tick(8)
        assertEquals(Tile(2512, 3481), player.tile)
        player.itemOnObject(GameObjects.find(Tile(2512, 3468), "waterfall_rock"), player.inventory.indexOf("rope"))
        val animations = mutableSetOf<Int>()
        val visited = mutableSetOf<Tile>()
        val visibleRopeTiles = mutableSetOf<Int>()
        var ropeVisible = false
        mockkObject(ZoneBatchUpdates)
        try {
            repeat(40) {
                tick()
                animations.add(player.visuals.animation.force)
                visited.add(player.tile)
                if (GameObjects.findOrNull(Tile(2512, 3468), "waterfall_rock_rope") != null) {
                    ropeVisible = true
                    for (y in 3469..3475) {
                        if (GameObjects.findOrNull(Tile(2512, y), "waterfall_crossing_rope") != null) {
                            visibleRopeTiles.add(y)
                        }
                    }
                }
            }

            val updates = mutableListOf<ZoneUpdate>()
            verify { ZoneBatchUpdates.add(any<Zone>(), capture(updates)) }
            val graphics = updates.filterIsInstance<GraphicAddition>()
            assertTrue(graphics.contains(GraphicAddition(Tile(2512, 3472).id, 67, 0, 0, Direction.SOUTH_EAST.ordinal)), "Missing rope throw effect: $graphics")
        } finally {
            unmockkObject(ZoneBatchUpdates)
        }
        assertTrue(ropeVisible)
        assertEquals((3469..3475).toSet(), visibleRopeTiles)
        assertTrue(9886 in animations)
        assertTrue(11946 in animations)
        for (y in 3469..3475) {
            assertTrue(visited.contains(Tile(2512, y)), "Missing rope path tile $y: $visited")
        }
        assertTrue(GameObjects.findOrNull(Tile(2512, 3468), "waterfall_rock") != null)
        for (y in 3469..3475) {
            assertTrue(GameObjects.findOrNull(Tile(2512, y), "waterfall_crossing_rope") == null)
        }
        assertEquals(Tile(2513, 3468), player.tile)
        assertTrue(player.inventory.contains("rope"))
        player.itemOnObject(GameObjects.find(Tile(2512, 3465), "dead_tree_13"), player.inventory.indexOf("rope"))
        tick(6)
        assertEquals(Tile(2511, 3463), player.tile)
        player.objectOption(GameObjects.find(Tile(2511, 3464), "waterfall_entrance"), "Enter")
        tick(6)
        assertEquals(Tile(2575, 9861), player.tile)
        player.objectOption(GameObjects.find(Tile(2574, 9860), "waterfall_exit"), "Open")
        tick(3)
        assertEquals(Tile(2511, 3463), player.tile)
    }

    @Test
    fun `All eighteen rune placements persist and duplicates cost nothing`() {
        val player = createPlayer(Tile(2565, 9910))
        player["waterfall_quest"] = "inner_door"
        runes.forEach { player.inventory.add(it, 6) }
        for (pillar in pillars) {
            player.tele(pillar.x, pillar.y - 1)
            val obj = GameObjects.find(pillar) { it.id.startsWith("pillar") }
            for (rune in runes) {
                player.itemOnObject(obj, player.inventory.indexOf(rune))
                tick(4)
                player.itemOnObject(obj, player.inventory.indexOf(rune))
                tick(2)
            }
        }
        assertEquals(allRunes, player["waterfall_pillars", 0])
        runes.forEach { assertEquals(0, player.inventory.count(it)) }
        assertTrue(player.containsMessage("You have already placed this type of rune on this pillar."))
    }

    @Test
    fun `Inner door requires key on object for entry but not exit`() {
        val player = createPlayer(Tile(2566, 9900))
        player["waterfall_quest"] = "entered_dungeon"
        player.inventory.add("a_key_waterfall_dungeon")
        val door = GameObjects.find(Tile(2566, 9901), "door_29_closed")
        player.objectOption(door, "Open")
        tick(3)
        assertTrue(player.tile.y <= 9901)
        assertTrue(GameObjects.contains(door))
        assertEquals("inner_door", player["waterfall_quest", "unstarted"])
        player.itemOnObject(door, player.inventory.indexOf("a_key_waterfall_dungeon"))
        tick(3)
        assertEquals(Tile(2566, 9902), player.tile)
        player.objectOption(door, "Open")
        tick(3)
        assertEquals(Tile(2566, 9901), player.tile)
    }

    @Test
    fun `West path door opens walks through and closes in both directions`() {
        val player = createPlayer(Tile(2568, 9893))
        player.inventory.add("a_key_waterfall_dungeon")
        val door = GameObjects.find(Tile(2568, 9893), "door_29_closed")
        player.objectOption(door, "Open")
        tick(1)
        assertEquals(null, GameObjects.findOrNull(door.tile, "door_29_closed"))
        assertEquals(Tile(2568, 9893), player.tile)
        tick(5)
        assertEquals(Tile(2568, 9894), player.tile)
        assertEquals(door, GameObjects.find(door.tile, "door_29_closed"))
        player.itemOnObject(door, player.inventory.indexOf("a_key_waterfall_dungeon"))
        tick(6)
        assertEquals(Tile(2568, 9892), player.tile)
        assertEquals(door, GameObjects.find(door.tile, "door_29_closed"))
    }

    @Test
    fun `Tomb rejects weapons equipment and runes but permits food`() {
        val player = createPlayer(Tile(2558, 3443))
        player["waterfall_quest"] = "read_book"
        player.inventory.add("glarials_pebble")
        player.inventory.add("lobster")
        val tombstone = GameObjects.find(Tile(2558, 3444), "glarials_tombstone")
        val pebble = { player.inventory.indexOf("glarials_pebble") }
        for (banned in listOf("air_rune", "bronze_sword")) {
            player.inventory.add(banned)
            player.itemOnObject(tombstone, pebble())
            tick(3)
            assertTrue(player.tile.y < 4000, "$banned should not open the tomb")
            player.inventory.remove(banned)
        }
        player.equipment.add("bronze_sword")
        player.itemOnObject(tombstone, pebble())
        tick(3)
        assertTrue(player.tile.y < 4000)
        assertTrue(player.containsMessage("nothing happens"))
        player.equipment.remove("bronze_sword")
        player.itemOnObject(tombstone, pebble())
        tick(10)
        assertEquals(Tile(2557, 9844), player.tile)
    }

    @Test
    fun `Enter tomb collect relics and leave by ladder`() {
        val player = createPlayer(Tile(2558, 3443))
        player["waterfall_quest"] = "read_book"
        player["god_mode"] = true
        player.inventory.add("glarials_pebble")
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "thick_skin")
        player.itemOnObject(GameObjects.find(Tile(2558, 3444), "glarials_tombstone"), player.inventory.indexOf("glarials_pebble"))
        tick(10)
        assertEquals(Tile(2557, 9844), player.tile)
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])
        assertFalse(player.praying("thick_skin"))
        player.open("prayer_list")
        player.interfaceOption("prayer_list", "regular_prayers", "Activate", slot = 0)
        assertFalse(player.praying("thick_skin"))
        player.tele(2529, 9844)
        player.objectOption(GameObjects.find(Tile(2530, 9844), "glarials_chest_closed"), "Open")
        tick(8)
        player.objectOption(GameObjects.find(Tile(2530, 9844), "glarials_chest_opened"), "Search")
        tick(8)
        assertTrue(player.inventory.contains("glarials_amulet"), "${player.tile}: ${player.messages}")
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])
        player.tele(2542, 9812)
        player.objectOption(GameObjects.find(Tile(2542, 9811), "glarials_tomb"), "Search")
        tick(8)
        assertTrue(player.inventory.contains("glarials_urn"))
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])
        player.tele(2555, 9844)
        player.objectOption(GameObjects.find(Tile(2556, 9844)) { it.intId == 1757 }, "Climb-up")
        tick(12)
        assertEquals(Tile(2557, 3444), player.tile)
    }

    @Test
    fun `Statue transports to raised chamber and urn awards treasure once`() {
        val player = createPlayer(Tile(2565, 9915))
        player["waterfall_quest"] = "inner_door"
        player["waterfall_pillars"] = allRunes
        player.inventory.add("glarials_amulet")
        player.inventory.add("glarials_urn")
        val statue = GameObjects.find(Tile(2565, 9916), "waterfall_glarial_statue")
        player.itemOnObject(statue, player.inventory.indexOf("glarials_amulet"))
        tick(8)
        assertEquals("restored_amulet", player["waterfall_quest", "unstarted"])
        assertEquals(Tile(2603, 9914), player.tile)
        assertEquals(null, GameObjects.findOrNull(player.tile, "waterfall_glarial_statue"))
        val chalice = GameObjects.find(Tile(2603, 9910), "waterfall_chalice")
        player.itemOnObject(chalice, player.inventory.indexOf("glarials_urn"))
        tick(12)
        assertEquals("completed", player["waterfall_quest", "unstarted"])
        assertEquals(1, player["quest_points", 0])
        assertEquals(2, player.inventory.count("gold_bar"))
        assertEquals(2, player.inventory.count("diamond"))
        assertEquals(2, player.inventory.items.count { it.id == "gold_bar" && it.amount == 1 })
        assertEquals(2, player.inventory.items.count { it.id == "diamond" && it.amount == 1 })
        assertEquals(40, player.inventory.count("mithril_seeds"))
        assertTrue(player.inventory.contains("glarials_urn_empty"))
        assertEquals(13750.0, player.experience.get(Skill.Attack))
        assertEquals(13750.0, player.experience.get(Skill.Strength))
        player.itemOnObject(chalice, player.inventory.indexOf("glarials_urn_empty"))
        tick(12)
        assertEquals(1, player["quest_points", 0])
        assertEquals(2, player.inventory.count("gold_bar"))
    }

    @Test
    fun `Full inventory preserves urn and rewards for retry`() {
        val player = createPlayer(Tile(2603, 9915))
        player["waterfall_quest"] = "restored_amulet"
        player.inventory.add("glarials_urn")
        player.inventory.add("lobster", 27)
        val chalice = GameObjects.find(Tile(2603, 9910), "waterfall_chalice")
        player.itemOnObject(chalice, player.inventory.indexOf("glarials_urn"))
        tick(4)
        assertEquals("restored_amulet", player["waterfall_quest", "unstarted"])
        assertTrue(player.inventory.contains("glarials_urn"))
        assertTrue(player.containsMessage("5 free slots"))
        player.inventory.remove("lobster", 6)
        player.itemOnObject(chalice, player.inventory.indexOf("glarials_urn"))
        tick(12)
        assertEquals("completed", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Book on Baxtorian matches the captured spreads`() {
        val pages = get<Books>().get("book_on_baxtorian")
        assertEquals(5, pages.size)
        assertTrue(pages.all { it.size == 30 })
        assertEquals("<col=7f0000>The missing relics</col>", pages[0][0])
        assertEquals("Village.", pages[0][29])
        assertEquals("<col=7f0000>The fall of Baxtorian</col>", pages[1][15])
        assertEquals("still work to protect his peace.", pages[2][17])
        assertEquals("rust.", pages[4][4])
        assertTrue(pages[4].drop(5).all { it.isEmpty() })
    }

    @Test
    fun `Hadley menus change from nature to treasure at stage two`() {
        val early = createPlayer(Tile(2520, 3427))
        early["waterfall_quest"] = "started"
        val earlyText = hadleyText(early)
        assertTrue(earlyText.contains("What happened to the elf king?"))
        assertTrue(earlyText.contains("I don't like nature, it gives me a rash!"))
        assertFalse(earlyText.contains("Is there treasure under the waterfall?"))

        val later = createPlayer(Tile(2520, 3427))
        later["waterfall_quest"] = "found_hudon"
        val laterText = hadleyText(later)
        assertTrue(laterText.contains("Can you tell me what happened to the elf king?"))
        assertTrue(laterText.contains("Is there treasure under the waterfall?"))
        assertFalse(laterText.contains("I don't like nature, it gives me a rash!"))
    }

    @Test
    fun `Journal follows quest stage and carried relics`() {
        val player = createPlayer(Tile(2522, 3497))
        player["waterfall_quest"] = "read_book"
        var lines = journalLines(player)
        assertTrue(lines.any { it.startsWith("<navy>From what I understand") })

        player.inventory.add("glarials_pebble")
        lines = journalLines(player)
        assertTrue(lines.any { it.startsWith("<str>From what I understand") })
        assertEquals("read_book", player["waterfall_quest", "unstarted"])

        player["waterfall_quest"] = "entered_tomb"
        lines = journalLines(player)
        assertTrue(lines.any { it.startsWith("<navy>I have managed to enter the tomb") })
        assertFalse(lines.any { it.contains("Inside the tomb") })

        player.inventory.add("glarials_urn")
        lines = journalLines(player)
        assertFalse(lines.any { it.contains("Inside the tomb") })

        player.inventory.add("glarials_amulet")
        lines = journalLines(player)
        assertTrue(lines.any { it.contains("Inside the tomb I found Glarial's amulet and ashes. I wonder if I") })

        player["waterfall_quest"] = "entered_dungeon"
        lines = journalLines(player)
        assertTrue(lines.any { it.startsWith("<navy>I finally got access") })
        assertFalse(lines.any { it.contains("Chalice of Eternity") })

        player["waterfall_quest"] = "inner_door"
        player["waterfall_pillars"] = allRunes
        lines = journalLines(player)
        assertTrue(lines.any { it.contains("<navy>I have found a room containing the <maroon>Chalice of Eternity") })
        assertTrue(lines.any { it.startsWith("<navy>Putting runes on the pillars") })

        player["waterfall_quest"] = "restored_amulet"
        lines = journalLines(player)
        assertTrue(lines.any { it.startsWith("<navy>By putting Glarial's amulet on her statue") })
        assertTrue(lines.any { it.startsWith("<str>Putting runes on the pillars") })

        player["waterfall_quest"] = "completed"
        lines = journalLines(player)
        assertTrue(lines.contains("<white>QUEST COMPLETE!"))
    }

    @Test
    fun `Urn first relic order preserves progression`() {
        val player = createPlayer(Tile(2558, 3443))
        player["waterfall_quest"] = "read_book"
        player["god_mode"] = true
        player.inventory.add("glarials_pebble")
        player.itemOnObject(GameObjects.find(Tile(2558, 3444), "glarials_tombstone"), player.inventory.indexOf("glarials_pebble"))
        tick(10)
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])

        player.tele(2542, 9812)
        player.objectOption(GameObjects.find(Tile(2542, 9811), "glarials_tomb"), "Search")
        tick(8)
        assertTrue(player.inventory.contains("glarials_urn"))
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])

        player.tele(2529, 9844)
        player.objectOption(GameObjects.find(Tile(2530, 9844), "glarials_chest_closed"), "Open")
        tick(8)
        player.objectOption(GameObjects.find(Tile(2530, 9844), "glarials_chest_opened"), "Search")
        tick(8)
        assertTrue(player.inventory.contains("glarials_amulet"))
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])

        player.tele(2511, 3463)
        player.objectOption(GameObjects.find(Tile(2511, 3464), "waterfall_entrance"), "Enter")
        tick(8)
        assertEquals(Tile(2575, 9861), player.tile)
        assertEquals("entered_dungeon", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Initial waterfall entry requires the urn`() {
        val player = createPlayer(Tile(2511, 3463))
        player["waterfall_quest"] = "entered_tomb"
        player["god_mode"] = true
        player.inventory.add("glarials_amulet")
        player.objectOption(GameObjects.find(Tile(2511, 3464), "waterfall_entrance"), "Enter")
        tick(12)
        assertEquals(Tile(2527, 3413), player.tile)
        assertEquals("entered_tomb", player["waterfall_quest", "unstarted"])
    }

    @Test
    fun `Chalice flood uses the intermediate route without damage`() {
        val player = createPlayer(Tile(2603, 9912))
        player["waterfall_quest"] = "restored_amulet"
        val hitpoints = player.levels.get(Skill.Constitution)
        val visited = mutableSetOf<Tile>()
        val standing = player.appearance.emote
        var floating = standing
        player.objectOption(GameObjects.find(Tile(2603, 9910), "waterfall_chalice"), "Take treasure")
        tickIf(40) {
            visited.add(player.tile)
            if (player.tile.level == 2) {
                floating = player.appearance.emote
            }
            player.tile != Tile(2527, 3413)
        }
        assertEquals(Tile(2527, 3413), player.tile)
        assertTrue(visited.contains(Tile(2540, 9912, 2)), "Missing intermediate flood route: $visited")
        assertEquals(hitpoints, player.levels.get(Skill.Constitution))
        assertNotEquals(standing, floating)
        assertEquals(standing, player.appearance.emote)
    }
}
