package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import itemOption
import npcOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClockworkToysTest : WorldTest() {

    private fun toy(id: String): NPC? = NPCs.firstOrNull { it.id == id && it.index != -1 }

    private fun Player.release(toy: String): NPC {
        inventory.add("${toy}_wound")
        itemOption("Release", "${toy}_wound")
        tick()
        return assertNotNull(toy(toy))
    }

    @ParameterizedTest
    @ValueSource(strings = ["toy_soldier", "toy_doll", "toy_mouse"])
    fun `Wind and release a toy which moves until it runs down`(id: String) {
        val player = createPlayer(emptyTile)
        player.face(Direction.NORTH)
        player.inventory.add(id)

        player.itemOption("Wind", id)
        assertEquals(1, player.inventory.count("${id}_wound"))
        player.itemOption("Release", "${id}_wound")
        tick(5)
        val toy = assertNotNull(toy(id))
        assertTrue(toy.tile != emptyTile)
        assertTrue(player.inventory.isEmpty())

        tick(60)
        assertNull(toy(id))
        assertNotNull(FloorItems.firstOrNull(toy.tile, id))
    }

    @Test
    fun `Catch a toy mouse`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        val toy = player.release("toy_mouse")

        player.npcOption(toy, "Pick-up")
        tickIf { player.inventory.isEmpty() }
        tick()

        assertEquals(1, player.inventory.count("toy_mouse"))
        assertEquals(3.0, player.experience.get(Skill.Agility))
        assertNull(toy("toy_mouse"))
    }

    @Test
    fun `Can't catch another players toy`() {
        val owner = createPlayer(emptyTile, "owner")
        val thief = createPlayer(emptyTile.addY(1), "thief")
        val toy = owner.release("toy_doll")

        thief.npcOption(toy, "Pick-up")
        tickIf { !thief.containsMessage("isn't your toy") }

        assertTrue(thief.inventory.isEmpty())
        assertNotNull(toy("toy_doll"))
    }
}
