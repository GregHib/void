package content.minigame.skullball

import WorldTest
import containsMessage
import dialogueOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

internal class SkullballTest : WorldTest() {

    @Test
    fun `Boss starts a game`() {
        val player = player()
        val boss = createNPC("skullball_boss", Tile(3549, 9867))

        player.npcOption(boss, "Talk-To")
        tick(3)
        player.dialogueOption(1)
        player.skipDialogues()
        tick(6)

        val ball = player.ball()!!
        assertTrue(ball.tile.y in 9863..9864)
        assertTrue(ball.tile.x in setOf(3552, 3554, 3555, 3557))
    }

    @Test
    fun `Boss needs a ring and level 25`() {
        val boss = createNPC("skullball_boss", Tile(3549, 9867))
        val human = player("human", ring = false)
        human.npcOption(boss, "Talk-To")
        tick(3)
        human.skipDialogues()
        assertNull(human.dialogue)

        val novice = player("novice")
        novice.levels.set(Skill.Agility, 24)
        novice.npcOption(boss, "Talk-To")
        tick(3)
        novice.dialogueOption(1)
        tick()
        assertNull(novice.ball())
    }

    @Test
    fun `Balls come out of each hole in turn`() {
        val player = player()
        val holes = List(5) {
            Skullball.start(player)
            tick(6)
            player.ball()!!.tile.x
        }
        assertEquals(setOf(3552, 3554, 3555, 3557), holes.take(4).toSet())
        assertEquals(holes[0], holes[4])
        assertEquals(1, NPCs.count { it.id == "skullball" })
    }

    // https://runescape.wiki/w/Werewolf_Skullball?oldid=37187670
    @TestFactory
    fun `Ball bounces off walls`() = listOf(
        "Tap" to listOf(1),
        "Kick" to listOf(3, 2, 2, 1),
        "Shoot" to listOf(5, 5, 4, 4, 3, 3, 2, 2, 1),
    ).flatMap { (option, results) ->
        results.mapIndexed { index, expected ->
            val distance = index + 1
            dynamicTest("$option from $distance ends $expected away") {
                val player = player("$option$distance")
                // Against the goal post at 3568, 9865
                val ball = player.place(Tile(3568 - distance, 9865), Direction.EAST)
                player.npcOption(ball, option)
                tick(12)
                assertEquals(Tile(3568 - expected, 9865), ball.tile)
                Skullball.stop(player)
                tick()
            }
        }
    }

    @Test
    fun `Ball rolls one tile a tick`() {
        val player = player()
        val ball = player.place(Tile(3562, 9862), Direction.WEST)
        player.npcOption(ball, "Shoot")
        tickIf { ball.tile.x == 3562 }
        assertEquals(3561, ball.tile.x)
        tick(3)
        assertEquals(3558, ball.tile.x)
    }

    @Test
    fun `Goals only count in order and forwards`() {
        val player = player()
        var ball = player.place(Tile(3555, 9871), Direction.SOUTH)
        player.npcOption(ball, "Kick")
        tick(6)
        assertEquals(Tile(3555, 9867), ball.tile)
        assertEquals(0, player["skullball_goal", 0])

        ball = player.place(Tile(3556, 9882), Direction.NORTH)
        player.npcOption(ball, "Kick")
        tick(6)
        assertEquals(0, player["skullball_goal", 0])

        ball = player.place(Tile(3555, 9869), Direction.NORTH)
        player.npcOption(ball, "Kick")
        tick(6)
        assertEquals(Tile(3555, 9873), ball.tile)
        assertEquals(1, player["skullball_goal", 0])
    }

