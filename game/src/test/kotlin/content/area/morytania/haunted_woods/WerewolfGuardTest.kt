package content.area.morytania.haunted_woods

import WorldTest
import containsMessage
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class WerewolfGuardTest : WorldTest() {

    private val trapdoor = Tile(3543, 3462)
    private val bottom = Tile(3549, 9865)

    @Test
    fun `Trapdoor opens and leads down with a ring of charos`() {
        for (ring in listOf("ring_of_charos", "ring_of_charos_a")) {
            val player = createPlayer(Tile(3543, 3463), ring)
            player.equipment.set(EquipSlot.Ring.index, ring)

            openAndClimb(player)
            assertNotNull(player.dialogue)
            player.skipDialogues()
            tick(2)

            assertEquals(bottom, player.tile)
            assertTrue(player.containsMessage("The trapdoor opens..."))
            assertTrue(player.containsMessage("You climb down through the trapdoor..."))
            GameObjects.reset()
        }
    }

    @Test
    fun `Guard turns away humans`() {
        val player = createPlayer(Tile(3543, 3463))

        openAndClimb(player)
        player.skipDialogues()
        tick(2)

        assertEquals(Tile(3543, 3463), player.tile)
        assertFalse(player.containsMessage("You climb down"))
    }

    @Test
    fun `Trapdoor can be closed`() {
        val player = createPlayer(Tile(3543, 3463))
        player.objectOption(GameObjects.find(trapdoor, "werewolf_course_trapdoor_closed"), "Open")
        tick(2)
        player.objectOption(GameObjects.find(trapdoor, "werewolf_course_trapdoor_opened"), "Close")
        tick(2)

        assertNotNull(GameObjects.findOrNull(trapdoor, "werewolf_course_trapdoor_closed"))
    }

    @Test
    fun `Guard talks to humans and wolves`() {
        val npc = createNPC("werewolf_haunted_woods", Tile(3544, 3462))
        val player = createPlayer(Tile(3543, 3463))
        player.npcOption(npc, "Talk-To")
        tick(2)
        assertNotNull(player.dialogue)
        player.skipDialogues()
        assertEquals(null, player.dialogue)

        player.equipment.set(EquipSlot.Ring.index, "ring_of_charos")
        player.npcOption(npc, "Talk-To")
        tick(2)
        assertNotNull(player.dialogue)
        player.skipDialogues()
        assertEquals(null, player.dialogue)
    }

    @Test
    fun `Ladder leads out and the stick is taken away`() {
        val player = createPlayer(Tile(3543, 3463))
        player.tele(bottom)
        tick()
        player.inventory.add("stick")

        player.objectOption(GameObjects.find(Tile(3549, 9864), "werewolf_course_ladder"), "Climb-up")
        tick(5)

        assertEquals(Tile(3543, 3463), player.tile)
        assertEquals(0, player.inventory.count("stick"))
        assertEquals(1, player.messages.count { it == "The werewolf trainer removes your stick as you leave." })
    }

    @Test
    fun `Leaving without a stick is silent`() {
        val player = createPlayer(Tile(3543, 3463))
        player.tele(bottom)
        tick()
        player.tele(Tile(3200, 3200))
        tick()

        assertFalse(player.containsMessage("removes your stick"))
    }

    @Test
    fun `Logging in on the course starts back at the ladder without a stick`() {
        val player = createPlayer(Tile(3540, 9890)) { it.inventory.add("stick") }
        tick()

        assertEquals(bottom, player.tile)
        assertEquals(0, player.inventory.count("stick"))
    }

    private fun openAndClimb(player: Player) {
        player.objectOption(GameObjects.find(trapdoor, "werewolf_course_trapdoor_closed"), "Open")
        tick(2)
        player.objectOption(GameObjects.find(trapdoor, "werewolf_course_trapdoor_opened"), "Climb-down")
        tick(2)
    }
}
