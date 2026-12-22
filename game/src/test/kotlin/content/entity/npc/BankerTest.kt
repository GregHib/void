package content.entity.npc

import WorldTest
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.type.Tile

class BankerTest : WorldTest() {

    @Test
    fun `Lunar isle banker opens the bank`() {
        val player = createPlayer(Tile(2097, 3919))
        val banker = createNPC("sirsal_banker", Tile(2097, 3921))

        player.npcOption(banker, "Bank")
        tick(2)

        assertTrue(player.hasOpen("bank"))
    }

    @Test
    fun `Bank booth talks to the nearest banker`() {
        val player = createPlayer(Tile(2098, 3919))
        createNPC("sirsal_banker", Tile(2098, 3921))
        val booth = createObject("bank_booth_lunar_isle", Tile(2098, 3920))

        player.objectOption(booth, "Use")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick(2)

        assertTrue(player.hasOpen("bank"))
    }

    @Test
    fun `Bank booth is used the tick after the player reaches it`() {
        val player = createPlayer(Tile(2098, 3916))
        createNPC("sirsal_banker", Tile(2098, 3921))
        val booth = createObject("bank_booth_lunar_isle", Tile(2098, 3920))

        player.objectOption(booth, "Use")
        var tick = 0
        var lastStep = 0
        var talking = 0
        var previous = player.tile
        while (talking == 0 && tick < 20) {
            tick()
            tick++
            if (player.tile != previous) {
                lastStep = tick
                previous = player.tile
            }
            if (player.dialogue != null) {
                talking = tick
            }
        }

        assertTrue(lastStep > 0)
        // Never on the tick of the step that reached it
        assertEquals(lastStep + 1, talking)
    }
}
