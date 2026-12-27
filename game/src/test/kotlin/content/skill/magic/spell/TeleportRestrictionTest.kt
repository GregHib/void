package content.skill.magic.spell

import WorldTest
import containsMessage
import content.skill.magic.book.modern.teleBlockCounter
import content.skill.magic.jewellery.jewelleryTeleport
import interfaceOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TeleportRestrictionTest : WorldTest() {

    private val level20 = Tile(3100, 3672)
    private val level21 = Tile(3100, 3680)
    private val level30 = Tile(3100, 3752)
    private val level31 = Tile(3100, 3760)

    @Test
    fun `Can't teleport while teleblocked`() {
        val player = caster(emptyTile)
        player.teleBlockCounter = 100

        player.interfaceOption("modern_spellbook", "varrock_teleport", "Cast")
        tick(6)

        assertEquals(emptyTile, player.tile)
        assertEquals(1, player.inventory.count("law_rune"))
        assertTrue(player.containsMessage("A magical force has stopped you"))
    }

    @Test
    fun `Can't cast teleport above level 20 wilderness`() {
        val player = caster(level21)

        player.interfaceOption("modern_spellbook", "varrock_teleport", "Cast")
        tick(6)

        assertEquals(level21, player.tile)
        assertEquals(1, player.inventory.count("law_rune"))
        assertEquals(0.0, player.experience.get(Skill.Magic))
    }

    @Test
    fun `Can cast teleport at level 20 wilderness`() {
        val player = caster(level20)

        player.interfaceOption("modern_spellbook", "varrock_teleport", "Cast")
        tick(6)

        assertTrue(player.tile in Areas["varrock_teleport"])
    }

    @Test
    fun `Glory teleports up to level 30 wilderness`() {
        val player = caster(level30)
        player.inventory.add("amulet_of_glory_4")
        val slot = player.inventory.indexOf("amulet_of_glory_4")

        assertTrue(jewelleryTeleport(player, "inventory", slot, Areas["edgeville_teleport"]))
        tick(6)

        assertTrue(player.tile in Areas["edgeville_teleport"])
    }

    @Test
    fun `Blocked glory teleport keeps its charge`() {
        val player = caster(level31)
        player.inventory.add("amulet_of_glory_4")
        val slot = player.inventory.indexOf("amulet_of_glory_4")

        assertFalse(jewelleryTeleport(player, "inventory", slot, Areas["edgeville_teleport"]))
        tick(6)

        assertEquals(level31, player.tile)
        assertEquals(1, player.inventory.count("amulet_of_glory_4"))
    }

    private fun caster(tile: Tile): Player {
        val player = createPlayer(tile)
        tick()
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("law_rune")
        player.inventory.add("air_rune", 3)
        player.inventory.add("fire_rune")
        return player
    }
}
