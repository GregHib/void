package content.area.misthalin.tutorial_island

import WorldTest
import dialogueContinue
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class TutorialMiningTest : WorldTest() {

    @Test
    fun `Mining instructor hands out a pickaxe after both rocks are prospected`() {
        val player = createPlayer(Tile(3081, 9505)) { it.startTutorial(28) }
        val instructor = createNPC("mining_instructor", Tile(3081, 9504))

        player.talkTo(instructor)
        assertEquals(29, player.tutorialStage)

        player.prospect("tin_rocks_tutorial_island_1", Tile(3076, 9504))
        assertEquals(30, player.tutorialStage)
        player.prospect("copper_rocks_tutorial_island_1", Tile(3086, 9501))
        assertEquals(31, player.tutorialStage)

        player.talkTo(instructor)
        assertTrue(player.inventory.contains("bronze_pickaxe"))
        assertEquals(32, player.tutorialStage)
    }

    private fun Player.prospect(id: String, tile: Tile) {
        objectOption(GameObjects.find(tile, id), "Prospect")
        tick(30)
    }

    private fun Player.talkTo(npc: NPC) {
        npcOption(npc, "Talk-to")
        tick(12) // walk over to the instructor
        while (dialogue != null) {
            dialogueContinue()
            tick()
        }
    }

    private fun Player.startTutorial(stage: Int) {
        set("tutorial_stage", stage)
        set("tutorial_designed", true)
    }
}
