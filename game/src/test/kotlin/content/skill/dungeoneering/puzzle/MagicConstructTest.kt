package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import dialogueOption
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.inv.inventory

class MagicConstructTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3])
    fun `Repair and charge the construct`(rotation: Int) {
        openRoom("magic_construct", "ns", rotation = rotation, seed = rotation)
        val golem = npc("rand_bc_golem_broken_")
        val part = golem.id.removePrefix("rand_bc_golem_broken_")
        val parts = listOf("arm", "leg", "head")
        player.tele(tile(5, 5))
        player.npcOption(golem, "Repair")
        tick(6)
        assertMessage("You need some construct parts to attempt a repair.")

        use(obj("bc_crate_"), "Take", 12)
        assertEquals(1, player.inventory.count("lump_of_stone_magical_construct"))
        player.itemOption("Carve", "lump_of_stone_magical_construct")
        tick()
        player.dialogueOption(parts.indexOf(part) + 1)
        tick(2)
        player.itemOption("Imbue", "spare_construct_${part}_u")
        tick(2)
        player.npcOption(golem, "Repair")
        tick(20)
        assertEquals("rand_bc_golem_dormant", golem.transform)

        player.npcOption(golem, "Charge")
        tick(30)
        assertTrue(room.solved)
        assertTrue(room.objects(dungeon, "bc_runedoor_").isEmpty())
        assertEquals(dungeon.tile(room, 12, 3, size = 2), golem.tile)
    }
}
