package content.skill.dungeoneering

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class DungeonDoorsTest : WorldTest() {

    @ParameterizedTest
    @CsvSource(
        "Imbue-energy, runed_door_frozen, Runecrafting,",
        "Force-bar, barred_door_frozen, Strength, unbarred_door_frozen",
        "Mine, pile_of_rocks_frozen, Mining,",
        "Burn, flammable_debris_frozen, Firemaking,",
        "Dispel, magical_barrier_frozen, Magic,",
        "Exorcise, dark_spirit_frozen, Prayer,",
        "Chop-down, wooden_barricade_frozen, Woodcutting, cleared_barricade_door_frozen",
        "Repair-key, broken_key_door_frozen, Smithing, fixed_key_door_frozen",
        "Fix-pulley, broken_pulley_door_frozen, Crafting, fixed_pulley_door_frozen",
        "Disarm, locked_door_frozen, Agility, unlocked_door_frozen",
        "Pick-lock, padlocked_door_frozen, Thieving, picked_door_frozen",
        "Dismiss, ramokee_exile_frozen, Summoning,",
        "Add-compound, liquid_lock_door_frozen, Herblore, exploded_liquid_door_frozen",
        "Prune-vines, vine_covered_door_frozen, Farming,",
        "Repair, collapsing_doorframe_frozen, Construction, repaired_door_frozen",
        "Repair, collapsing_doorframe_occult, Construction, repaired_door_occult",
    )
    fun `Clear a skill door for experience`(option: String, id: String, skill: Skill, cleared: String?) {
        val door = door(id, skill, 7)
        val player = adventurer(door, skill, 7)

        player.objectOption(door, option)
        var animated = false
        repeat(10) {
            tick()
            animated = animated || player.visuals.animation.force != -1
        }

        assertTrue(animated)
        assertEquals(cleared, GameObjects.getLayer(door.tile, ObjectLayer.GROUND)?.id)
        assertEquals(Level.experience(7) + 35.0, player.experience.get(skill))
    }

    @Test
    fun `Can't clear a skill door without the level`() {
        val door = door("barred_door_frozen", Skill.Strength, 8)
        val player = adventurer(door, Skill.Strength, 7)

        player.objectOption(door, "Force-bar")
        tick(10)

        assertTrue(GameObjects.contains(door))
        assertTrue(player.containsMessage("You need a Strength level of 8 to do that."))
        assertEquals(Level.experience(7), player.experience.get(Skill.Strength))
    }

    @Test
    fun `Clear a skill door with no prayer points left`() {
        val door = door("dark_spirit_frozen", Skill.Prayer, 7)
        val player = adventurer(door, Skill.Prayer, 7)
        player.levels.set(Skill.Prayer, 0)

        player.objectOption(door, "Exorcise")
        tick(5)

        assertFalse(GameObjects.contains(door))
    }

    @ParameterizedTest
    @CsvSource(
        "Mine, pile_of_rocks_frozen, Mining, pickaxe",
        "Chop-down, wooden_barricade_frozen, Woodcutting, hatchet",
    )
    fun `Can't clear a skill door without the tool`(option: String, id: String, skill: Skill, tool: String) {
        val door = door(id, skill, 7)
        val player = adventurer(door, skill, 7, tools = false)
        player.inventory.add("bathus_$tool")

        player.objectOption(door, option)
        tick(6)

        assertTrue(GameObjects.contains(door))
        assertEquals(Level.experience(7), player.experience.get(skill))
    }

    @ParameterizedTest
    @CsvSource(
        "0, 0, 13564",
        "0, 1, 13565",
        "1, 0, 13564",
        "1, 1, 13565",
        "2, 0, 13565",
        "2, 1, 13564",
        "3, 0, 13565",
        "3, 1, 13564",
    )
    fun `Lift the bar from the side stood at`(rotation: Int, offset: Int, anim: Int) {
        val door = door("barred_door_frozen", Skill.Strength, 1, rotation)
        val player = adventurer(door, Skill.Strength, 1)
        player.tele(standing(door, offset))

        player.objectOption(door, "Force-bar")
        tick(1)

        assertEquals(anim, player.visuals.animation.force)
    }

    @Test
    fun `Only the first party member to clear a door gets experience`() {
        val door = door("flammable_debris_frozen", Skill.Firemaking, 7)
        val player = adventurer(door, Skill.Firemaking, 7)
        val other = adventurer(door, Skill.Firemaking, 7)

        player.objectOption(door, "Burn")
        other.objectOption(door, "Burn")
        tick(10)

        assertFalse(GameObjects.contains(door))
        assertEquals(2 * Level.experience(7) + 35.0, player.experience.get(Skill.Firemaking) + other.experience.get(Skill.Firemaking))
    }

    private val room = DungeonRoom(Tile(0, 0), isCritical = true)

    private fun door(id: String, skill: Skill, level: Int, rotation: Int = 1): GameObject {
        room.doors[rotation] = DungeonDoor.Blocked(skill, level)
        return createObject(id, emptyTile, rotation = rotation)
    }

    private fun adventurer(door: GameObject, skill: Skill, level: Int, tools: Boolean = true): Player {
        val dungeon = DungeonMap(4, 4, Tile(0, 0), arrayOfNulls<DungeonRoom>(16).apply { fill(room) }, "frozen", 1)
        dungeon.region = emptyTile.region
        val player = createPlayer(standing(door, 0))
        player["dungeon"] = dungeon
        player.experience.set(skill, Level.experience(level))
        if (tools) {
            player.inventory.add("novite_pickaxe")
            player.inventory.add("novite_hatchet")
        }
        return player
    }

    /**
     * The tile inside the room in front of the [door]
     */
    private fun standing(door: GameObject, offset: Int): Tile = when (door.rotation) {
        0 -> door.tile.add(1, offset)
        1 -> door.tile.add(offset, -1)
        2 -> door.tile.add(-1, offset)
        else -> door.tile.add(offset, 1)
    }
}
