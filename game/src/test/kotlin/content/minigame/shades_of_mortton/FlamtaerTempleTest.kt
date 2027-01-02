package content.minigame.shades_of_mortton

import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FlamtaerTempleTest : WorldTest() {

    private val altar = Tile(3506, 3316)
    private val walls = (-2..2).flatMap { x -> (-2..2).map { y -> altar.add(x, y) } }.filter { it.distanceTo(altar) == 2 && it != altar.addY(-2) }

    private fun builder(tile: Tile = Tile(3503, 3316)): Player {
        val player = createPlayer(tile)
        player["shades_of_mortton"] = "completed"
        player.levels.set(Skill.Crafting, 99)
        player.levels.set(Skill.Firemaking, 99)
        return player
    }

    private fun temple(progress: Int = 0): NPC = createNPC("flamtaer_temple", altar) { npc ->
        for (wall in walls) {
            npc["flamtaer_wall_${wall.id}"] = progress
        }
    }

    private fun wall(tile: Tile = Tile(3504, 3316)) = GameObjects.find(tile) { it.id.startsWith("flamtaer_") }

    private fun altar(id: String): GameObject = GameObjects.add(id, altar)

    @Test
    fun `Every wall in the map is known`() {
        assertEquals(15, walls.size)
        for (tile in walls) {
            assertTrue(wall(tile).id.endsWith("_0"), "$tile")
        }
    }

    @Test
    fun `Repairing turns materials into resources and builds up the wall`() {
        val temple = temple()
        val player = builder()
        player.inventory.add("flamtaer_hammer")
        player.inventory.add("timber_beam")
        player.inventory.add("limestone_brick")
        player.inventory.add("swamp_paste", 7)

        player.objectOption(wall(), "Repair")
        tickIf(400) { player["flamtaer_resources", -1] != 0 }
        tick(3)

        assertEquals(0, player.inventory.count("timber_beam"))
        assertEquals(0, player.inventory.count("limestone_brick"))
        assertEquals(2, player.inventory.count("swamp_paste"))
        assertEquals(100, temple["flamtaer_wall_${wall().tile.id}", 0])
        assertEquals("flamtaer_wall_10", wall().id)
        assertEquals("flamtaer_corner_0", wall(Tile(3504, 3314)).id)
        assertEquals(6, player["flamtaer_repair_state", 0])
        assertTrue(player["flamtaer_sanctity", 0] in 230..255)
        assertEquals(15 * 25.0, player.experience.get(Skill.Crafting))
        assertTrue(player.containsMessage("enough resources"))
    }

    @Test
    fun `Planks can be used and resources are capped`() {
        temple()
        val player = builder()
        player["flamtaer_resources"] = 93
        player.inventory.add("hammer")
        player.inventory.add("plank", 3)
        player.inventory.add("limestone_brick", 3)
        player.inventory.add("swamp_paste", 15)

        player.objectOption(wall(), "Repair")
        tick(2)

        assertEquals(103, player["flamtaer_resources", 0])
        assertEquals(1, player.inventory.count("plank"))
    }

    @Test
    fun `Moving away stops repairs`() {
        temple()
        val player = builder()
        player["flamtaer_resources"] = 50
        player.inventory.add("flamtaer_hammer")
        player.objectOption(wall(), "Repair")
        tick(2)

        player.tele(3500, 3310)
        tick(5)
        val sanctity = player["flamtaer_sanctity", 0]
        tick(20)

        assertEquals(sanctity, player["flamtaer_sanctity", 0])
    }

    @Test
    fun `Can't repair without a hammer`() {
        temple()
        val player = builder()
        player["flamtaer_resources"] = 50

        player.objectOption(wall(), "Repair")
        tick(8)

        assertEquals(50, player["flamtaer_resources", 0])
        assertTrue(player.containsMessage("need a hammer"))
    }

    @Test
    fun `Can't repair before completing the quest`() {
        temple()
        val player = builder()
        player["shades_of_mortton"] = "unstarted"
        player["flamtaer_resources"] = 50
        player.inventory.add("hammer")

        player.objectOption(wall(), "Repair")
        tick(8)

        assertEquals(50, player["flamtaer_resources", 0])
    }

    @Test
    fun `Fully repairing the temple reveals the altar`() {
        val temple = temple(progress = 100)
        temple["flamtaer_wall_${wall().tile.id}"] = 98
        val player = builder()
        player["flamtaer_resources"] = 50
        player.inventory.add("flamtaer_hammer")

        assertNotNull(GameObjects.findOrNull(altar, "flamtaer_altar_broken"))
        player.objectOption(wall(), "Repair")
        tickIf { GameObjects.findOrNull(altar, "flamtaer_altar") == null }

        assertEquals(100, player["flamtaer_repair_state", 0])
    }

    @Test
    fun `Shades knock down walls until the altar breaks`() {
        val temple = temple(progress = 100)
        altar("flamtaer_altar_lit")
        val shade = createNPC("loar_shadow", Tile(3503, 3316))

        tickIf(600) { GameObjects.findOrNull(altar, "flamtaer_altar_broken") == null }

        assertTrue(walls.sumOf { temple["flamtaer_wall_${it.id}", 0] } < 1485)
        assertEquals("loar_shade", shade.transformId)
    }

    @Test
    fun `Shades leave rubble alone`() {
        val temple = temple()
        val shade = createNPC("loar_shadow", Tile(3503, 3316))

        tick(20)

        assertEquals(0, walls.sumOf { temple["flamtaer_wall_${it.id}", 0] })
        assertEquals("loar_shadow", shade.transformId)
    }

    @Test
    fun `Killing a shade at the temple gives sanctity`() {
        val player = builder(Tile(3500, 3316))
        val shade = createNPC("loar_shadow", Tile(3501, 3316))
        shade["damage_dealers"] = mutableMapOf(player to 380)

        shade.levels.drain(Skill.Constitution, 380)
        tick(3)

        assertEquals(20, player["flamtaer_sanctity", 0])
        assertEquals(2, player["flamtaer_sanctity_percent", 0])
    }

    @Test
    fun `Familiar kills give their owner sanctity`() {
        val player = builder(Tile(3500, 3316))
        val shade = createNPC("loar_shadow", Tile(3501, 3316))
        val familiar = createNPC("spirit_wolf_familiar", Tile(3500, 3317))
        familiar.ownerIndex = player.index
        shade["damage_dealers"] = mutableMapOf(familiar to 380)

        shade.levels.drain(Skill.Constitution, 380)
        tick(3)

        assertEquals(20, player["flamtaer_sanctity", 0])
    }

    @Test
    fun `Sanctity drains over time`() {
        val player = builder()
        player["flamtaer_sanctity"] = 15

        tick(67)
        assertEquals(5, player["flamtaer_sanctity", 0])
        tick(67)
        assertEquals(0, player["flamtaer_sanctity", 0])
    }

    @Test
    fun `Lighting the altar needs sanctity`() {
        val player = builder(Tile(3506, 3315))
        val target = altar("flamtaer_altar")
        player.inventory.add("tinderbox")
        player["flamtaer_sanctity"] = 99

        player.objectOption(target, "Light")
        tick(4)
        assertNotNull(GameObjects.findOrNull(altar, "flamtaer_altar"))

        player["flamtaer_sanctity"] = 100
        player.objectOption(target, "Light")
        tick(4)
        assertNotNull(GameObjects.findOrNull(altar, "flamtaer_altar_lit"))
        assertEquals(100.0, player.experience.get(Skill.Firemaking))
        assertEquals(100, player["flamtaer_sanctity", 0])
    }

    @ParameterizedTest
    @CsvSource(
        "olive_oil_4, sacred_oil_4, 100, 64",
        "olive_oil_3, sacred_oil_3, 100, 73",
        "olive_oil_1, sacred_oil_1, 100, 91",
        "olive_oil_4, olive_oil_4, 99, 99",
        "serum_207_3, serum_208_3, 200, 0",
        "serum_207_3, serum_207_3, 199, 199",
    )
    fun `Blessing uses up sanctity`(item: String, expected: String, sanctity: Int, remaining: Int) {
        val player = builder(Tile(3506, 3315))
        val target = altar("flamtaer_altar_lit")
        player.inventory.add(item)
        player["flamtaer_sanctity"] = sanctity

        player.itemOnObject(target, 0)
        tick(2)

        assertEquals(expected, player.inventory[0].id)
        assertEquals(remaining, player["flamtaer_sanctity", 0])
    }

    @Test
    fun `Fire burns out`() {
        setRandom(Random(1))
        temple(progress = 100)
        altar("flamtaer_altar_lit")

        tickIf(2000) { GameObjects.findOrNull(altar, "flamtaer_altar") == null }
    }
}
