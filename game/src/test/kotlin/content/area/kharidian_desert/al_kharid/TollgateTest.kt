package content.area.kharidian_desert.al_kharid

import WorldTest
import dialogueContinue
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class TollgateTest : WorldTest() {

    private fun gate(tile: Tile) = GameObjects.find(tile) { it.id.startsWith("toll_gate_al_kharid") }

    private fun payer(start: Tile, name: String) = createPlayer(start, name) { it.inventory.add("coins", 100) }

    private fun Player.coins() = inventory.count("coins")

    @Test
    fun `Single player pays and passes`() {
        val player = payer(Tile(3267, 3227), "first")

        player.objectOption(gate(Tile(3268, 3227)), "Pay-toll(10gp)")
        tick(6)

        assertEquals(Tile(3268, 3227), player.tile)
        assertEquals(90, player.coins())
    }

    @Test
    fun `Players pass together from both sides`() {
        val gate = gate(Tile(3268, 3227))
        val first = payer(Tile(3267, 3227), "first")
        val second = payer(Tile(3267, 3227), "second")
        val third = payer(Tile(3268, 3227), "third")

        first.objectOption(gate, "Pay-toll(10gp)")
        second.objectOption(gate, "Pay-toll(10gp)")
        third.objectOption(gate, "Pay-toll(10gp)")
        tick(8)

        assertEquals(Tile(3268, 3227), first.tile)
        assertEquals(Tile(3268, 3227), second.tile)
        assertEquals(Tile(3267, 3227), third.tile)
    }

    @Test
    fun `Player still walking to the gate passes after it has been opened`() {
        val gate = gate(Tile(3268, 3227))
        val first = payer(Tile(3267, 3227), "first")
        val second = payer(Tile(3263, 3227), "second")

        first.objectOption(gate, "Pay-toll(10gp)")
        second.objectOption(gate, "Pay-toll(10gp)")
        tick(14)

        assertEquals(Tile(3268, 3227), second.tile)
        assertEquals(90, second.coins())
    }

    @Test
    fun `Paying through the dialogue while the gate is open`() {
        val gate = gate(Tile(3268, 3227))
        val guard = createNPC("border_guard_al_kharid", Tile(3267, 3226))
        val first = payer(Tile(3267, 3227), "first")
        val second = payer(Tile(3267, 3227), "second")

        second.npcOption(guard, "Talk-to")
        tick(3)
        second.dialogueContinue(2)
        second.dialogueOption("line1")
        first.objectOption(gate, "Pay-toll(10gp)")
        tick(1)
        second.dialogueContinue()
        tick(6)

        assertEquals(Tile(3268, 3227), second.tile)
        assertEquals(90, second.coins())
    }
}
