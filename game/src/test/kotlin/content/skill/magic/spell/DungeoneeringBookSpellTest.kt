package content.skill.magic.spell

import WorldTest
import interfaceOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DungeoneeringBookSpellTest : WorldTest() {

    @Test
    fun `Vengeance casts from the dungeoneering book`() {
        val player = createPlayer()
        player.levels.set(Skill.Magic, 99)
        player.open("dungeoneering_spellbook")
        player.inventory.add("astral_rune", 4)
        player.inventory.add("death_rune", 2)
        player.inventory.add("earth_rune", 10)

        player.interfaceOption("dungeoneering_spellbook", "vengeance", "Cast")
        tick(2)

        assertTrue(player["vengeance", false])
        assertEquals(0, player.inventory.count("astral_rune"))
    }

    @Test
    fun `Bones to bananas casts from the dungeoneering book`() {
        val player = createPlayer()
        player.levels.set(Skill.Magic, 99)
        player.open("dungeoneering_spellbook")
        player.inventory.add("nature_rune")
        player.inventory.add("earth_rune", 2)
        player.inventory.add("water_rune", 2)
        player.inventory.add("bones", 3)

        player.interfaceOption("dungeoneering_spellbook", "bones_to_bananas", "Cast")
        tick(2)

        assertEquals(3, player.inventory.count("banana"))
    }
}
