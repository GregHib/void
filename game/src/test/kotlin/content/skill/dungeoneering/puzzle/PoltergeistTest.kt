package content.skill.dungeoneering.puzzle

import dialogueOption
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory

class PoltergeistTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3])
    fun `Banish the poltergeist`(seed: Int) {
        openRoom("poltergeist", "ns", rotation = seed, seed = seed)
        val herbs = listOf("corianger", "explosemary", "parslay", "cardamaim", "papreaper", "slaughtercress")
        val herb = herbs[room.state]
        val coffin = obj("ghost_with_key_coffin_")
        use(coffin, "Read", 15)
        assertMessage("discovery of $herb")
        use(coffin, "Open", 15)
        assertMessage("It's impossible to concentrate")

        harvest(herbs.indexOf(herb))
        val amount = player.inventory.count(herb)
        assertTrue(amount >= 4)
        repeat(amount) {
            player.itemOption("Consecrate", herb)
        }
        assertEquals(amount, player.inventory.count("consecrated_herb"))
        val burners = room.objects(dungeon, "ghost_with_key_burner_")
        assertEquals(4, burners.size)
        for (burner in burners) {
            use(burner, "Inspect", 15)
        }
        for (burner in room.objects(dungeon, "ghost_with_key_burner_herb_")) {
            assertTrue(room.npcs(dungeon, "poltergeist_dungeoneering").isNotEmpty())
            use(burner, "Light", 15)
        }
        assertTrue(room.npcs(dungeon, "poltergeist_dungeoneering").isEmpty())
        assertFalse(room.solved)

        use(obj("ghost_with_key_coffin_"), "Open", 15)
        assertTrue(room.solved)
        assertMessage("You hear a clunk as the doors unlock.")
    }

    @Test
    fun `Harvesting the wrong herb hurts`() {
        openRoom("poltergeist", "ns")
        val health = player.levels.get(Skill.Constitution)
        harvest((room.state + 1) % 6)
        assertTrue(player.levels.get(Skill.Constitution) < health)
        assertTrue(player.inventory.isEmpty())
    }

    private fun harvest(index: Int) {
        use(obj("ghost_with_key_farming_resource_"), "Harvest", 15)
        if (index >= 4) {
            player.dialogueOption(5)
            tick()
        }
        player.dialogueOption(index % 4 + 1)
        tick(12)
    }
}
