package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import content.quest.instance
import content.quest.joinInstance
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.HouseChallenge.Companion.guarded
import content.skill.construction.HouseChallenge.Companion.startChallenge
import content.skill.construction.HouseChallenge.Companion.stopChallenge
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.GROUND_LEVEL
import content.skill.construction.HouseGrid.START_ROOM
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.addHouseFurniture
import content.skill.construction.HouseRooms.addHouseRoom
import content.skill.construction.HouseRooms.removeHouseRoom
import dialogueContinue
import dialogueOption
import intEntry
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseDungeonTest : WorldTest() {

    private val portal = Tile(2951, 3222)
    private val exit = Tile(2953, 3224)
    private val throne = roomPosition(4, 3, GROUND_LEVEL)
    private val below = roomPosition(4, 3, DUNGEON_LEVEL)

    private fun createOwner(room: String, vararg furniture: Pair<String, String>): Player {
        val player = createPlayer(exit, "owner")
        player["house_location"] = "rimmington"
        player.addHouseRoom("garden", START_ROOM)
        player.addHouseFurniture(START_ROOM, "garden_centrepiece_space", "exit_portal")
        player.addHouseRoom(room, below)
        for ((hotspot, id) in furniture) {
            player.addHouseFurniture(below, hotspot, id)
        }
        return player
    }

    private fun Player.enterPortal(option: Int = 1) {
        objectOption(GameObjects.find(portal, "house_portal_rimmington"), "Enter")
        tickIf { dialogue == null }
        dialogueOption("line$option")
        tickIf { hasOpen("house_loading") }
    }

    private fun Player.zone(position: Int) = roomZone(instance()!!.tile.zone, position)

    private fun Player.objects(position: Int, id: String): List<GameObject> = zone(position).toCuboid().mapNotNull { GameObjects.findOrNull(it, id) }

    private fun guards(id: String): List<NPC> = NPCs.filter { it.id == id && it.contains("house_owner") }

    private fun guest(owner: Player, tile: Tile, name: String = "guest"): Player {
        val guest = createPlayer(exit, name)
        guest.experience.set(Skill.Constitution, Level.experience(99))
        guest.levels.set(Skill.Constitution, 990)
        guest.joinInstance(owner.instance()!!)
        guest["house_owner"] = owner.accountName
        guest.tele(tile)
        return guest
    }

    /**
     * Rolls the [value] for chances out of 256, highest is always a failure
     */
    private fun roll(value: Int) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = if (until == 256) value else 0
        override fun nextInt(from: Int, until: Int) = from
    })

    @Test
    fun `Challenge mode swaps guards with monsters`() {
        val owner = createOwner("dungeon_corridor", "dungeon_guard_space_3" to "skeleton_guard")
        owner.enterPortal()
        assertEquals(1, owner.objects(below, "skeleton_guard").size)

        owner.startChallenge(pvp = false)
        tick()

        assertTrue(owner.objects(below, "skeleton_guard").isEmpty())
        assertTrue(owner.objects(below, "dungeon_guard_space_3").isEmpty())
        assertEquals(1, guards("poh_skeleton").size)
        assertTrue(owner.guarded(below))

        owner.stopChallenge()
        tick(2)

        assertEquals(1, owner.objects(below, "skeleton_guard").size)
        assertTrue(guards("poh_skeleton").isEmpty())
        assertFalse(owner.guarded(below))

        owner.startChallenge(pvp = false)
        tick()
        assertTrue(owner.objects(below, "skeleton_guard").isEmpty())
        assertTrue(owner.objects(below, "dungeon_guard_space_3").isEmpty())
        assertEquals(1, guards("poh_skeleton").size)
        owner.stopChallenge()
        assertEquals(1, owner.objects(below, "skeleton_guard").size)
    }

    @Test
    fun `Every guard has a monster and hidden traps come back`() {
        for (row in Tables.get("house_guards").rows()) {
            assertTrue(Tables.objList("house_furniture.${row.rowId}.objects").isNotEmpty(), row.rowId)
        }
        val owner = createOwner("dungeon_corridor", "dungeon_trap_space" to "man_trap")
        owner.enterPortal()

        owner.startChallenge(pvp = false)
        assertEquals(2, owner.objects(below, "man_trap_hidden").size)
        owner.stopChallenge()

        assertEquals(2, owner.objects(below, "man_trap").size)
    }

    @Test
    fun `Leaving the house removes its monsters`() {
        val owner = createOwner("dungeon_corridor", "dungeon_guard_space_3" to "hellhound")
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        tick()

        owner.leaveHouse()
        tick(2)

        assertTrue(guards("poh_hellhound").isEmpty())
        assertFalse(owner["house_challenge_mode", false])
    }

    @Test
    fun `Dead guards don't come back or drop loot`() {
        val owner = createOwner("treasure_room", "treasure_room_monster_space" to "demon")
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        tick()

        guards("poh_demon").single().levels.set(Skill.Constitution, 0)
        tick(20)

        assertFalse(owner.guarded(below))
        assertTrue(guards("poh_demon").isEmpty())
    }

    @Test
    fun `Players can only fight underground in pvp challenge mode`() {
        val owner = createOwner("dungeon_corridor")
        owner.enterPortal()
        val guest = guest(owner, owner.zone(below).tile.add(3, 3))
        tick()

        owner.startChallenge(pvp = false)
        assertFalse(guest["in_pvp", false])
        assertTrue(guest["house_dungeon", false])

        owner.startChallenge(pvp = true)
        assertTrue(guest["in_pvp", false])
        assertFalse(owner["in_pvp", false])

        guest.tele(owner.zone(START_ROOM).tile.add(3, 1))
        tick(2)
        assertFalse(guest["in_pvp", false])
        assertFalse(guest.contains("in_multi_combat"))
    }

    @Test
    fun `Man trap hurts and is revealed`() {
        roll(255)
        val owner = createOwner("dungeon_corridor", "dungeon_trap_space" to "man_trap")
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        val trap = owner.objects(below, "man_trap_hidden").first()
        val guest = guest(owner, trap.tile.addY(-1))
        tick()

        guest.walkTo(trap.tile)
        tick(6)

        assertEquals(900, guest.levels.get(Skill.Constitution))
        assertEquals(1, owner.objects(below, "man_trap").size)
    }

    @Test
    fun `Traps can be dodged`() {
        roll(0)
        val owner = createOwner("dungeon_corridor", "dungeon_trap_space" to "marble_trap")
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        val trap = owner.objects(below, "marble_trap_hidden").first()
        val guest = guest(owner, trap.tile.addY(-1))
        tick()

        guest.walkTo(trap.tile)
        tick(6)

        assertEquals(15.0, guest.experience.get(Skill.Agility))
    }

    @Test
    fun `Traps do nothing outside of challenge mode`() {
        roll(255)
        val owner = createOwner("dungeon_corridor", "dungeon_trap_space" to "man_trap")
        owner.enterPortal()
        val trap = owner.objects(below, "man_trap").first()
        val guest = guest(owner, trap.tile.addY(-1))
        tick()

        guest.walkTo(trap.tile)
        tick(6)

        assertEquals(990, guest.levels.get(Skill.Constitution))
    }

    @Test
    fun `Teleport trap drops players into the oubliette`() {
        roll(255)
        val owner = createOwner("dungeon_corridor", "dungeon_trap_space" to "teleport_trap")
        val oubliette = roomPosition(2, 2, DUNGEON_LEVEL)
        owner.addHouseRoom("oubliette", oubliette)
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        val trap = owner.objects(below, "teleport_trap_hidden").first()
        val guest = guest(owner, trap.tile.addY(-1))
        tick()

        guest.walkTo(trap.tile)
        tick(6)

        assertEquals(owner.zone(oubliette), guest.tile.zone)
    }

    @Test
    fun `Pit guardian keeps players inside until it dies`() {
        val owner = createOwner("dungeon_pit", "dungeon_pit_guardian_space" to "pit_dog")
        owner.enterPortal()
        assertTrue(owner.objects(below, "dungeon_pit_door_space_left").isEmpty())
        owner.startChallenge(pvp = false)
        tick()
        val door = owner.objects(below, "poh_dungeon_ldoor_oak_closed").first()
        val inside = owner.zone(below).tile.add(3, 5)
        val guest = guest(owner, inside)

        guest.objectOption(owner.objects(below, "poh_dungeon_ldoor_oak_closed").first { it.tile == owner.zone(below).tile.add(3, 6) }, "Open")
        tick(6)
        assertTrue(guest.containsMessage("guardian of the pit"))

        guards("poh_pit_dog").single().levels.set(Skill.Constitution, 0)
        tick(3)
        assertNull(GameObjects.findOrNull(door.tile, "poh_dungeon_ldoor_oak_closed"))
    }

    @Test
    fun `Pit doors don't shut on a room which replaced the pit`() {
        val owner = createOwner("dungeon_pit", "dungeon_pit_guardian_space" to "pit_dog")
        owner.enterPortal()
        assertNotNull(owner.get<List<GameObject>>("house_pit_doors_$below"))
        owner.leaveHouse()
        owner.removeHouseRoom(below)
        owner.addHouseRoom("treasure_room", below)
        owner.addHouseFurniture(below, "treasure_room_monster_space", "demon")

        owner.enterPortal()
        owner.startChallenge(pvp = false)
        tick()

        assertNull(owner.get<List<GameObject>>("house_pit_doors_$below"))
        assertTrue(owner.objects(below, "poh_dungeon_ldoor_oak_closed").isEmpty())
        assertTrue(owner.objects(below, "poh_dungeon_rdoor_oak_closed").isEmpty())
    }

    @Test
    fun `Guests take the treasure once the guardian is dead`() {
        val owner = createOwner("treasure_room", "treasure_room_monster_space" to "demon", "treasure_room_treasure_space" to "oak_chest")
        owner["house_treasure"] = 5000
        owner.enterPortal()
        val chest = owner.objects(below, "oak_treasure_room_chest").single()
        val guest = guest(owner, chest.tile.addY(-1))
        guest.objectOption(chest, "Open")
        tick(3)
        assertTrue(guest.containsMessage("locked"))

        owner.startChallenge(pvp = false)
        tick()
        guards("poh_demon").single().levels.set(Skill.Constitution, 0)
        tick(12)
        guest.objectOption(chest, "Open")
        tick(3)

        assertEquals(5000, guest.inventory.count("coins"))
        assertEquals(0, owner["house_treasure", 0])
        assertEquals(1, owner.objects(below, "oak_treasure_room_chest_opened").size)
    }

    @Test
    fun `Chests only hold so many coins`() {
        val owner = createOwner("treasure_room", "treasure_room_treasure_space" to "wooden_crate")
        owner.inventory.add("coins", 5000)
        owner.enterPortal()
        val chest = owner.objects(below, "wooden_treasure_crate").single()
        owner.tele(chest.tile.addY(-1))

        owner.objectOption(chest, "Open")
        tickIf { owner.dialogue == null }
        owner.dialogueContinue()
        owner.dialogueOption("line1")
        owner.intEntry(5000)
        owner.dialogueContinue()

        assertEquals(1500, owner["house_treasure", 0])
        assertEquals(3500, owner.inventory.count("coins"))
    }

    @Test
    fun `Oubliette cages are locked to guests`() {
        val owner = createOwner("oubliette", "oubliette_prison" to "steel_cage")
        owner.enterPortal()
        val door = owner.objects(below, "steel_cage_door_closed").single()
        val guest = guest(owner, door.tile)

        guest.objectOption(door, "Open")
        tick(4)

        assertTrue(guest.containsMessage("The door is locked."))
        assertEquals(11, owner.objects(below, "steel_cage").size)
    }

    @ParameterizedTest
    @CsvSource("flame_pit,12", "tentacle_pool,0")
    fun `Oubliette floors only hurt in challenge mode`(floor: String, damage: Int) {
        roll(0)
        val owner = createOwner("oubliette", "oubliette_prison" to "steel_cage", "oubliette_floor" to floor)
        owner.enterPortal()
        val guest = guest(owner, owner.zone(below).tile.add(3, 3))
        tick(6)
        assertEquals(990, guest.levels.get(Skill.Constitution))

        owner.startChallenge(pvp = false)
        tick(4)

        assertEquals(damage > 0, guest.levels.get(Skill.Constitution) < 990)
    }

    @Test
    fun `Lever cages players until it's pulled again`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "steel_cage_2")
        owner.enterPortal()
        val middle = owner.zone(throne).tile.add(3, 3)
        val guest = guest(owner, middle)
        val lever = owner.objects(throne, "oak_lever").single()
        owner.tele(lever.tile.addY(-1))
        tick()

        owner.objectOption(lever, "Pull")
        tick(3)
        assertEquals(4, owner.objects(throne, "throne_room_steel_cage").size)
        guest.walkTo(middle.addX(-2))
        tick(4)
        assertEquals(middle, guest.tile)

        owner.objectOption(lever, "Pull")
        tick(3)
        assertTrue(owner.objects(throne, "throne_room_steel_cage").isEmpty())
        guest.walkTo(middle.addX(-2))
        tick(4)
        assertNotEquals(middle, guest.tile)
    }

    @Test
    fun `Trapdoor floor drops players into the oubliette`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "trapdoor_4")
        owner.enterPortal()
        val guest = guest(owner, owner.zone(throne).tile.add(4, 4))
        val lever = owner.objects(throne, "oak_lever").single()
        owner.tele(lever.tile.addY(-1))
        tick()

        owner.objectOption(lever, "Pull")
        tick(3)

        assertEquals(owner.zone(below), guest.tile.zone)
    }

    @Test
    fun `Greater magic cage expels prisoners`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "greater_magic_cage")
        owner.enterPortal()
        val guest = guest(owner, owner.zone(throne).tile.add(3, 3))
        guest["instance_logout"] = true
        val lever = owner.objects(throne, "oak_lever").single()
        owner.tele(lever.tile.addY(-1))
        tick()

        owner.objectOption(lever, "Pull")
        tickIf { owner.dialogue == null }
        owner.dialogueOption("line3")
        tick(2)

        assertFalse(guest.contains("house_owner"))
        assertFalse(guest.contains("house_caged"))
        assertTrue(owner.objects(throne, "throne_room_greater_magic_circle").isEmpty())
    }

    @Test
    fun `Open a trapdoor and climb down to the oubliette`() {
        val owner = createOwner("oubliette", "oubliette_ladder_space" to "oak_ladder")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_trapdoor_space", "trapdoor")
        owner.enterPortal()
        val trapdoor = owner.objects(throne, "oak_trapdoor").single()
        owner.tele(trapdoor.tile.addY(-1))

        owner.objectOption(trapdoor, "Open")
        tick(3)
        owner.objectOption(owner.objects(throne, "oak_trapdoor_opened").single(), "Go-down")
        tick(5)

        assertEquals(owner.zone(below), owner.tile.zone)
    }

    @Test
    fun `Owners can only use their chest outside of challenge mode`() {
        val owner = createOwner("treasure_room", "treasure_room_treasure_space" to "oak_chest")
        owner["house_treasure"] = 1000
        owner.enterPortal()
        val chest = owner.objects(below, "oak_treasure_room_chest").single()
        owner.tele(chest.tile.addY(-1))
        owner.startChallenge(pvp = false)
        tick()

        owner.objectOption(chest, "Open")
        tick(3)
        assertNull(owner.dialogue)
        assertTrue(owner.containsMessage("Only guests can open the chest"))

        owner.stopChallenge()
        owner.objectOption(chest, "Open")
        tickIf { owner.dialogue == null }
        owner.dialogueContinue()
        owner.dialogueOption("line2")

        assertEquals(1000, owner.inventory.count("coins"))
        assertEquals(0, owner["house_treasure", 0])
        assertTrue(owner.containsMessage("In the chest you find 1,000 coins!"))
    }

    @ParameterizedTest
    @CsvSource(
        "Pick-lock,Thieving,oak_door,,99,250,100,true",
        "Pick-lock,Thieving,oak_door,,99,251,0,false",
        "Force,Strength,marble_door,,1,2,200,true",
        "Pick-lock,Thieving,marble_door,,1,52,0,false",
        "Pick-lock,Thieving,marble_door,lockpick,1,52,200,true",
    )
    fun `Locked doors are opened by skill`(option: String, skill: String, door: String, tool: String?, level: Int, roll: Int, xp: Int, opened: Boolean) {
        val owner = createOwner("dungeon_corridor", "dungeon_door" to door)
        owner.enterPortal()
        owner.startChallenge(pvp = false)
        tick()
        val material = door.removeSuffix("_door")
        val closed = owner.objects(below, "poh_dungeon_ldoor_${material}_closed").first()
        val guest = guest(owner, closed.tile)
        guest.levels.set(Skill.of(skill)!!, level)
        if (tool != null) {
            guest.inventory.add(tool)
        }
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until == 256) roll else 0
        })

        guest.objectOption(closed, option)
        tick(6)

        assertEquals(opened, GameObjects.findOrNull(closed.tile, closed.id) == null)
        assertEquals(xp / 10.0, guest.experience.get(Skill.of(skill)!!), 0.01)
    }

    @Test
    fun `Cages are released when the house is left`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "steel_cage_2")
        owner.enterPortal()
        val lever = owner.objects(throne, "oak_lever").single()
        owner.tele(lever.tile.addY(-1))
        tick()
        owner.objectOption(lever, "Pull")
        tick(3)
        assertTrue(owner.contains("house_cage_$throne"))

        owner.leaveHouse()

        assertFalse(owner.contains("house_cage_$throne"))
    }

    @Test
    fun `Guests can't expel the owner from their own house`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "greater_magic_cage")
        owner.enterPortal()
        val lever = owner.objects(throne, "oak_lever").single()
        val guest = guest(owner, lever.tile.addY(-1))
        owner.tele(owner.zone(throne).tile.add(3, 3))
        tick()

        guest.objectOption(lever, "Pull")
        tickIf { guest.dialogue == null }
        assertTrue(owner.contains("house_caged"))
        guest.dialogueOption("line3")
        tick(2)

        assertEquals(owner.accountName, owner["house_owner", ""])
        assertEquals(owner.accountName, guest["house_owner", ""])
        assertFalse(owner.contains("house_caged"))
    }

    @Test
    fun `Dying in a cage lets the player move again`() {
        val owner = createOwner("oubliette")
        owner.addHouseRoom("throne_room", throne)
        owner.addHouseFurniture(throne, "throne_room_lever_space", "oak_lever")
        owner.addHouseFurniture(throne, "throne_room_floor_space", "steel_cage_2")
        owner.enterPortal()
        val guest = guest(owner, owner.zone(throne).tile.add(3, 3))
        val lever = owner.objects(throne, "oak_lever").single()
        owner.tele(lever.tile.addY(-1))
        tick()
        owner.objectOption(lever, "Pull")
        tick(3)
        assertTrue(guest.contains("house_caged"))

        guest.levels.set(Skill.Constitution, 0)
        tick(8)

        assertFalse(guest.contains("house_caged"))
        val spawn = guest.tile
        assertEquals(owner.zone(START_ROOM), spawn.zone)
        guest.walkTo(spawn.addY(-2))
        tick(4)
        assertNotEquals(spawn, guest.tile)
    }
}
