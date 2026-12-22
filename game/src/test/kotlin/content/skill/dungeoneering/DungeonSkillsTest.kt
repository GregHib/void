package content.skill.dungeoneering

import FakeRandom
import WorldTest
import containsMessage
import dialogueOption
import itemOnItem
import itemOnObject
import kotlinx.coroutines.test.runTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import walk
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

internal class DungeonSkillsTest : WorldTest() {

    @Test
    fun `Fishing catches with a feather every two ticks`() {
        roll(619)
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher()

        player.objectOption(spot, "Fish")
        tick(5)

        assertEquals(2, player.inventory.count("raw_heim_crab"))
        assertEquals(18, player.inventory.count("feather_dungeoneering"))
        assertEquals(18.0, player.experience.get(Skill.Fishing))
    }

    @Test
    fun `Fishing can fail to catch`() {
        roll(620)
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher()

        player.objectOption(spot, "Fish")
        tick(7)

        assertEquals(0, player.inventory.count("raw_heim_crab"))
        assertEquals(20, player.inventory.count("feather_dungeoneering"))
    }

    @Test
    fun `Fishing chance increases with level up to a limit`() {
        roll(856)
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher(level = 99)

        player.objectOption(spot, "Fish")
        tick(3)
        assertEquals(1, player.inventory.count("raw_heim_crab"))

        roll(857)
        tick(4)
        assertEquals(1, player.inventory.count("raw_heim_crab"))
    }

    @Test
    fun `Fishing spots always catch on the fourteenth attempt then deplete`() {
        roll(999)
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher()

        player.objectOption(spot, "Fish")
        tick(27)
        assertTrue(GameObjects.contains(spot))
        assertEquals(0, player.inventory.count("raw_heim_crab"))

        tick(2)
        assertFalse(GameObjects.contains(spot))
        assertEquals(1, player.inventory.count("raw_heim_crab"))
        assertTrue(player.containsMessage("You have depleted this resource."))
    }

    @Test
    fun `Fishing spots keep attempts between players`() {
        roll(999)
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher()
        player.objectOption(spot, "Fish")
        tick(21)
        player.walk(emptyTile.addX(-3))
        tick(5)
        val other = fisher()
        other["dungeon"] = player.dungeonMap!!

        other.objectOption(spot, "Fish")
        tick(9)

        assertFalse(GameObjects.contains(spot))
        assertEquals(0, player.inventory.count("raw_heim_crab"))
        assertEquals(1, other.inventory.count("raw_heim_crab"))
    }

    @Test
    fun `Can't fish without feathers`() {
        val spot = createObject("rand_fishing_resource_1", emptyTile.addY(1))
        val player = fisher(feathers = 0)

        player.objectOption(spot, "Fish")
        tick(5)

        assertTrue(player.containsMessage("You need feathers to lure any fish here."))
        assertEquals(0, player.inventory.count("raw_heim_crab"))
    }

    @Test
    fun `Can't fish without the level`() {
        val spot = createObject("rand_fishing_resource_2", emptyTile.addY(1))
        val player = fisher(level = 9)

        player.objectOption(spot, "Fish")
        tick(5)

        assertEquals(0, player.inventory.count("raw_red_eye"))
    }

    @ParameterizedTest
    @CsvSource("1, false", "2, true")
    fun `Fishing spots replace placeholders above complexity one`(complexity: Int, spawned: Boolean) {
        val player = createPlayer(Tile(3449, 3725), "explorer")
        player.rights = PlayerRights.Admin
        player.inventory.add("ring_of_kinship")
        player.experience.set(Skill.Fishing, 14_000_000.0)
        setRandom(Random(1))
        runTest { Commands.call(player, "start_dungeon 1 small $complexity") }
        tick(3)
        val dungeon = player.dungeonMap!!
        val rooms = dungeon.grid.filterNotNull().filter { !it.open }

        roll(0)
        for (room in rooms) {
            room.open(player, dungeon)
        }

        val placeholders = rooms.sumOf { it.findObjects(dungeon, setOf("rand_fishing_resource")).size }
        val spots = rooms.sumOf { it.findObjects(dungeon, setOf("rand_fishing_resource_10")).size }
        assertEquals(spawned, spots > 0)
        assertEquals(!spawned, placeholders > 0)
    }

    @ParameterizedTest
    @CsvSource(
        // At the requirement, a tier hotter, a tier cooler, at the limit and on a range
        "rand_fire_2, 10, 551",
        "rand_fire_3, 10, 551",
        "rand_fire_1, 10, 525",
        "rand_fire_2, 99, 807",
        "rand_range_lit_2_frozen, 99, 957",
    )
    fun `Cooking chances`(id: String, level: Int, chance: Int) {
        val fire = createObject(id, emptyTile.addY(1))
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Cooking, level)
        player.inventory.add("raw_red_eye")

