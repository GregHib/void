package content.skill.magic.book.lunar

import WorldTest
import content.skill.magic.spell.SpellRunes
import interfaceOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TeleGroupTest : WorldTest() {

    @Test
    fun `Tele group takes nearby players who accept aid`() {
        val player = caster()
        val near = createPlayer(player.tile.addY(1))
        val refusing = createPlayer(player.tile.addX(1))
        refusing["accept_aid"] = false
        val far = createPlayer(player.tile.addY(2))
        val start = player.tile

        player.interfaceOption("lunar_spellbook", "tele_group_moonclan", "Cast")
        tick(8)

        val area = Areas["moonclan_teleport"]
        assertTrue(player.tile in area)
        assertTrue(near.tile in area)
        assertEquals(start.addX(1), refusing.tile)
        assertEquals(start.addY(2), far.tile)
        assertEquals(67.0, player.experience.get(Skill.Magic))
        assertEquals(0.0, near.experience.get(Skill.Magic))
        assertEquals(0, player.inventory.count("law_rune"))
    }

    @Test
    fun `Tele group without runes moves nobody`() {
        val player = caster()
        player.inventory.remove("law_rune")
        val near = createPlayer(player.tile.addY(1))
        val start = player.tile

        player.interfaceOption("lunar_spellbook", "tele_group_moonclan", "Cast")
        tick(8)

        assertEquals(start, player.tile)
        assertFalse(near.tile in Areas["moonclan_teleport"])
    }

    @Test
    fun `Tele group ice plateau is defined`() {
        assertEquals(90, SpellRunes.magicLevel("lunar_spellbook", "tele_group_ice_plateau"))
        assertEquals(mapOf("astral_rune" to 3, "law_rune" to 3, "water_rune" to 16), SpellRunes.requiredItems("lunar_spellbook", "tele_group_ice_plateau"))
    }

    private fun caster(): Player {
        val player = createPlayer()
        player.levels.set(Skill.Magic, 99)
        player.open("lunar_spellbook")
        player.inventory.add("law_rune")
        player.inventory.add("earth_rune", 4)
        player.inventory.add("astral_rune", 2)
        return player
    }
}
