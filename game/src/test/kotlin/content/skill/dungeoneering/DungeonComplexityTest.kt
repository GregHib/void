package content.skill.dungeoneering

import WorldTest
import dialogueOption
import interfaceOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

internal class DungeonComplexityTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("1, false", "2, true")
    fun `Smuggler only trades above complexity one`(complexity: Int, trades: Boolean) {
        val player = startDungeon(complexity)

        player.npcOption(NPCs.find(player.tile.regionLevel, "smuggler_dungeoneering"), "Trade")
        tick(10)

        assertEquals(trades, player.interfaces.contains("dungeon_shop"))
    }

    @Test
    fun `Completing a floor on complexity one unlocks complexity two`() {
        val player = startDungeon(1)

        player["dungeon_end_timer"] = 15
        player.softTimers.start("dungeon_completion")
        tick(30)

        assertEquals(2, player["dungeoneering_complexity", 1])
    }

    @ParameterizedTest
    @CsvSource("2, true", "3, false")
    fun `Players can start dungeons up to complexity two`(complexity: Int, started: Boolean) {
        val player = enterDungeon(complexity)

        if (started) {
            assertNotNull(player.dungeonMap)
        } else {
            assertNull(player.dungeonMap)
        }
    }

    private fun startDungeon(complexity: Int): Player {
        val player = enterDungeon(complexity)
        assertNotNull(player.dungeonMap)
        return player
    }

    private fun enterDungeon(complexity: Int): Player {
        setRandom(Random(1))
        val player = createPlayer(Tile(3449, 3725), "explorer")
        player["dungeoneering_complexity"] = complexity
        player.inventory.add("ring_of_kinship")
        player.itemOption("Open party interface", "ring_of_kinship")
        player.interfaceOption("dungeoneering_party", "form_party", "Form-party")

        val entrance = GameObjects.find(Tile(3455, 3723), "daemonheim_dungeon_entrance")
        player.objectOption(entrance, "Climb-down")
        if (complexity > 1) {
            // Choose dungeon size
            tickIf { player.dialogue == null }
            player.dialogueOption("line1")
        }
        tick(10)
        return player
    }
}