    @Test
    fun `Every goal can be scored`() {
        val player = player()
        Skullball.start(player)
        val goals = listOf(
            Tile(3555, 9870) to Direction.NORTH,
            Tile(3556, 9883) to Direction.NORTH,
            Tile(3558, 9891) to Direction.NORTH,
            Tile(3557, 9900) to Direction.NORTH,
            Tile(3558, 9906) to Direction.NORTH,
            Tile(3563, 9911) to Direction.EAST,
            Tile(3575, 9905) to Direction.SOUTH,
            Tile(3574, 9888) to Direction.SOUTH,
            Tile(3575, 9878) to Direction.SOUTH,
            Tile(3568, 9864) to Direction.WEST,
        )
        for ((index, goal) in goals.withIndex()) {
            val (tile, direction) = goal
            val ball = player.place(tile.minus(direction.delta), direction)
            player.npcOption(ball, "Kick")
            tick(6)
            assertEquals(index + 1, player["skullball_goal", 0]) { "Goal ${index + 1}" }
        }
        val ball = player.place(Tile(3563, 9864), Direction.NORTH)
        player.npcOption(ball, "Shoot")
        tick(5)
        assertNull(player.ball())
        assertTrue(player.containsMessage("Well done - you've finished the skullball course!!!"))
        assertTrue(player.hasOpen("skullball_score"))
        assertEquals(750.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `The last hole is a wall until the goals are done`() {
        val player = player()
        val ball = player.place(Tile(3563, 9865), Direction.NORTH)
        player["skullball_goal"] = 9
        player.npcOption(ball, "Tap")
        tick(4)
        assertNotNull(player.ball())
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @TestFactory
    fun `Experience drops after four minutes`() = listOf(400 to 750.0, 564 to 477.0, 5000 to 0.0).map { (ticks, experience) ->
        dynamicTest("$ticks ticks") {
            val player = player("timer$ticks")
            val ball = player.place(Tile(3563, 9865), Direction.NORTH)
            player["skullball_goal"] = 10
            player.npcOption(ball, "Tap")
            // Scores on whichever tick the ball reaches the hole
            var limit = 10
            while (player.ball() != null && limit-- > 0) {
                player["skullball_start"] = GameLoop.tick + 1 - ticks
                tick()
            }
            assertNull(player.ball())
            assertEquals(experience, player.experience.get(Skill.Agility))
        }
    }

    @Test
    fun `Other players can't kick the ball`() {
        val player = player()
        val other = player("other")
        val ball = player.place(Tile(3562, 9862), Direction.WEST)
        other.tele(Tile(3563, 9862))
        tick()
        other.npcOption(ball, "Shoot")
        tick(4)
        assertEquals(Tile(3562, 9862), ball.tile)
    }

    @Test
    fun `Ball goes after eight minutes`() {
        val player = player()
        Skullball.start(player)
        tick(795)
        assertNotNull(player.ball())
        tick(10)
        assertNull(player.ball())
        assertFalse(NPCs.any { it.id == "skullball" })
    }

    @Test
    fun `Ball goes when the player leaves or logs out`() {
        val player = player()
        Skullball.start(player)
        tick(2)
        player.tele(Tile(3200, 3200))
        tick(2)
        assertNull(player.ball())
        assertFalse(NPCs.any { it.id == "skullball" })
    }

    @Test
    fun `Giving up takes the ball away`() {
        val player = player()
        val boss = createNPC("skullball_boss", Tile(3549, 9867))
        Skullball.start(player)
        tick(2)
        player.npcOption(boss, "Talk-To")
        tick(3)
        player.dialogueOption(3)
        player.skipDialogues()
        tick(2)
        assertNull(player.ball())
    }

    private fun player(name: String = "player", ring: Boolean = true): Player {
        val player = createPlayer(Tile(3543, 3463), name)
        if (ring) {
            player.equipment.set(EquipSlot.Ring.index, "ring_of_charos")
        }
        player.levels.set(Skill.Agility, 25)
        player.tele(Tile(3549, 9866))
        tick()
        return player
    }

    private fun Player.ball(): NPC? = this["skullball"]

    /**
     * Puts the player's ball on [tile] with the player ready to kick it towards [direction]
     */
    private fun Player.place(tile: Tile, direction: Direction): NPC {
        if (ball() == null) {
            Skullball.start(this)
        }
        tick(6)
        val ball = ball()!!
        ball.tele(tile)
        tele(tile.minus(direction.delta))
        tick()
        return ball
    }
}
