package content.skill.ranged.ammo

import WorldTest
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttack
import content.entity.player.combat.special.specialAttackEnergy
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class AmmoUsedTest : WorldTest() {

    @BeforeEach
    fun setup() {
        // The fake one always recovers ammo
        setRandom(Random(42))
    }

    @ParameterizedTest
    @CsvSource(
        "dark_bow, dragon_arrow, 2",
        "dark_bow, rune_arrow_p++, 2",
        "magic_shortbow, rune_arrow, 1",
        "zaniks_crossbow, adamant_bolts, 1",
    )
    fun `Attacks use up ammo`(weapon: String, ammo: String, used: Int) {
        val player = archer(weapon, ammo)
        attack(player)
        assertEquals(100 - used, player.equipped(EquipSlot.Ammo).amount)
    }

    @ParameterizedTest
    @CsvSource(
        "dark_bow, dragon_arrow, 2",
        "dark_bow, rune_arrow, 2",
        "magic_shortbow, rune_arrow, 2",
        "magic_longbow, rune_arrow, 1",
        "seercull, rune_arrow, 1",
        "zaniks_crossbow, adamant_bolts, 1",
        "hand_cannon, hand_cannon_shot, 2",
    )
    fun `Special attacks use up ammo`(weapon: String, ammo: String, used: Int) {
        val player = archer(weapon, ammo)
        player.specialAttack = true
        attack(player)
        assertEquals(false, player.specialAttack)
        assertEquals(100 - used, player.equipped(EquipSlot.Ammo).amount)
    }

    @Test
    fun `Special attacks throw the weapon`() {
        val player = archer("rune_throwing_axe", "bronze_arrow")
        player.equipment.transaction { set(EquipSlot.Weapon.index, Item("rune_throwing_axe", 2)) }
        player.specialAttack = true
        attack(player)
        assertEquals(Item("rune_throwing_axe", 1), player.equipped(EquipSlot.Weapon))
    }

    @Test
    fun `The last two arrows can be fired`() {
        val player = archer("dark_bow", "dragon_arrow")
        player.equipment.transaction { set(EquipSlot.Ammo.index, Item("dragon_arrow", 2)) }
        attack(player)
        assertEquals(Item.EMPTY, player.equipped(EquipSlot.Ammo))
    }

    private fun attack(player: Player) {
        val npc = createNPC("giant_rat", emptyTile.addY(4))
        npc.levels.set(Skill.Constitution, 5000)
        player.npcOption(npc, "Attack")
        tick(3)
    }

    private fun archer(weapon: String, ammo: String): Player {
        val player = createPlayer(emptyTile)
        player.experience.set(Skill.Ranged, Level.experience(99))
        player.levels.set(Skill.Ranged, 99)
        player.specialAttackEnergy = MAX_SPECIAL_ATTACK
        player.equipment.transaction {
            set(EquipSlot.Weapon.index, Item(weapon, 1))
            set(EquipSlot.Ammo.index, Item(ammo, 100))
        }
        return player
    }
}
