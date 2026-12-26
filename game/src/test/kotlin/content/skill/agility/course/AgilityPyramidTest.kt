package content.skill.agility.course

import FakeRandom
import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.rsmod.game.pathfinder.flag.CollisionFlag
import skipDialogues
import walk
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

internal class AgilityPyramidTest : WorldTest() {

    private data class Obstacle(
        val name: String,
        val option: String,
        val id: String,
        val target: Tile,
        val start: Tile,
        val end: Tile,
        val experience: Double,
        val damage: Int,
        val fall: Tile,
    )

    private val obstacles = listOf(
        Obstacle("Low wall 1", "Climb-over", "agility_pyramid_low_wall", Tile(3354, 2849, 1), Tile(3354, 2848, 1), Tile(3354, 2850, 1), 8.0, 40, Tile(3354, 2848, 1)),
        Obstacle("Ledge 1", "Cross", "agility_pyramid_ledge", Tile(3364, 2851, 1), Tile(3363, 2851, 1), Tile(3368, 2851, 1), 52.0, 100, Tile(3365, 2853, 0)),
        Obstacle("Plank 1", "Cross", "agility_pyramid_plank_start", Tile(3375, 2845, 1), Tile(3375, 2846, 1), Tile(3375, 2840, 1), 56.4, 100, Tile(3377, 2843, 0)),
        Obstacle("Handholds 1", "Cross", "agility_pyramid_gap_start_south", Tile(3370, 2831, 1), Tile(3372, 2832, 1), Tile(3367, 2832, 1), 56.4, 80, Tile(3370, 2830, 0)),
        Obstacle("Ledge 2", "Cross", "agility_pyramid_ledge_start_south", Tile(3362, 2831, 1), Tile(3364, 2831, 1), Tile(3359, 2832, 1), 52.0, 100, Tile(3362, 2830, 0)),
        Obstacle("Handholds 2", "Cross", "agility_pyramid_gap_start_wall", Tile(3357, 2836, 2), Tile(3357, 2835, 2), Tile(3357, 2841, 2), 56.4, 80, Tile(3355, 2838, 1)),
        Obstacle("Gap 1", "Jump", "agility_pyramid_jump_gap", Tile(3356, 2847, 2), Tile(3357, 2846, 2), Tile(3357, 2849, 2), 22.0, 80, Tile(3355, 2847, 1)),
        Obstacle("Handholds 3", "Cross", "agility_pyramid_gap_start", Tile(3360, 2849, 2), Tile(3359, 2850, 2), Tile(3364, 2849, 2), 56.4, 80, Tile(3361, 2851, 1)),
        Obstacle("Ledge 3", "Cross", "agility_pyramid_ledge", Tile(3372, 2839, 2), Tile(3372, 2841, 2), Tile(3372, 2836, 2), 52.0, 100, Tile(3374, 2839, 1)),
        Obstacle("Low wall 2", "Climb-over", "agility_pyramid_low_wall", Tile(3370, 2833, 2), Tile(3371, 2833, 2), Tile(3369, 2833, 2), 8.0, 40, Tile(3371, 2833, 2)),
        Obstacle("Gap 2", "Jump", "agility_pyramid_jump_gap", Tile(3364, 2833, 2), Tile(3366, 2834, 2), Tile(3363, 2834, 2), 22.0, 80, Tile(3365, 2832, 1)),
        Obstacle("Low wall 3", "Climb-over", "agility_pyramid_low_wall", Tile(3358, 2839, 3), Tile(3359, 2838, 3), Tile(3359, 2840, 3), 8.0, 40, Tile(3359, 2838, 3)),
        Obstacle("Ledge 4", "Cross", "agility_pyramid_ledge_start_west", Tile(3358, 2843, 3), Tile(3359, 2842, 3), Tile(3359, 2847, 3), 52.0, 100, Tile(3357, 2844, 2)),
        Obstacle("Gap 3", "Jump", "agility_pyramid_jump_gap", Tile(3370, 2841, 3), Tile(3370, 2843, 3), Tile(3370, 2840, 3), 22.0, 80, Tile(3372, 2842, 2)),
        Obstacle("Plank 2", "Cross", "agility_pyramid_plank_start", Tile(3370, 2835, 3), Tile(3370, 2835, 3), Tile(3365, 2835, 3), 56.4, 100, Tile(3368, 2833, 2)),
        Obstacle("Gap 4", "Jump", "agility_pyramid_jump_gap", Tile(3040, 4697, 2), Tile(3040, 4696, 2), Tile(3040, 4699, 2), 22.0, 80, Tile(3358, 2841, 3)),
        Obstacle("Low wall 4", "Climb-over", "agility_pyramid_low_wall", Tile(3042, 4701, 2), Tile(3041, 4701, 2), Tile(3043, 4701, 2), 8.0, 40, Tile(3041, 4701, 2)),
        Obstacle("Gap 5", "Jump", "agility_pyramid_jump_gap", Tile(3048, 4695, 2), Tile(3049, 4697, 2), Tile(3049, 4694, 2), 22.0, 80, Tile(3371, 2840, 3)),
        Obstacle("Low wall 5", "Climb-over", "agility_pyramid_low_wall", Tile(3047, 4693, 2), Tile(3048, 4694, 2), Tile(3046, 4694, 2), 8.0, 40, Tile(3048, 4694, 2)),
        Obstacle("Gap 6", "Jump", "agility_pyramid_jump_gap", Tile(3046, 4697, 3), Tile(3046, 4699, 3), Tile(3046, 4696, 3), 22.0, 80, Tile(3048, 4698, 2)),
    )

