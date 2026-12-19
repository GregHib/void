package content.minigame.stealing_creation

import WorldTest
import containsMessage
import content.entity.combat.hit.damage
import dialogueContinue
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

internal class StealingCreationTutorialTest : WorldTest() {

    @Test
    fun `The head mystic's training runs from the base back to the camp`() {
        val player = createPlayer(Tile(3134, 3632))
        val npc = StealingCreation.tutorial(player)
        val base = StealingCreation.plotTile(npc, 0)
        assertEquals(0, StealingCreation.plot(npc, player.tile))

        lesson(player, 1)
        // Only enough fragments for the lesson
        assertEquals(5, npc.get<IntArray>("stealing_creation_clay")!![StealingCreation.plot(npc, base.add(12, 20))])

        player.inventory.add("sacred_clay_class_1")
        lesson(player, 2)
        player.inventory.add("sacred_clay_class_1", 4)
        lesson(player, 3)
        player.close("stealing_creation_clay_status")

        player.tele(base.add(20, 21))
        lesson(player, 4)
        player.inventory.clear()
        player.inventory.add("hatchet_class_1")
        lesson(player, 5)
        // Made on the kiln's south side, further from the altar he appears at than an npc usually chases
        player.tele(base.add(20, 18))
        player.inventory.add("barrier_class_1", 4)
        lesson(player, 6)
        val enemy: NPC? = npc["stealing_creation_tutorial_enemy"]
        assertEquals("grindxplox", enemy?.id)
        // He comes after the player from the altar, round it rather than stopping against it
        val spawn = enemy!!.tile
        tickIf(20) { enemy.tile.distanceTo(player.tile) > 1 }
        assertTrue(enemy.tile.distanceTo(player.tile) <= 1) { "Stuck at ${enemy.tile} on the way from $spawn" }
        // And after the player as they run for home
        player.walkTo(base.add(17, 16))
        tickIf(20) { !(player.tile == base.add(17, 16) && enemy.tile.distanceTo(player.tile) <= 1) }

        player.tele(base.add(4, 4))
        lesson(player, 7)
        assertNull(npc.get<NPC>("stealing_creation_tutorial_enemy"))

        player.inventory.remove("barrier_class_1", 4)
        player["stealing_creation_deposited"] = 60
        lesson(player, 8)
        player.inventory.add("barrier_class_1")
        lesson(player, 9)
        player.inventory.add("barrier_class_1", 3)
        lesson(player, 10)
        // Nobody under level 20 could chop the lesson's tree otherwise
        tick()
        assertTrue(player.levels.get(Skill.Woodcutting) >= 20)
        player.inventory.add("sacred_clay_class_2")
        lesson(player, 11)
        npc.get<IntArray>("stealing_creation_barrier_hp")!![2 + 1 * StealingCreation.GRID] = 100
        lesson(player, 12)

        player["stealing_creation_fog"] = true
        lesson(player, 13)
        val thief: NPC = npc["stealing_creation_tutorial_enemy"]!!
        assertEquals("grindxplox_unarmed", thief.id)
        // He walks from the altar to the tree by himself
        val start = thief.tile
        tickIf(60) { !thief.tile.within(base.add(23, 13), 1) }
        assertTrue(thief.tile.within(base.add(23, 13), 1)) { "Stuck at ${thief.tile} on the way from $start" }
        lesson(player, 14)

        // Out of the fog diagonally from him, so there's a step to take before reaching his pocket
        player.tele(thief.tile.add(1, -1))
        tick()
        player.npcOption(thief, "Pickpocket")
        tickIf(10) { player.dialogue == null }
        assertTrue(player.inventory.contains("pickaxe_class_3"))
        assertTrue(player.containsMessage("You pick Grindxplox's pocket."))
        player.dialogueContinue()
        assertEquals(15, player["stealing_creation_tutorial", 0])

        player.tele(base.add(4, 4))
        tickIf(10) { player.dialogue == null }
        // Shown the example score screen back at the camp, the lesson waits for it to be closed
        tickIf(60) {
            if (player.dialogue != null) {
                player.dialogueContinue()
            }
            !player.interfaces.contains("stealing_creation_victory")
        }
        assertNull(StealingCreation.controller(player))
        assertEquals(3634, player.tile.y)
        player.close("stealing_creation_victory")
        tickIf(60) {
            if (player.dialogue != null) {
                player.dialogueContinue()
            }
            !player.containsMessage("You have completed the Stealing Creation tutorial.")
        }
        assertTrue(player.inventory.isEmpty())
        assertFalse(player.contains("stealing_creation_tutorial"))
        assertEquals(-1, npc.index)
    }

