package content.skill.dungeoneering.puzzle

import messages
import npcOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class PondskatersTest : DungeonPuzzleTest() {

    @Test
    fun `Only one pondskater has the key`() {
        openRoom("pondskaters", "ns")
        player.tele(tile(8, 2))
        tick()
        val health = player.levels.get(Skill.Constitution)
        catch(npc("pondskater_dungeoneering_2"), "This skater doesn't have the key.")
        assertFalse(room.solved)
        assertTrue(player.levels.get(Skill.Constitution) < health)

        catch(room.npcs(dungeon, "pondskater_dungeoneering").first { it.id == "pondskater_dungeoneering" }, "You skilfully snatch the key")
        assertTrue(room.solved)
        assertMessage("The act of simply retrieving the key")
    }

    /**
     * They can only be reached while next to the edge of the pond
     */
    private fun catch(skater: NPC, message: String) {
        tickIf(500) {
            player.npcOption(skater, "Catch")
            tick(5)
            player.messages.none { it.contains(message) }
        }
    }
}
