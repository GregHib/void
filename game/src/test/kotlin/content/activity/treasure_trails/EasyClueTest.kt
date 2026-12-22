package content.activity.treasure_trails

import WorldTest
import dialogueContinue
import interfaceOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.instruction.handle.interactFloorItem
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class EasyClueTest : WorldTest() {

    private fun Player.start(clue: String, left: Int = 2) {
        inventory.add(clue)
        set("${Tables.string("clue_steps.$clue.tier")}_clue_steps_left", left)
        set("clue_trail_scroll", clue)
    }

    @Test
    fun `Searching gives a scroll box holding another clue`() {
        val player = createPlayer(Tile(3209, 3219, 1))
        player.start("clue_scroll_easy")
        val chest = GameObjects.at(Tile(3209, 3218, 1)).first { it.def.options?.any { option -> option == "Open" || option == "Search" } == true }
        player.objectOption(chest, chest.def.options!!.first { it != null }!!)
        tickIf(20) { player.inventory.contains("clue_scroll_easy") }
        assertTrue(player.inventory.contains("scroll_box_easy"))
        assertFalse(player.inventory.contains("clue_scroll_easy"))
        assertEquals(1, player["easy_clue_steps_left", 0])
        player.skipDialogues()

        player.itemOption("Open", "scroll_box_easy")
        tick()
        assertFalse(player.inventory.contains("scroll_box_easy"))
        assertTrue(player.inventory.items.any { it.id.startsWith("clue_scroll_easy") })
    }

    @Test
    fun `The last step gives a casket`() {
        val player = createPlayer(Tile(3209, 3219, 1))
        player.start("clue_scroll_easy", left = 1)
        val chest = GameObjects.at(Tile(3209, 3218, 1)).first { it.def.options?.any { option -> option == "Open" || option == "Search" } == true }
        player.objectOption(chest, chest.def.options!!.first { it != null }!!)
        tickIf(20) { player.inventory.contains("clue_scroll_easy") }
        assertTrue(player.inventory.contains("casket_easy"))
        assertFalse(player.contains("easy_clue_steps_left"))
    }

    @Test
    fun `Searching elsewhere doesn't solve a clue`() {
        val player = createPlayer(Tile(3228, 3213, 1))
        player.start("clue_scroll_easy")
        val crate = GameObjects.at(Tile(3228, 3212, 1)).first()
        player.objectOption(crate, "Search")
        tick(4)
        assertTrue(player.inventory.contains("clue_scroll_easy"))
    }

    @Test
    fun `Talking to the right person gives the next clue`() {
        val player = createPlayer(Tile(3221, 3218))
        player.start("clue_scroll_easy_5")
        val hans = createNPC("hans", Tile(3222, 3218))
        player.npcOption(hans, "Talk-to")
        tick(2)
        assertFalse(player.inventory.contains("clue_scroll_easy_5"))
        assertTrue(player.inventory.items.any { it.id.startsWith("clue_scroll_easy") })
    }

    @Test
    fun `People behind a counter have to be walked up to`() {
        val player = createPlayer(Tile(3227, 3396))
        player.start("clue_scroll_easy_10")
        val bartender = createNPC("bartender_blue_moon_inn", Tile(3226, 3399))
        player.npcOption(bartender, "Talk-to")
        tick(2)
        assertTrue(player.inventory.contains("clue_scroll_easy_10"))
        tick(8)
        assertFalse(player.inventory.contains("clue_scroll_easy_10"))
        assertEquals(2, player.tile.distanceTo(bartender.tile))
    }

    @Test
    fun `Talking without the clue is unaffected`() {
        val player = createPlayer(Tile(3221, 3218))
        player.start("clue_scroll_easy")
        val hans = createNPC("hans", Tile(3222, 3218))
        player.npcOption(hans, "Talk-to")
        tick(2)
        assertTrue(player.inventory.contains("clue_scroll_easy"))
        assertTrue(player.dialogue != null)
    }

    @Test
    fun `Digging has to be on the exact tile`() {
        val row = Tables.get("clue_steps").rows().first { it.string("tier") == "easy" && it.string("type") == "map" }
        val tile = row.tileList("tiles").first()
        val player = createPlayer(tile.add(1, 0))
        player.inventory.add("spade")
        player.start(row.rowId)
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains(row.rowId))
        val solver = createPlayer(tile)
        solver.inventory.add("spade")
        solver.start(row.rowId)
        solver.itemOption("Dig", "spade")
        tick(4)
        assertTrue(solver.inventory.contains("scroll_box_easy"))
    }

    @Test
    fun `Reading opens the map or text`() {
        val player = createPlayer()
        player.start("clue_scroll_easy")
        player.itemOption("Read", "clue_scroll_easy")
        tick()
        assertTrue(player.hasOpen("clue_scroll_text"))
        val map = Tables.get("clue_steps").rows().first { it.stringOrNull("interface") != null }
        player.inventory.clear()
        player.inventory.add(map.rowId)
        player.itemOption("Read", map.rowId)
        tick()
        assertTrue(player.hasOpen(map.string("interface")))
    }

    private fun Player.emote(name: String) {
        interfaceOption("emotes", name.lowercase(), name)
    }

    @Test
    fun `Uri never appears behind a fence`() {
        // Up against the south side of the monkey cage
        val player = createPlayer(Tile(2604, 3275))
        val trail = get<TreasureTrail>()
        repeat(30) {
            val uri = trail.spawn(player, "uri", ticks = 100)
            assertTrue(uri.tile.y <= 3275)
            assertNotEquals(player.tile, uri.tile)
            NPCs.remove(uri)
        }
    }

    @Test
    fun `Emotes bring out Uri only in the right outfit`() {
        val row = Tables.get("clue_steps").rows().first { it.stringOrNull("area") == "clue_draynor_crossroads" }
        val player = createPlayer(Tile(3109, 3294))
        player.start(row.rowId)
        player.emote("Dance")
        tick(2)
        assertNull(NPCs.firstOrNull { it.id == "uri" && it.owner == player })
        player.equipment.set(EquipSlot.Chest.index, "iron_chainbody")
        player.equipment.set(EquipSlot.Ring.index, "sapphire_ring")
        player.equipment.set(EquipSlot.Weapon.index, "longbow")
        tick(15)
        player.emote("Dance")
        tick(2)
        val uri = NPCs.first { it.id == "uri" && it.owner == player }
        tick(15)
        player.npcOption(uri, "Talk-to")
        tick(2)
        player.dialogueContinue()
        tick(2)
        assertTrue(player.inventory.contains("scroll_box_easy"))
        assertTrue(player.equipped(EquipSlot.Ring).id == "sapphire_ring")
    }

    @Test
    fun `Only one trail can be followed at a time`() {
        val player = createPlayer(Tile(3221, 3218))
        player.start("clue_scroll_easy")
        val item = FloorItems.add(Tile(3222, 3218), "clue_scroll_medium", owner = player)
        tick()
        player.interactFloorItem(item, "Take")
        tick(4)
        assertFalse(player.inventory.contains("clue_scroll_medium"))
        val table = get<DropTables>().getValue("medium_clue_scroll")
        assertTrue(table.roll(player = player).isEmpty())
        player.inventory.clear()
        assertEquals(1, table.roll(player = player).size)
    }
}
