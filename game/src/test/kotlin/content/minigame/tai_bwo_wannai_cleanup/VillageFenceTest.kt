package content.minigame.tai_bwo_wannai_cleanup

import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VillageFenceTest : WorldTest() {

    private val fence = Tile(2772, 3065)

    private fun worker(): Player {
        val player = createPlayer(fence)
        player["tai_bwo_wannai_cleanup"] = "started"
        player.equipment.set(EquipSlot.Weapon.index, "machete")
        return player
    }

    private fun current() = GameObjects.at(fence).first { it.id.startsWith("village_fence") }

    @Test
    fun `Four spars rebuild a fence and more reinforce it`() {
        val player = worker()
        player.inventory.add("thatch_spar_light", 6)

        player.objectOption(current(), "Repair")
        tickIf(20) { current().id == "village_fence_rotten" }
        assertEquals("village_fence_partial", current().id)
        tick(40)

        assertEquals("village_fence", current().id)
        assertEquals(0, player.inventory.count("thatch_spar_light"))
        assertEquals(6 * 28.1, player.experience.get(Skill.Woodcutting), 0.01)
        assertEquals(6, player["tai_bwo_wannai_favour", 0])
        assertEquals("repaired_fence", player["tai_bwo_wannai_cleanup", ""])
        assertTrue(player.containsMessage("You need some thatching spars in order to repair this fence."))
    }

    @Test
    fun `Reinforcing doesn't stop a fence collapsing`() {
        val player = worker()
        player.inventory.add("thatch_spar_dense", 4)
        player.itemOnObject(current(), 0)
        tick(20)
        assertEquals("village_fence", current().id)
        assertEquals(20, player["tai_bwo_wannai_favour", 0])

        tick(1000)
        player.inventory.add("thatch_spar_medium", 1)
        player.objectOption(current(), "Reinforce")
        tick(10)
        assertEquals(23, player["tai_bwo_wannai_favour", 0])
        tick(600)

        assertEquals("village_fence_rotten", current().id)
    }

    @Test
    fun `Spar used on the fence is taken before denser ones`() {
        val player = worker()
        player.inventory.add("thatch_spar_light")
        player.inventory.add("thatch_spar_dense")

        player.itemOnObject(current(), 0)
        tickIf(20) { current().id == "village_fence_rotten" }

        assertEquals(0, player.inventory.count("thatch_spar_light"))
        assertEquals(1, player.inventory.count("thatch_spar_dense"))
    }

    @Test
    fun `Can't repair without a machete`() {
        val player = worker()
        player.equipment.set(EquipSlot.Weapon.index, "")
        player.inventory.add("thatch_spar_light")

        player.objectOption(current(), "Repair")
        tick(10)

        assertEquals("village_fence_rotten", current().id)
        assertEquals(1, player.inventory.count("thatch_spar_light"))
    }

    @Test
    fun `Can't repair before talking to Murcaily`() {
        val player = worker()
        player.clear("tai_bwo_wannai_cleanup")
        player.inventory.add("thatch_spar_light")

        player.objectOption(current(), "Repair")
        tick(10)

        assertTrue(player.containsMessage("I should probably talk to someone like Murcaily"))
    }
}
