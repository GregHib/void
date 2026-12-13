package content.skill.melee.weapon.special

import WorldTest
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttackEnergy
import equipItem
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class SpearShoveTest : WorldTest() {

    @Test
    fun `Shove pushes back normal npcs`() {
        val player = createPlayer(Tile(3200, 3200))
        player.experience.set(Skill.Attack, 14_000_000.0)
        player.levels.set(Skill.Attack, 99)
        val npc = createNPC("rat", Tile(3200, 3201))
        player.inventory.add("dragon_spear")
        player.equipItem("dragon_spear")

        player.interfaceOption("combat_styles", "special_attack_bar", "Use")
        player.npcOption(npc, "Attack")
        tick(4)

        assertTrue(player.specialAttackEnergy < MAX_SPECIAL_ATTACK, "Special attack should have been used")
        assertEquals(Tile(3200, 3202), npc.tile)
        assertEquals(0, player.delay)
        assertEquals(EmptyMode, player.mode)

        player.walk(Tile(3203, 3200))
        tick(4)

        assertEquals(Tile(3203, 3200), player.tile)
    }

    @Test
    fun `Shove doesn't move or delay against npcs which block players`() {
        val player = createPlayer(Tile(3200, 3200))
        val npc = createNPC("castle_wars_barricade_saradomin", Tile(3200, 3201))
        player.experience.set(Skill.Attack, 14_000_000.0)
        player.levels.set(Skill.Attack, 99)
        player.inventory.add("dragon_spear")
        player.equipItem("dragon_spear")

        player.interfaceOption("combat_styles", "special_attack_bar", "Use")
        player.npcOption(npc, "Attack")
        tick(4)

        assertTrue(player.specialAttackEnergy < MAX_SPECIAL_ATTACK, "Special attack should have been used")
        assertEquals(Tile(3200, 3201), npc.tile)
        assertEquals(0, player.delay)
        assertFalse(npc.hasClock("movement_delay"))
        assertEquals(EmptyMode, player.mode)
    }
}