        roll(chance)
        player.itemOnObject(fire, 0)
        tick(4)
        assertEquals("burnt_red_eye", player.inventory[0].id)
        assertEquals(0.0, player.experience.get(Skill.Cooking))
        assertTrue(player.containsMessage("You accidentally burn the red-eye."))

        player.inventory.add("raw_red_eye")
        roll(chance - 1)
        player.itemOnObject(fire, 1)
        tick(4)
        assertEquals("red_eye", player.inventory[1].id)
        assertEquals(41.0, player.experience.get(Skill.Cooking))
        assertTrue(player.containsMessage("You cook the red-eye."))
    }

    @Test
    fun `Cooking multiple cooks one every two ticks`() {
        roll(0)
        val fire = createObject("rand_fire_1", emptyTile.addY(1))
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_cave_potato", 5)

        player.itemOnObject(fire, 0)
        tick(2)
        player["skill_creation_amount"] = 4
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(1)
        assertEquals(1, player.inventory.count("baked_cave_potato"))
        tick(2)
        assertEquals(2, player.inventory.count("baked_cave_potato"))
        tick(10)
        assertEquals(4, player.inventory.count("baked_cave_potato"))
        assertEquals(1, player.inventory.count("raw_cave_potato"))
    }

    @Test
    fun `Cooking stops when the fire burns out`() {
        roll(0)
        val fire = createObject("rand_fire_1", emptyTile.addY(1))
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_cave_potato", 5)

        player.itemOnObject(fire, 0)
        tick(2)
        player["skill_creation_amount"] = 5
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(1)
        GameObjects.remove(fire)
        tick(4)

        assertEquals(1, player.inventory.count("baked_cave_potato"))
        assertTrue(player.containsMessage("You do not have a fire in which to cook this."))
    }

    @ParameterizedTest
    @CsvSource(
        "tangle_gum_branches, 1, 1, 25.0, 194",
        "grave_creeper_branches, 90, 10, 258.1, 594",
    )
    fun `Lighting branches makes a fire without ashes`(branches: String, level: Int, tier: Int, xp: Double, life: Int) {
        roll(0)
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, level)
        player.inventory.add("tinderbox_dungeoneering")
        player.inventory.add(branches)

        player.itemOnItem(0, 1)
        tick(5)

        assertNotNull(GameObjects.findOrNull(emptyTile, "rand_fire_$tier"))
        assertEquals(xp, player.experience.get(Skill.Firemaking))
        assertTrue(player.containsMessage("${branches.replace('_', ' ')} begin to burn."))
        assertFalse(player.tile == emptyTile)

        tick(life - 5)
        assertNotNull(GameObjects.findOrNull(emptyTile, "rand_fire_$tier"))
        tick(6)
        assertNull(GameObjects.getLayer(emptyTile, ObjectLayer.GROUND))
        assertTrue(FloorItems.at(emptyTile).isEmpty())
    }

    @ParameterizedTest
    @ValueSource(strings = ["frozen", "abandoned", "furnished", "occult", "warped"])
    fun `Ranges are filled, lit and burn out`(theme: String) {
        roll(0)
        val tile = emptyTile.addY(1)
        val empty = createObject("rand_range_empty_$theme", tile)
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 20)
        player.inventory.add("tinderbox_dungeoneering")
        player.inventory.add("blood_spindle_branches", 2)

        player.itemOnObject(empty, 1)
        tick(4)
        assertEquals("rand_range_logs_3_$theme", ground(tile)?.id)
        assertEquals(1, player.inventory.count("blood_spindle_branches"))

        player.itemOnObject(ground(tile)!!, 0)
        tick(3)
        assertEquals("rand_range_lit_3_$theme", ground(tile)?.id)
        assertEquals(65.6, player.experience.get(Skill.Firemaking))

        tick(274 + 80 - 4)
        assertEquals("rand_range_lit_3_$theme", ground(tile)?.id)
        tick(6)
        assertEquals("rand_range_empty_$theme", ground(tile)?.id)
    }

    private fun ground(tile: Tile): GameObject? = GameObjects.getLayer(tile, ObjectLayer.GROUND)

    private fun roll(value: Int) {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = value.coerceAtMost(until - 1)
        })
    }

    private fun fisher(level: Int = 1, feathers: Int = 20): Player {
        val player = createPlayer(emptyTile)
        player["dungeon"] = DungeonMap(1, 1, Tile(0, 0), arrayOfNulls(1), "frozen", 1)
        player.levels.set(Skill.Fishing, level)
        player.inventory.add("fly_fishing_rod_dungeoneering")
        if (feathers > 0) {
            player.inventory.add("feather_dungeoneering", feathers)
        }
        return player
    }
}