    private data class Block(val start: Tile, val end: Tile, val fall: Tile, val backwards: Tile, val backwardsFall: Tile)

    /** Walking onto a rolling block from [Block.start], and from the far side, lands on */
    private val blocks = listOf(
        Block(Tile(3354, 2840, 1), Tile(3354, 2843, 1), Tile(3352, 2841, 0), Tile(3354, 2843, 1), Tile(3352, 2842, 0)),
        Block(Tile(3367, 2850, 2), Tile(3370, 2850, 2), Tile(3368, 2852, 1), Tile(3370, 2850, 2), Tile(3369, 2852, 1)),
        Block(Tile(3375, 2837, 1), Tile(3375, 2834, 1), Tile(3377, 2836, 0), Tile(3375, 2834, 1), Tile(3377, 2835, 0)),
        Block(Tile(3049, 4701, 2), Tile(3049, 4698, 2), Tile(3371, 2844, 3), Tile(3049, 4698, 2), Tile(3371, 2843, 3)),
        Block(Tile(3043, 4700, 3), Tile(3046, 4700, 3), Tile(3044, 4702, 2), Tile(3046, 4700, 3), Tile(3045, 4702, 2)),
    )

    @BeforeEach
    fun succeed() = random(success = true)

    private fun random(success: Boolean) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = if (success) 0 else until
    })

    private fun climber(tile: Tile): Player {
        val player = createPlayer(tile)
        player.levels.set(Skill.Agility, 30)
        player.experience.set(Skill.Constitution, 14_000_000.0)
        player.levels.set(Skill.Constitution, 990)
        return player
    }

    private fun Player.use(option: String, id: String, tile: Tile, ticks: Int = 14) {
        objectOption(GameObjects.find(tile, id), option)
        tick(ticks)
    }

    private fun assertFell(player: Player, tile: Tile, damage: Int) {
        assertEquals(tile, player.tile)
        assertEquals(990 - damage, player.levels.get(Skill.Constitution))
        assertEquals(0.0, player.experience.get(Skill.Agility))
        assertTrue(Direction.cardinal.any { !player.blocked(it) }, "Stuck at $tile")
        assertFalse(Collisions.check(tile, CollisionFlag.FLOOR or CollisionFlag.OBJECT), "Landed inside an object at $tile")
    }

    @TestFactory
    fun `Cross obstacles`() = obstacles.map {
        dynamicTest(it.name) {
            random(success = true)
            val player = climber(it.start)

            player.use(it.option, it.id, it.target)

            assertEquals(it.end, player.tile)
            assertEquals(it.experience, player.experience.get(Skill.Agility))
            assertEquals(990, player.levels.get(Skill.Constitution))
        }
    }

    @TestFactory
    fun `Fail obstacles`() = obstacles.map {
        dynamicTest(it.name) {
            random(success = false)
            val player = climber(it.start)

            player.use(it.option, it.id, it.target)

            assertFell(player, it.fall, it.damage)
        }
    }

    @Test
    fun `Obstacles are never failed at level 75`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val gap = obstacles.first { it.name == "Gap 1" }
        val player = climber(gap.start)
        player.levels.set(Skill.Agility, 75)

        player.use(gap.option, gap.id, gap.target)

        assertEquals(gap.end, player.tile)
    }

    @Test
    fun `Cross back over a ledge without experience`() {
        val player = climber(Tile(3368, 2851, 1))

        player.use("Cross", "agility_pyramid_ledge", Tile(3366, 2851, 1))

        assertEquals(Tile(3363, 2851, 1), player.tile)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Cross back over handholds`() {
        val player = climber(Tile(3364, 2849, 2))

        player.use("Cross", "agility_pyramid_gap_end_wall", Tile(3364, 2849, 2))

        assertEquals(Tile(3359, 2849, 2), player.tile)
    }

    @TestFactory
    fun `Rolling blocks`() = blocks.flatMapIndexed { index, block ->
        val tilt = "agility_pyramid_tilt_${index + 1}"
        listOf(
            dynamicTest("Cross block ${index + 1}") {
                random(success = true)
                val player = climber(block.start)
                player.walk(block.end)
                tick(2)
                assertTrue(player[tilt, false])
                tick(5)
                assertEquals(block.end, player.tile)
                assertEquals(12.0, player.experience.get(Skill.Agility))
                assertFalse(player[tilt, false])
            },
            dynamicTest("Fail block ${index + 1}") {
                random(success = false)
                val player = climber(block.start)
                player.walk(block.end)
                tick(6)
                assertFell(player, block.fall, 60)
                assertFalse(player[tilt, false])
            },
            dynamicTest("Cross block ${index + 1} backwards") {
                random(success = true)
                val player = climber(block.backwards)
                player.walk(block.start)
                tick(6)
                assertFell(player, block.backwardsFall, 10)
            },
        )
    }

    @TestFactory
    fun `Pushing blocks`() = listOf(
        Triple("agility_pyramid_block", Tile(3366, 2845, 3), Tile(3366, 2847, 3) to Tile(3366, 2849, 2)),
        Triple("agility_pyramid_block_2", Tile(3372, 2847, 1), Tile(3375, 2848, 1) to Tile(3376, 2848, 0)),
    ).map { (id, spawn, tiles) ->
        val (walkway, below) = tiles
        dynamicTest(id) {
            random(success = true)
            val npc = createNPC(id, spawn)
            val player = climber(walkway)
            player.levels.set(Skill.Agility, 99)
            tickIf { npc.tile == spawn }
            // Won't walk into the block while it's out
            val waiting = climber(walkway.add(if (id.endsWith("2")) Direction.NORTH else Direction.WEST))
            tick(5)
            assertEquals(below, player.tile)
            assertEquals(910, player.levels.get(Skill.Constitution))
            assertEquals(spawn, npc.tile)
            assertEquals(walkway.level, waiting.tile.level)
        }
    }

    @Test
    fun `Pushing block doesn't follow a player teleporting away`() {
        val spawn = Tile(3372, 2847, 1)
        val npc = createNPC("agility_pyramid_block_2", spawn)
        val player = climber(Tile(3375, 2848, 1))
        // Rests for long enough to come out part way through the teleport
        tick(6)
        assertEquals(spawn, npc.tile)
        Teleport.teleport(player, Tile(3213, 3424), "modern")
        tickIf { npc.tile == spawn }
        assertEquals(Tile(3375, 2848, 1), player.tile)
        tick(12)

        assertEquals(Tile(3213, 3424), player.tile)
        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Can't walk off a rolling block while falling`() {
        random(success = false)
        val player = climber(Tile(3043, 4699, 3))
        player.walk(Tile(3044, 4699, 3))
        tickIf { player.tile != Tile(3044, 4699, 3) }
        player.walk(Tile(3042, 4697, 3))
        tick(6)

        assertFell(player, Tile(3044, 4701, 2), 60)
    }

    @Test
    fun `Fall from the summit starts next to where it lands`() {
        random(success = false)
        val gap = obstacles.first { it.name == "Gap 4" }
        val player = climber(gap.start)
        player.objectOption(GameObjects.find(gap.target, gap.id), gap.option)
        tickIf { player.tile != gap.fall }

        assertEquals(2, player.visuals.exactMovement.startX)
        assertEquals(0, player.visuals.exactMovement.startY)
    }

    @Test
    fun `Wait for a pushing block to move out of the way`() {
        val spawn = Tile(3372, 2847, 1)
        val npc = createNPC("agility_pyramid_block_2", spawn)
        val player = climber(Tile(3375, 2850, 1))
        tickIf { npc.tile == spawn }

        player.walk(Tile(3375, 2846, 1))
        tick(1)
        assertTrue(player.tile.y >= 2849)
        assertTrue(player.mode != EmptyMode)
        tick(6)

        assertEquals(Tile(3375, 2846, 1), player.tile)
        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Pyramid level swaps scenery for blocks`() {
        val player = climber(Tile(3354, 2830))
        assertEquals(0, player["agility_pyramid_level", 0])

        player.use("Climb-up", "agility_pyramid_stairs_up", Tile(3354, 2831))
        assertEquals(Tile(3354, 2833, 1), player.tile)
        assertEquals(1, player["agility_pyramid_level", 0])

        player.use("Climb-down", "agility_pyramid_stairs_down", Tile(3354, 2831, 1))
        assertEquals(Tile(3354, 2830), player.tile)
        assertEquals(0, player["agility_pyramid_level", 0])
    }

    @Test
    fun `Climb stairs to the top and back`() {
        val player = climber(Tile(3355, 2830))
        val stairs = listOf(
            Tile(3354, 2831) to Tile(3355, 2833, 1),
            Tile(3356, 2833, 1) to Tile(3357, 2835, 2),
            Tile(3358, 2835, 2) to Tile(3359, 2837, 3),
            Tile(3360, 2837, 3) to Tile(3041, 4695, 2),
            Tile(3042, 4695, 2) to Tile(3043, 4697, 3),
        )
        for ((base, top) in stairs) {
            val start = base.add(1, -1)
            player.tele(start)
            player.use("Climb-up", "agility_pyramid_stairs_up", base)
            assertEquals(top, player.tile)
            assertTrue(player.timers.contains("desert_heat"))

            player.use("Climb-down", "agility_pyramid_stairs_down", top.add(-1, -2))
            assertEquals(start, player.tile)
        }
    }

    @Test
    fun `Only one top can be taken each lap`() {
        val player = climber(Tile(3043, 4697, 3))

        player.use("Climb", "agility_pyramid_top_rocks", Tile(3043, 4697, 3))
        player.skipDialogues()
        player.use("Climb", "agility_pyramid_top_rocks", Tile(3043, 4697, 3))

        assertEquals(1, player.inventory.count("pyramid_top"))
        assertTrue(player["agility_pyramid_top_taken", false])

        player.tele(Tile(3045, 4695, 3))
        player.use("Enter", "agility_pyramid_doorway", Tile(3045, 4696, 3))

        assertEquals(Tile(3364, 2830), player.tile)
        assertEquals(300.0, player.experience.get(Skill.Agility))
        assertFalse(player["agility_pyramid_top_taken", false])
    }

    @Test
    fun `Complete a lap`() {
        createNPC("agility_pyramid_block", Tile(3366, 2845, 3))
        createNPC("agility_pyramid_block_2", Tile(3372, 2847, 1))
        val player = climber(Tile(3348, 2828))
        player.levels.set(Skill.Agility, 99)

        fun cross(name: String) {
            val obstacle = obstacles.first { it.name == name }
            player.objectOption(GameObjects.find(obstacle.target, obstacle.id), obstacle.option)
            tick(35)
        }
        fun stairs(tile: Tile) {
            player.objectOption(GameObjects.find(tile, "agility_pyramid_stairs_up"), "Climb-up")
            tick(20)
        }
        fun walk(tile: Tile) {
            player.walk(tile)
            tick(25)
            assertEquals(tile, player.tile)
        }
        player.objectOption(GameObjects.find(Tile(3349, 2828), "agility_pyramid_inner_rocks"), "Climb")
        tick(10)
        stairs(Tile(3354, 2831))
        roll(player, blocks[0])
        cross("Low wall 1")
        cross("Ledge 1")
        // Wait for the pushing block to go in before walking past
        walk(Tile(3375, 2849, 1))
        passBlock("agility_pyramid_block_2", Tile(3372, 2847, 1))
        walk(Tile(3375, 2845, 1))
        cross("Plank 1")
        roll(player, blocks[2])
        cross("Handholds 1")
        cross("Ledge 2")
        stairs(Tile(3356, 2833, 1))
        cross("Handholds 2")
        cross("Gap 1")
        cross("Handholds 3")
        roll(player, blocks[1])
        cross("Ledge 3")
        cross("Low wall 2")
        cross("Gap 2")
        stairs(Tile(3358, 2835, 2))
        cross("Low wall 3")
        cross("Ledge 4")
        walk(Tile(3365, 2847, 3))
        passBlock("agility_pyramid_block", Tile(3366, 2845, 3))
        walk(Tile(3368, 2847, 3))
        cross("Gap 3")
        cross("Plank 2")
        stairs(Tile(3360, 2837, 3))
        cross("Gap 4")
        cross("Low wall 4")
        roll(player, blocks[3])
        cross("Gap 5")
        cross("Low wall 5")
        stairs(Tile(3042, 4695, 2))
        player.use("Climb", "agility_pyramid_top_rocks", Tile(3043, 4697, 3))
        player.skipDialogues()
        roll(player, blocks[4])
        cross("Gap 6")
        player.use("Enter", "agility_pyramid_doorway", Tile(3045, 4696, 3))

        assertEquals(Tile(3364, 2830), player.tile)
        assertEquals(1, player.inventory.count("pyramid_top"))
        // 1014 on the wiki, which counts one low wall less than there are
        assertEquals(1022.0, player.experience.get(Skill.Agility), 0.01)
    }

    private fun roll(player: Player, block: Block) {
        player.walk(block.end)
        tick(25)
        assertTrue(player.tile.distanceTo(block.end) <= 1, "${player.tile} ${block.end}")
    }

    private fun passBlock(id: String, spawn: Tile) {
        tickIf { NPCs.at(spawn).any { it.id == id } }
        tickIf { NPCs.at(spawn).none { it.id == id } }
    }

    @Test
    fun `Leaving without the top gives no bonus`() {
        val player = climber(Tile(3044, 4695, 3))

        player.use("Enter", "agility_pyramid_doorway_mirrored", Tile(3044, 4696, 3))

        assertEquals(Tile(3364, 2830), player.tile)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Climbing down the rocks needs level 30`() {
        val player = climber(Tile(3334, 2827))
        player.levels.set(Skill.Agility, 29)
        player.use("Climb", "agility_pyramid_outer_rocks", Tile(3335, 2827))
        assertEquals(Tile(3334, 2827), player.tile)

        player.levels.set(Skill.Agility, 30)
        player.use("Climb", "agility_pyramid_outer_rocks", Tile(3335, 2827))
        assertEquals(Tile(3338, 2827), player.tile)

        player.use("Climb", "agility_pyramid_inner_rocks", Tile(3349, 2827), ticks = 20)
        assertEquals(Tile(3352, 2827), player.tile)

        player.levels.set(Skill.Agility, 1)
        player.use("Climb", "agility_pyramid_inner_rocks", Tile(3351, 2827))
        assertEquals(Tile(3348, 2827), player.tile)
    }
}
