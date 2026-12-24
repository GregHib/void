package content.skill.construction

import WorldTest
import containsMessage
import content.quest.instance
import content.quest.joinInstance
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.GROUND_LEVEL
import content.skill.construction.HouseGrid.START_ROOM
import content.skill.construction.HouseGrid.roomAbove
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomSide
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.addHouseFurniture
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseHotspots.houseFurnitureIds
import content.skill.construction.HouseHotspots.removeHouseFurniture
import content.skill.construction.HouseRooms.addHouseRoom
import content.skill.construction.HouseRooms.houseRoom
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.moveHouseRoom
import content.skill.construction.HouseRooms.removeHouseRoom
import dialogueContinue
import dialogueOption
import intEntry
import interfaceOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseRoomsTest : WorldTest() {

    private val portal = Tile(2951, 3222)
    private val exit = Tile(2953, 3224)
    private val room = roomPosition(4, 3, GROUND_LEVEL)
    private val dungeon = roomPosition(4, 3, DUNGEON_LEVEL)

    private fun createOwner(): Player {
        val player = createPlayer(exit, "owner")
        player["house_location"] = "rimmington"
        player.levels.set(Skill.Construction, 99)
        player.addHouseRoom("garden", START_ROOM)
        player.addHouseFurniture(START_ROOM, "garden_centrepiece_space", "exit_portal")
        return player
    }

    private fun Player.enterPortal(option: Int) {
        objectOption(GameObjects.find(portal, "house_portal_rimmington"), "Enter")
        tickIf { dialogue == null }
        dialogueOption("line$option")
        tickIf { hasOpen("house_loading") }
    }

    private fun Player.objects(position: Int, id: String): List<GameObject> {
        val zone = roomZone(instance()!!.tile.zone, position)
        return zone.toCuboid().mapNotNull { GameObjects.findOrNull(it, id) }
    }

    /**
     * A guest of [owner] standing on [tile] in their house
     */
    private fun guest(owner: Player, tile: Tile): Player {
        val guest = createPlayer(exit, "guest")
        guest.joinInstance(owner.instance()!!)
        guest["house_owner"] = owner.accountName
        guest.tele(tile)
        return guest
    }

    @Test
    fun `Climb in and out of a boxing ring`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "boxing_ring")
        player.equipment.set(EquipSlot.Weapon.index, "boxing_gloves_red")
        player.enterPortal(1)
        val rope = player.objects(room, "boxing_ring").first { it.shape == ObjectShape.WALL_STRAIGHT }
        player.tele(rope.tile)

        player.objectOption(rope, "Climb-over")
        tick(6)

        assertFalse(player.tile == rope.tile)
        assertEquals("boxing", player.get<String>("house_ring"))
        assertTrue(player["in_pvp", false])

        player.objectOption(rope, "Climb-over")
        tick(6)

        assertEquals(rope.tile, player.tile)
        assertNull(player.get<String>("house_ring"))
        assertFalse(player["in_pvp", false])
    }

    @Test
    fun `Can't equip anything but boxing gloves in a boxing ring`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "boxing_ring")
        player.equipment.set(EquipSlot.Weapon.index, "boxing_gloves_red")
        player.enterPortal(1)
        val rope = player.objects(room, "boxing_ring").first { it.shape == ObjectShape.WALL_STRAIGHT }
        player.tele(rope.tile)
        player.objectOption(rope, "Climb-over")
        tick(6)
        player.inventory.add("bronze_full_helm")

        player.itemOption("Wear", "bronze_full_helm")
        tick()

        assertEquals(1, player.inventory.count("bronze_full_helm"))
        assertTrue(player.containsMessage("weapons or armour in the boxing ring"))
    }

    @Test
    fun `Stored pets roam the menagerie until the house is left`() {
        val player = createOwner()
        player.addHouseRoom("menagerie", room)
        player.inventories.inventory("pet_house").add("pet_cat")
        player.enterPortal(1)
        val pets = { NPCs.filter { it.id == "poh_growncat" } }
        tick(5)

        assertEquals(1, pets().size)

        player.leaveHouse()
        tick()

        assertEquals(0, pets().size)
        assertEquals(1, player.inventories.inventory("pet_house").count("pet_cat"))
    }

    @Test
    fun `Pets stay in their house while a menagerie is moved and roam its new room afterwards`() {
        val player = createOwner()
        player.addHouseRoom("menagerie", room)
        player.inventories.inventory("pet_house").add("pet_cat")
        val pets = { NPCs.filter { it.id == "poh_growncat" } }
        player.enterPortal(2)
        tick(5)
        assertEquals(0, pets().size)

        val moved = roomPosition(1, 6, GROUND_LEVEL)
        player.moveHouseRoom(room, moved, 0)
        player.leaveHouse()
        player.tele(exit)
        player.enterPortal(1)

        // Pets wander up to five tiles from where they came out
        val centre = roomZone(player.instance()!!.tile.zone, moved).tile.add(4, 4)
        assertTrue(pets().single().tile.distanceTo(centre) <= 9)
    }

    @Test
    fun `Talk to a clockwork cat roaming the menagerie`() {
        val player = createOwner()
        player.addHouseRoom("menagerie", room)
        player.inventories.inventory("pet_house").add("clockwork_cat")
        player.enterPortal(1)
        tick(5)
        val cat = NPCs.first { it.id == "poh_clockwork_cat" }
        cat.mode = EmptyMode
        player.tele(cat.tile)

        player.npcOption(cat, "Interact")
        tickIf { player.dialogue == null }

        assertEquals("dialogue_message1", player.dialogue)
    }

    @TestFactory
    fun `Talk to pets roaming the menagerie`() = listOf(
        "pet_house_cat" to "poh_growncat",
        "pet_house_dog" to "poh_dog_bulldog_1",
        "pet_house_platypus" to "poh_platypus_2",
    ).map { (name, id) ->
        dynamicTest(name) {
            val player = createPlayer(emptyTile)
            val pet = createNPC(id, emptyTile.addY(1))

            player.npcOption(pet, "Interact")
            tickIf { player.dialogue == null }

            assertNotNull(player.dialogue)
        }
    }

    @Test
    fun `Every fully grown pet roams the menagerie`() {
        for (pet in Tables.get("pets").rows()) {
            val npc = pet.npcOrNull("overgrown_npc") ?: pet.npcOrNull("grown_npc") ?: pet.npc("baby_npc")
            assertNotNull(Rows.getOrNull("menagerie_pets.$npc"), pet.rowId)
        }
    }

    @Test
    fun `Climb into a ring over a corner`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "combat_ring")
        player.enterPortal(1)
        val corner = player.objects(room, "combat_ring").first { it.shape != ObjectShape.WALL_STRAIGHT }
        player.tele(corner.tile)

        player.objectOption(corner, "Climb-over")
        tick(6)

        assertEquals(1, player.tile.distanceTo(corner.tile))
        assertEquals("combat", player.get<String>("house_ring"))
    }

    @Test
    fun `Balance beam needs free hands to climb on and can't be walked off`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "balance_beam")
        player.equipment.set(EquipSlot.Weapon.index, "wooden_sword")
        player.enterPortal(1)
        val end = player.objects(room, "balance_beam_end").first()
        val start = end.tile
        val away = Direction.cardinal.first { GameObjects.at(start.add(it)).none { obj -> obj.id.startsWith("balance_beam") } }
        player.tele(start.add(away.delta.x * 2, away.delta.y * 2))

        player.objectOption(end, "Stand-on")
        tickIf { player.dialogue == null }
        tick(2)

        assertTrue(player.tile.distanceTo(start) > 0)
        assertNull(player.get<String>("house_ring"))

        player.equipment.remove(EquipSlot.Weapon.index, "wooden_sword")
        player.objectOption(end, "Stand-on")
        tick(8)

        assertEquals(start, player.tile)
        assertEquals("beam", player.get<String>("house_ring"))
        assertEquals("pugel", player.equipment[EquipSlot.Weapon.index].id)
    }

    @Test
    fun `Can't box without boxing gloves`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "boxing_ring")
        player.enterPortal(1)
        val rope = player.objects(room, "boxing_ring").first { it.shape == ObjectShape.WALL_STRAIGHT }
        player.tele(rope.tile)

        player.objectOption(rope, "Climb-over")
        tick(6)

        assertEquals(rope.tile, player.tile)
        assertTrue(player.containsMessage("boxing gloves"))
    }

    @Test
    fun `Climb the oubliette ladder up to the throne room`() {
        val owner = createOwner()
        owner.addHouseRoom("throne_room", room)
        owner.addHouseFurniture(room, "throne_room_trapdoor_space", "trapdoor")
        owner.addHouseRoom("oubliette", dungeon)
        owner.addHouseFurniture(dungeon, "oubliette_ladder_space", "oak_ladder")
        owner.enterPortal(1)
        val ladder = owner.objects(dungeon, "oak_ladder").first()

        owner.tele(ladder.tile.addY(-1))
        owner.objectOption(ladder, "Climb")
        tick(5)

        assertEquals(GROUND_LEVEL, owner.tile.level - owner.instance()!!.tile.level)
    }

    @Test
    fun `Dungeon doors are locked to guests in challenge mode`() {
        val owner = createOwner()
        owner.addHouseRoom("dungeon_corridor", dungeon)
        owner.addHouseFurniture(dungeon, "dungeon_door", "oak_door")
        owner.enterPortal(1)
        owner["house_challenge_mode"] = true
        val door = owner.objects(dungeon, "poh_dungeon_ldoor_oak_closed").first()
        val guest = guest(owner, door.tile)

        guest.objectOption(door, "Open")
        tick(6)

        assertTrue(guest.containsMessage("The door is locked."))
    }

    @Test
    fun `Opening dungeon doors doesn't leave their spaces behind`() {
        val owner = createOwner()
        owner.addHouseRoom("dungeon_corridor", dungeon)
        owner.addHouseFurniture(dungeon, "dungeon_door", "oak_door")
        owner.enterPortal(1)
        val door = owner.objects(dungeon, "poh_dungeon_ldoor_oak_closed").first()
        owner.tele(door.tile.addY(1))

        owner.objectOption(door, "Open")
        tick(6)

        assertNull(GameObjects.findOrNull(door.tile, "poh_dungeon_ldoor_oak_closed"))
        val corridor = roomZone(owner.instance()!!.tile.zone, dungeon)
        assertTrue(corridor.toCuboid().none { tile -> GameObjects.at(tile).any { it.id.startsWith("dungeon_door_space") } })
    }

    @Test
    fun `Owner keeps coins in a treasure chest`() {
        val owner = createOwner()
        owner.addHouseRoom("treasure_room", dungeon)
        owner.addHouseFurniture(dungeon, "treasure_room_treasure_space", "oak_chest")
        owner.inventory.add("coins", 1000)
        owner.enterPortal(1)
        val chest = owner.objects(dungeon, "oak_treasure_room_chest").first()

        owner.tele(chest.tile.addY(-1))
        owner.objectOption(chest, "Open")
        tickIf { owner.dialogue == null }
        owner.dialogueContinue()
        owner.dialogueOption("line1")
        owner.intEntry(600)
        tick()

        assertEquals(600, owner["house_treasure", 0])
        assertEquals(400, owner.inventory.count("coins"))
    }

    @Test
    fun `Upgrade a tool store`() {
        val owner = createOwner()
        owner.addHouseRoom("workshop", room)
        owner.addHouseFurniture(room, "workshop_tool", "tool_store_1")
        owner.inventory.add("hammer", "saw")
        owner.inventory.add("oak_plank", 2)
        owner.enterPortal(2)
        val store = owner.objects(room, "tool_store_1").first()

        owner.tele(store.tile.addY(-1))
        owner.objectOption(store, "Upgrade")
        tickIf { !owner.hasOpen("furniture_creation") }
        owner.interfaceOption("furniture_creation", "items", "Build", item = Item("tool_store_2"), slot = 0)

        assertEquals(listOf("exit_portal", "tool_store_2"), owner.houseFurnitureIds)
    }

    @Test
    fun `Get down from a balance beam`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "balance_beam")
        player.enterPortal(1)
        val end = player.objects(room, "balance_beam_end").first()
        val start = end.tile
        val away = Direction.cardinal.first { GameObjects.at(start.add(it)).none { obj -> obj.id.startsWith("balance_beam") } }
        player.tele(start.add(away.delta.x * 2, away.delta.y * 2))
        player.objectOption(end, "Stand-on")
        tick(8)
        assertEquals("beam", player.get<String>("house_ring"))

        player.objectOption(end, "Get-down")
        tick(8)

        assertNull(player.get<String>("house_ring"))
        assertNull(player.equipment[EquipSlot.Weapon.index].id.takeIf { it == "pugel" })
        assertTrue(player.tile.distanceTo(start) > 0)
    }

    @Test
    fun `Removing a balance beam outside building mode doesn't walk on to it`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "balance_beam")
        player.enterPortal(1)
        val end = player.objects(room, "balance_beam_end").first()
        val away = Direction.cardinal.first { GameObjects.at(end.tile.add(it)).none { obj -> obj.id.startsWith("balance_beam") } }
        val start = end.tile.add(away.delta.x * 3, away.delta.y * 3)
        player.tele(start)

        player.objectOption(end, "Remove")
        tickIf { !player.containsMessage("only do that in building mode") }
        tick(4)

        assertTrue(GameObjects.at(player.tile).none { it.id.startsWith("balance_beam") })
        assertTrue(player.tile.distanceTo(end.tile) > 1)
    }

    @Test
    fun `Magic barrier comes back after walking through`() {
        val player = createOwner()
        player.addHouseRoom("combat_room", room)
        player.addHouseFurniture(room, "combat_ring", "ranging_pedestals")
        player.enterPortal(1)
        val barrier = player.objects(room, "magic_barrier").first()
        player.tele(barrier.tile)

        player.objectOption(barrier, "Walk-through")
        tickIf { GameObjects.findOrNull(barrier.tile, "magic_barrier_off") == null }
        tick(5)

        assertNotNull(GameObjects.findOrNull(barrier.tile, "magic_barrier"))
        assertNull(GameObjects.findOrNull(barrier.tile, "magic_barrier_off"))
    }

    @Test
    fun `Building a second costume room moves the first with its furniture`() {
        val player = createOwner()
        player.levels.set(Skill.Construction, 99)
        player.addHouseRoom("costume_room", room)
        player.addHouseFurniture(room, "costume_room_cape_rack_space", "oak_cape_rack")
        player.inventory.add("coins", 50000)
        player.enterPortal(2)
        val start = roomZone(player.instance()!!.tile.zone, START_ROOM)
        val door = start.toCuboid().flatMap { GameObjects.at(it) }.first { it.id.startsWith("door_hotspot") && roomSide(it.tile) != Direction.EAST }
        val target = roomPosition(player.instance()!!.tile.zone, start.add(roomSide(door.tile)))!!

        player.objectOption(door, "Build")
        tickIf { !player.hasOpen("room_creation") }
        player.interfaceOption("room_creation", "costume_room", "Build")
        tick()
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueOption("line3")
        tick()

        assertEquals(1, player.houseRoomIds.count { it == "costume_room" })
        assertEquals("costume_room", player.houseRoom(target))
        assertNull(player.houseRoom(room))
        assertEquals("oak_cape_rack", player.houseFurniture(target, "costume_room_cape_rack_space"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't remove a room from under another`() {
        val player = createOwner()
        player.addHouseRoom("parlour", room)
        player.addHouseRoom("bedroom", roomAbove(room))
        player.enterPortal(2)
        val zone = roomZone(player.instance()!!.tile.zone, START_ROOM)
        val door = zone.toCuboid().flatMap { GameObjects.at(it) }.first { it.id.startsWith("door_hotspot") && roomSide(it.tile) == Direction.EAST }

        player.objectOption(door, "Build")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        tick()

        assertNull(player.dialogue)
        assertEquals("parlour", player.houseRoom(room))
    }

    @Test
    fun `Can't remove a costume room with costumes in`() {
        val player = createOwner()
        player.addHouseRoom("costume_room", room)
        player.addVarbit("poh_toy_box", "snow_globe")
        player.enterPortal(2)
        val zone = roomZone(player.instance()!!.tile.zone, START_ROOM)
        val door = zone.toCuboid().flatMap { GameObjects.at(it) }.first { it.id.startsWith("door_hotspot") && roomSide(it.tile) == Direction.EAST }

        player.objectOption(door, "Build")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        tick()

        assertNull(player.dialogue)
        assertEquals("costume_room", player.houseRoom(room))
    }

    @Test
    fun `Opening every door of a dungeon junction doesn't leave their spaces behind`() {
        val owner = createOwner()
        owner.addHouseRoom("dungeon_junction", dungeon)
        owner.addHouseFurniture(dungeon, "dungeon_door", "oak_door")
        owner.enterPortal(1)
        val junction = roomZone(owner.instance()!!.tile.zone, dungeon)
        val doors = junction.toCuboid().flatMap { GameObjects.at(it) }.filter { it.id == "poh_dungeon_ldoor_oak_closed" }
        assertTrue(doors.isNotEmpty())

        for (door in doors) {
            owner.tele(door.tile.addY(1))
            owner.objectOption(door, "Open")
            tick(6)
        }

        assertTrue(junction.toCuboid().none { tile -> GameObjects.at(tile).any { it.id.startsWith("dungeon_door_space") } })
    }

    @Test
    fun `Games rooms can't be moved`() {
        val player = createOwner()
        player.levels.set(Skill.Construction, 99)
        player.addHouseRoom("games_room", room)
        player.inventory.add("coins", 50000)
        player.enterPortal(2)
        val start = roomZone(player.instance()!!.tile.zone, START_ROOM)
        val door = start.toCuboid().flatMap { GameObjects.at(it) }.first { it.id.startsWith("door_hotspot") && roomSide(it.tile) != Direction.EAST }

        player.objectOption(door, "Build")
        tickIf { !player.hasOpen("room_creation") }
        player.interfaceOption("room_creation", "games_room", "Build")
        tick()
        player.dialogueContinue()
        tick()

        assertNull(player.dialogue)
        assertEquals("games_room", player.houseRoom(room))
        assertEquals(50000, player.inventory.count("coins"))
    }

    @Test
    fun `Removing a room returns displayed items`() {
        val player = createOwner()
        player.addHouseRoom("quest_hall", room)
        player.addHouseFurniture(room, "quest_hall_sword_space", "silverlight_2")
        player.addHouseFurniture(room, "quest_hall_guild_trophy_space", "cape_of_legends_2")
        player.enterPortal(2)
        val zone = roomZone(player.instance()!!.tile.zone, START_ROOM)
        val door = zone.toCuboid().flatMap { GameObjects.at(it) }.first { it.id.startsWith("door_hotspot") && roomSide(it.tile) == Direction.EAST }

        player.objectOption(door, "Build")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick()

        assertNull(player.houseRoom(room))
        assertEquals(1, player.inventory.count("silverlight"))
        assertEquals(1, player.inventory.count("cape_of_legends"))
    }

    @Test
    fun `Removing a statue starts it again but removing its study doesn't`() {
        val player = createOwner()
        player.addHouseRoom("study", room)
        player.addHouseFurniture(room, "study_statue_space", "statue_2")
        player.addHouseFurniture(room, "study_lectern_space", "oak_lectern")
        player["dahmaroc_statue"] = 10

        player.removeHouseFurniture(room, "study_lectern_space")
        assertEquals(10, player["dahmaroc_statue", 0])
        player.removeHouseRoom(room)
        assertEquals(10, player["dahmaroc_statue", 0])

        player.addHouseRoom("study", room)
        player.addHouseFurniture(room, "study_statue_space", "statue_2")
        player.removeHouseFurniture(room, "study_statue_space")
        assertEquals(0, player["dahmaroc_statue", 0])
    }
}
