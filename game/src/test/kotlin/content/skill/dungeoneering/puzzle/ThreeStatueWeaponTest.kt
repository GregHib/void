package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import dialogueOption
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory

class ThreeStatueWeaponTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3])
    fun `Arm the empty statue with the missing weapon`(seed: Int) {
        openRoom("three_statue_weapon", "ns", rotation = seed, seed = seed)
        val statue = room.npcs(dungeon, "rand_somethings_missing_statue_").single { it.id.contains("_empty_") }
        val style = statue.id.removePrefix("rand_somethings_missing_statue_").substringBefore("_")
        val correct = listOf("melee", "range", "magic").indexOf(style)

        val health = player.levels.get(Skill.Constitution)
        arm(statue, (correct + 1) % 3)
        assertMessage("...But it doesn't fit!")
        assertFalse(room.solved)
        assertTrue(player.levels.get(Skill.Constitution) < health)
        tick(5)
        assertEquals("", statue.transform)

        arm(statue, correct)
        assertMessage("You place the weapon into the statue's hands.")
        assertTrue(room.solved)
    }

    private fun arm(statue: NPC, weapon: Int) {
        use(obj("somethings_missing_mining_wall"), "Mine", 15)
        assertEquals(1, player.inventory.count("stone_block"))
        player.itemOption("Carve", "stone_block")
        tick()
        player.dialogueOption(weapon + 1)
        tick(2)
        player.npcOption(statue, "Arm")
        tick(15)
    }
}