    @Test
    fun `Leaving the training early clears it away without a penalty`() {
        val player = createPlayer(Tile(3134, 3632))
        val npc = StealingCreation.tutorial(player)
        lesson(player, 1)
        player.inventory.add("hatchet_class_1")

        player.npcOption(npc, "Talk-to")
        tickIf(10) { player.dialogue == null }
        player.dialogueOption("line3")
        tickIf(20) {
            if (player.dialogue != null) {
                player.dialogueContinue()
            }
            StealingCreation.controller(player) != null
        }

        assertNull(StealingCreation.controller(player))
        assertTrue(player.inventory.isEmpty())
        assertFalse(player.hasClock("stealing_creation_deserter"))
        tick(2)
        assertEquals(-1, npc.index)
    }

    @Test
    fun `The head mystic objects to anything a lesson hasn't asked for`() {
        val player = createPlayer(Tile(3134, 3632))
        val npc = StealingCreation.tutorial(player)
        val base = StealingCreation.plotTile(npc, 0)
        lesson(player, 1)

        // Asked for fragments, the tree is left alone
        player.inventory.add("hatchet_class_1")
        player.levels.set(Skill.Woodcutting, 99)
        player.tele(base.add(17, 11))
        val tree = GameObjects.at(base.add(19, 11)).first { it.id.startsWith("stealing_creation_") }
        player.objectOption(tree, "Collect")
        tickIf(20) { player.dialogue == null }
        tick(8)
        assertFalse(player.inventory.contains("sacred_clay_class_2"))
        player.dialogueContinue()

        // The fragments are still there to be gathered
        val fragments = GameObjects.at(base.add(11, 19)).first { it.id.startsWith("stealing_creation_") }
        player.tele(base.add(10, 19))
        player.objectOption(fragments, "Collect")
        tickIf(40) { !player.inventory.contains("sacred_clay_class_1") }
    }

    @Test
    fun `The enemy waits for the lesson to finish, and dying to him loses nothing`() {
        val player = createPlayer(Tile(3134, 3632))
        val npc = StealingCreation.tutorial(player)
        lesson(player, 1)
        player["stealing_creation_tutorial"] = 5
        // At the kiln, where the barriers are made
        player.tele(StealingCreation.plotTile(npc, 0).add(20, 18))
        player.inventory.add("barrier_class_1", 4)

        // He's there while the head mystic is still speaking, and leaves the player be
        tickIf(20) {
            if (player.dialogue != null && npc.get<NPC>("stealing_creation_tutorial_enemy") == null) {
                player.dialogueContinue()
            }
            npc.get<NPC>("stealing_creation_tutorial_enemy") == null
        }
        val enemy: NPC = npc["stealing_creation_tutorial_enemy"]!!
        val appeared = enemy.tile
        tick(10)
        assertEquals(5, player["stealing_creation_tutorial", 0])
        assertEquals(appeared, enemy.tile)
        lesson(player, 6)
        tickIf(10) { enemy.tile == appeared }
        assertNotEquals(appeared, enemy.tile)

        // Killed on the way home, the barriers for the lessons to come are still carried
        player.damage(10_000, source = enemy)
        tick(10)
        assertEquals(4, player.inventory.count("barrier_class_1"))
        assertEquals(0, StealingCreation.plot(npc, player.tile))
    }

    @Test
    fun `The lesson's enemy can't be worn down`() {
        val player = createPlayer(Tile(3134, 3632))
        val npc = StealingCreation.tutorial(player)
        lesson(player, 1)
        player["stealing_creation_tutorial"] = 5
        player.inventory.add("barrier_class_1", 4)
        lesson(player, 6)
        val enemy: NPC = npc["stealing_creation_tutorial_enemy"]!!
        assertEquals(990, enemy.levels.getMax(Skill.Constitution))

        player.levels.set(Skill.Attack, 99)
        player.levels.set(Skill.Strength, 99)
        player.tele(enemy.tile.addX(1))
        // Only a blow landing heals him, so being back at full health shows he was hit and it did nothing
        enemy.levels.set(Skill.Constitution, 500)
        player.npcOption(enemy, "Attack")
        tick(30)

        assertEquals(990, enemy.levels.get(Skill.Constitution))
    }

    /**
     * Reads the head mystic's lesson through until the training has moved on to [step]
     */
    private fun lesson(player: Player, step: Int) {
        var lines = 0
        tickIf(120) {
            if (player.dialogue != null) {
                player.dialogueContinue()
                lines++
            }
            player["stealing_creation_tutorial", 0] != step
        }
        assertTrue(lines > 0) { "Nothing was said before step $step" }
    }
}
