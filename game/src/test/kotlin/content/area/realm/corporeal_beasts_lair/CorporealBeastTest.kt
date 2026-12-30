package content.area.realm.corporeal_beasts_lair

import WorldTest
import content.entity.combat.hit.Damage
import content.skill.melee.weapon.Weapon
import content.skill.melee.weapon.weapon
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class CorporealBeastTest : WorldTest() {

    private lateinit var player: Player
    private lateinit var beast: NPC

    private fun setup() {
        player = createPlayer(emptyTile)
        beast = createNPC("corporeal_beast", emptyTile.addY(2))
    }

    /**
     * Wields [weapon] and picks its attack [style], as the hits of melee weapons don't say how they were dealt
     */
    private fun dealt(weapon: String, style: Int = 1, spell: String = ""): Int {
        player.equipment.set(EquipSlot.Weapon.index, weapon)
        player.interfaceOption("combat_styles", "style$style", "Select")
        tick()
        val type = if (spell.isEmpty()) Weapon.type(player) else "magic"
        return Damage.modify(player, beast, type, 100, player.weapon, spell)
    }

    @Test
    fun `Only magic and stabbing with a spear do full damage`() {
        setup()
        assertEquals(100, dealt("zamorakian_spear", style = 1))
        assertEquals(100, dealt("guthans_warspear", style = 1))
        assertEquals(100, dealt("staff_of_water", spell = "ice_barrage"))

        assertEquals(50, dealt("zamorakian_spear", style = 2)) // Slash
        assertEquals(50, dealt("zamorakian_spear", style = 3)) // Crush
        assertEquals(50, dealt("chaotic_rapier", style = 1)) // Stab
        assertEquals(50, dealt("dragon_halberd", style = 1)) // Stab
        assertEquals(50, dealt("abyssal_whip"))
        assertEquals(50, dealt("magic_shortbow"))
    }

    @Test
    fun `Other monsters take full damage`() {
        setup()
        beast = createNPC("giant_rat", emptyTile.addY(4))
        assertEquals(100, dealt("abyssal_whip"))
        assertEquals(100, dealt("magic_shortbow"))
    }

    @Test
    fun `Attacks of the beast do full damage`() {
        setup()
        assertEquals(300, Damage.modify(beast, player, "crush", 300, Item.EMPTY, ""))
        assertEquals(600, Damage.modify(beast, player, "magic", 600, Item.EMPTY, ""))
    }
}
