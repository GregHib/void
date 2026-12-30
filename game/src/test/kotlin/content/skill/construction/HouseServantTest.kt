package content.skill.construction

import WorldTest
import containsMessage
import content.entity.player.bank.bank
import content.quest.instance
import content.quest.joinInstance
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.GROUND_LEVEL
import content.skill.construction.HouseGrid.START_ROOM
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.addHouseFurniture
import content.skill.construction.HouseRooms.addHouseRoom
import dialogueContinue
import dialogueOption
import intEntry
import interfaceOption
import itemOnNpc
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseServantTest : WorldTest() {

    private val portal = Tile(2951, 3222)
    private val exit = Tile(2953, 3224)
    private val dining = roomPosition(3, 4, GROUND_LEVEL)

    private fun createOwner(servant: String = "none", beds: Int = 2): Player {
        val player = createPlayer(exit, "owner")
        player["house_location"] = "rimmington"
        player.levels.set(Skill.Construction, 99)
        player.addHouseRoom("garden", START_ROOM)
        player.addHouseFurniture(START_ROOM, "garden_centrepiece_space", "exit_portal")
        for (i in 0 until beds) {
            val position = roomPosition(4 + i, 3, GROUND_LEVEL)
            player.addHouseRoom("bedroom", position)
            player.addHouseFurniture(position, "bedroom_bed_space", "wooden_bed")
        }
        player["house_servant"] = servant
        return player
    }

    private fun Player.enterPortal() {
        objectOption(GameObjects.find(portal, "house_portal_rimmington"), "Enter")
        tickIf { dialogue == null }
        dialogueOption("line1")
        tickIf { hasOpen("house_loading") }
    }

    private val Player.servant: NPC?
        get() = get("house_servant_npc")

    private fun Player.addKitchen(vararg furniture: Pair<String, String>) {
        val kitchen = roomPosition(2, 3, GROUND_LEVEL)
        addHouseRoom("kitchen", kitchen)
        for ((hotspot, id) in furniture) {
            addHouseFurniture(kitchen, hotspot, id)
        }
    }

    private fun Player.use(item: String) {
        itemOnNpc(servant!!, inventory.indexOf(item))
        tickIf { dialogue == null }
    }

    @Test
    fun `Hire a servant`() {
        val player = createOwner()
        player.inventory.add("coins", 5000)
        val butler = createNPC("butler_ardougne", exit.addY(1))

        player.npcOption(butler, "Talk-to")
        tick()
        player.dialogueContinue()
        player.dialogueOption("line3")
        player.dialogueContinue(2)

        assertEquals("butler", player["house_servant", "none"])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't hire a servant without a second bed`() {
        val player = createOwner(beds = 1)
        player.inventory.add("coins", 5000)
        val butler = createNPC("butler_ardougne", exit.addY(1))

        player.npcOption(butler, "Talk-to")
        tick()
        player.dialogueContinue()
        player.dialogueOption("line3")
        player.dialogueContinue()

        assertEquals("none", player["house_servant", "none"])
        assertEquals(5000, player.inventory.count("coins"))
    }

    @Test
    fun `Servant lives in the house while there are two beds`() {
        val player = createOwner("rick")
        player.enterPortal()
        assertNotNull(player.servant)
        player.leaveHouse()
        assertNull(player.servant)

        player["house_servant"] = "none"
        player.enterPortal()
        assertNull(player.servant)
    }

    @Test
    fun `Servant doesn't stay without a bed of their own`() {
        val player = createOwner("rick", beds = 1)
        player.enterPortal()
        assertNull(player.servant)
    }

    @Test
    fun `Fetch planks from the bank`() {
        val player = createOwner("demon_butler")
        player.bank.add("oak_plank", 100)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(50)
        tick()
        assertTrue(player.servant!!.hide)
        assertEquals(0, player.inventory.count("oak_plank"))
        tick(14)

        assertEquals(26, player.inventory.count("oak_plank"))
        assertEquals(74, player.bank.count("oak_plank"))
        assertFalse(player.servant!!.hide)
        assertEquals(1, player["house_servant_jobs", 0])
    }

    @Test
    fun `Servants ask for the bank pin before fetching`() {
        val player = createOwner("demon_butler")
        player["bank_pin"] = "1739"
        player.bank.add("oak_plank", 100)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { !player.hasOpen("bank_pin") }
        player.closeMenu()
        tick(2)
        assertNull(player.dialogue)
        assertFalse(player.servant!!.hide)

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { !player.hasOpen("bank_pin") }
        for (digit in "1739") {
            val layout: List<Int> = player["bank_pin_layout"]!!
            player.interfaceOption("bank_pin", "digit_${layout.indexOf(digit.digitToInt()) + 1}", "Enter digit")
        }
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(10)
        tick()
        assertTrue(player.servant!!.hide)
        tick(14)

        assertEquals(10, player.inventory.count("oak_plank"))
    }

    @Test
    fun `Servants can't fetch what isn't in the bank`() {
        val player = createOwner("demon_butler")
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(5)
        tick()

        assertFalse(player.servant!!.hide)
        assertEquals(0, player["house_servant_jobs", 0])
    }

    @Test
    fun `Take logs to the sawmill`() {
        val player = createOwner("cook")
        player.inventory.add("teak_logs", 10)
        player.inventory.add("coins", 5000)
        player.enterPortal()

        player.use("teak_logs")
        player.dialogueOption("line1")
        player.intEntry(10)
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue()
        tick(30)

        assertEquals(10, player.inventory.count("teak_plank"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Leaving during an errand banks what the servant was carrying`() {
        val player = createOwner("maid")
        player.inventory.add("oak_plank_noted", 20)
        player.enterPortal()

        player.use("oak_plank_noted")
        player.dialogueOption("line1")
        player.intEntry(20)
        tick(2)
        assertEquals(10, player.inventory.count("oak_plank_noted"))
        player.leaveHouse()

        assertEquals(10, player.bank.count("oak_plank"))
        assertEquals(0, player.inventory.count("oak_plank"))
    }

    @Test
    fun `Servants won't carry bones`() {
        val player = createOwner("butler")
        player.inventory.add("bones_noted", 5)
        player.enterPortal()

        player.use("bones_noted")
        player.dialogueContinue()

        assertEquals(5, player.inventory.count("bones_noted"))
        assertFalse(player.servant!!.hide)
    }

    @Test
    fun `Servant leaves when they haven't been paid by their eighth job`() {
        val player = createOwner("butler")
        player["house_servant_jobs"] = 7
        player.bank.add("plank", 10)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        player.intEntry(5)
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue(2)

        assertEquals("none", player["house_servant", "none"])
        assertNull(player.servant)
        assertEquals(10, player.bank.count("plank"))
    }

    @Test
    fun `Pay a servant to keep them working`() {
        val player = createOwner("butler")
        player["house_servant_jobs"] = 7
        player.bank.add("plank", 10)
        player.inventory.add("coins", 5000)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        player.intEntry(5)
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue(2)
        tick(22)

        assertEquals("butler", player["house_servant", "none"])
        assertEquals(0, player["house_servant_jobs", 0])
        assertEquals(0, player.inventory.count("coins"))
        assertEquals(5, player.inventory.count("plank"))
    }

    @Test
    fun `Serve tea in the best cup on the shelves`() {
        val player = createOwner("butler")
        player.addKitchen("kitchen_larder_space" to "wooden_larder", "kitchen_sink_space" to "sink", "kitchen_stove_space" to "small_oven", "kitchen_shelf_space" to "teak_shelves_2")
        player.enterPortal()

        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueOption("line1")
        player.dialogueContinue()
        tick(43)
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueContinue()

        assertEquals(1, player.inventory.count("cup_of_tea_gold"))
    }

    @Test
    fun `Serve a plate of dinner for each player in the house`() {
        val player = createOwner("butler")
        player.addKitchen("kitchen_larder_space" to "wooden_larder", "kitchen_sink_space" to "sink", "kitchen_stove_space" to "small_oven", "kitchen_shelf_space" to "wooden_shelves_1")
        player.addHouseRoom("dining_room", dining)
        player.addHouseFurniture(dining, "dining_room_table_space", "oak_dining_table")
        player.enterPortal()
        val guest = createPlayer(exit, "guest")
        guest.joinInstance(player.instance()!!)
        guest["house_owner"] = player.accountName

        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueOption("line2")
        player.dialogueContinue()
        tick(43)

        val zone = roomZone(player.instance()!!.tile.zone, dining)
        assertEquals(2, zone.toCuboid().sumOf { tile -> FloorItems.at(tile).count { it.id == "chocolate_cake" } })
    }

    @Test
    fun `Servants agree to make dinner before noticing there's no dining table`() {
        val player = createOwner("butler")
        player.enterPortal()

        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueOption("line2")
        player.dialogueContinue()

        assertNotNull(player.dialogue)
        assertFalse(player.servant!!.hide)
        assertEquals(0, player["house_servant_jobs", 0])
    }

    @Test
    fun `Dinner is still served after closing a menu`() {
        val player = createOwner("butler")
        player.addKitchen("kitchen_larder_space" to "wooden_larder", "kitchen_sink_space" to "sink", "kitchen_stove_space" to "small_oven", "kitchen_shelf_space" to "wooden_shelves_1")
        player.addHouseRoom("dining_room", dining)
        player.addHouseFurniture(dining, "dining_room_table_space", "oak_dining_table")
        player.enterPortal()
        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueOption("line2")
        player.dialogueContinue()
        player.open("pet_house")
        tick(43)
        val zone = roomZone(player.instance()!!.tile.zone, dining)
        val served = { zone.toCuboid().sumOf { tile -> FloorItems.at(tile).count { it.id == "chocolate_cake" } } }
        assertEquals(0, served())

        player.closeMenu()
        tick(2)

        assertEquals(1, served())
    }

    @Test
    fun `Tea isn't served after leaving the house`() {
        val player = createOwner("butler")
        player.addKitchen("kitchen_larder_space" to "wooden_larder", "kitchen_sink_space" to "sink", "kitchen_stove_space" to "small_oven", "kitchen_shelf_space" to "teak_shelves_2")
        player.enterPortal()
        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueOption("line1")
        player.dialogueContinue()
        player.open("pet_house")
        tick(43)

        player.leaveHouse()
        player.closeMenu()
        tick(3)

        assertNull(player.dialogue)
    }

    @Test
    fun `Ring for the servant`() {
        val player = createOwner("rick")
        player.addHouseRoom("dining_room", dining)
        player.addHouseFurniture(dining, "dining_room_bell_pull_space", "rope_bell_pull")
        player.enterPortal()
        val zone = roomZone(player.instance()!!.tile.zone, dining)
        val bell = zone.toCuboid().firstNotNullOf { GameObjects.findOrNull(it, "rope_bell_pull") }
        player.tele(bell.tile)

        player.objectOption(bell, "Ring")
        tickIf { player.dialogue == null }

        assertTrue(player.servant!!.tile.distanceTo(player.tile) <= 2)
        assertFalse(player.containsMessage("no servant"))
    }

    @Test
    fun `Servants show guests to the owner`() {
        val owner = createOwner("butler")
        owner.enterPortal()
        val guest = createPlayer(exit, "guest")
        guest.joinInstance(owner.instance()!!)
        guest["house_owner"] = owner.accountName
        guest.tele(owner.servant!!.tile.addX(1))
        val bedroom = roomZone(owner.instance()!!.tile.zone, roomPosition(4, 3, GROUND_LEVEL))
        owner.tele(bedroom.tile.add(4, 4))
        tick()

        guest.npcOption(owner.servant!!, "Talk-to")
        tickIf { guest.dialogue == null }
        guest.dialogueContinue()
        guest.dialogueOption("line1")
        guest.dialogueContinue()
        tick(2)

        assertEquals(bedroom, guest.tile.zone)
    }

    @Test
    fun `Walking away while hiring keeps the servant`() {
        val player = createOwner()
        player.inventory.add("coins", 5000)
        val butler = createNPC("butler_ardougne", exit.addY(1))
        player.npcOption(butler, "Talk-to")
        tick()
        player.dialogueContinue()
        player.dialogueOption("line3")

        player.tele(exit.addX(3))
        tick(3)

        assertNull(player.dialogue)
        assertEquals("butler", player["house_servant", "none"])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Fired servant is gone before saying goodbye`() {
        val player = createOwner("butler")
        player.enterPortal()

        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line4")
        player.dialogueOption("line1")
        player.dialogueContinue()

        assertNull(player.servant)
        assertNotNull(player.dialogue)
        assertEquals("none", player["house_servant", "none"])
    }

    @Test
    fun `Paying early doesn't bring the next wage forward`() {
        val player = createOwner("butler")
        player["house_servant_jobs"] = 6
        player.bank.add("plank", 10)
        player.inventory.add("coins", 5000)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        player.intEntry(5)
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue(2)

        // Asked again before the seventh job of the next eight
        assertEquals(-1, player["house_servant_jobs", 0])
    }

    @Test
    fun `Servants don't bank items which can't leave the house`() {
        val player = createOwner("butler")
        player.enterPortal()
        player.inventory.add("cup_of_tea_gold")

        player.itemOnNpc(player.servant!!, 0)
        tickIf { !player.containsMessage("cannot be banked") }

        assertNull(player.dialogue)
        assertEquals(1, player.inventory.count("cup_of_tea_gold"))
    }

    @Test
    fun `Fetching the last of an item closes the gap in the bank`() {
        val player = createOwner("demon_butler")
        player.bank.add("oak_plank", 5)
        player.bank.add("plank", 5)
        player.bank.add("coins", 5)
        player["bank_tab_1"] = 2
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(5)
        tick(15)

        assertEquals(5, player.inventory.count("oak_plank"))
        assertEquals("plank", player.bank[0].id)
        assertEquals("coins", player.bank[1].id)
        assertEquals(1, player["bank_tab_1", 0])
    }

    @Test
    fun `Servant holds on to items there's no space for`() {
        val player = createOwner("maid")
        player.inventory.add("oak_plank_noted", 10)
        player.enterPortal()
        player.use("oak_plank_noted")
        player.dialogueOption("line1")
        player.intEntry(10)
        tick(2)
        player.inventory.add("shark", 28)
        val fillers = ItemDefinitions.definitions.asSequence().filter { it.stringId.isNotBlank() && it.notedTemplateId == -1 && it.stringId != "oak_plank" }
        for (filler in fillers.take(player.bank.size)) {
            player.bank.add(filler.stringId)
        }
        assertTrue(player.bank.isFull())

        player.leaveHouse()

        assertEquals("oak_plank", player["house_servant_item"])
        assertEquals(10, player["house_servant_amount", 0])
        player.inventory.remove("shark", 28)
        Spawn.player(player)
        assertEquals(10, player.inventory.count("oak_plank"))
        assertNull(player["house_servant_item"])
    }

    @Test
    fun `Servant waits with what doesn't fit in the inventory`() {
        val player = createOwner("demon_butler")
        player.bank.add("oak_plank", 26)
        player.inventory.add("shark", 20)
        player.enterPortal()
        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(26)
        tick(15)

        assertEquals(8, player.inventory.count("oak_plank"))
        assertEquals(18, player["house_servant_amount", 0])
        assertEquals(0, player.bank.count("oak_plank"))

        player.dialogueContinue()
        player.inventory.remove("shark", 20)
        player.npcOption(player.servant!!, "Talk-to")
        tickIf { player.dialogue == null }

        assertEquals(26, player.inventory.count("oak_plank"))
        assertNull(player["house_servant_item"])
    }

    @Test
    fun `Leaving the house banks what a servant is waiting with`() {
        val player = createOwner("demon_butler")
        player.bank.add("oak_plank", 26)
        player.inventory.add("shark", 28)
        player.enterPortal()
        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        player.intEntry(26)
        tick(15)

        player.leaveHouse()

        assertEquals(26, player.bank.count("oak_plank"))
        assertNull(player["house_servant_item"])
    }

    @ParameterizedTest
    @ValueSource(strings = ["rick", "maid", "cook", "butler", "demon_butler"])
    fun `Every servant has something to say for everything`(id: String) {
        val row = Rows.get("house_servants.$id")
        val lines = listOf(
            "offer", "skills", "hired", "low_level", "unpaid", "greeting", "rang", "bank", "missing", "returned", "returned_full", "bones", "tea", "milk", "dinner",
            "drinks", "drink", "greet", "wage_due", "paid", "fired", "no_kitchen", "no_table", "no_ale", "banking", "bank_full",
        )
        for (line in if (row.bool("sawmill")) lines + listOf("logs", "cost", "sawing") else lines) {
            assertTrue(row.string(line).isNotBlank(), line)
        }
    }

    @Test
    fun `What a servant is given is saved but not what they're fetching`() {
        val player = createOwner("maid")
        player.bank.add("plank", 5)
        player.enterPortal()

        player.npcOption(player.servant!!, "Fetch-from-bank")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        player.intEntry(5)
        tick()

        assertNull(player["house_servant_item"])
        assertEquals(5, player.bank.count("plank"))
        assertTrue(VariableDefinitions.get("house_servant_item")!!.persistent)
        assertTrue(VariableDefinitions.get("house_servant_amount")!!.persistent)
    }

    @Test
    fun `Servants don't take guests into the dungeon or out of cages`() {
        val owner = createOwner("butler")
        owner.enterPortal()
        val guest = createPlayer(exit, "guest")
        guest.joinInstance(owner.instance()!!)
        guest["house_owner"] = owner.accountName
        guest.tele(owner.servant!!.tile.addX(1))
        tick()
        val tile = guest.tile

        guest["house_caged"] = 0
        guest.npcOption(owner.servant!!, "Talk-to")
        tickIf { guest.dialogue == null }
        guest.dialogueContinue()
        tick(2)
        assertNull(guest.dialogue)
        guest.clear("house_caged")

        // Owner goes underground after the guest has been asked
        guest.npcOption(owner.servant!!, "Talk-to")
        tickIf { guest.dialogue == null }
        guest.dialogueContinue()
        owner.tele(roomZone(owner.instance()!!.tile.zone, roomPosition(4, 3, DUNGEON_LEVEL)).tile.add(3, 3))
        guest.dialogueOption("line1")
        guest.dialogueContinue()
        tick(2)
        assertEquals(tile, guest.tile)
    }
}
