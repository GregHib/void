package content.skill.ranged.ammo

import WorldTest
import content.bot.behaviour.loadout.LoadoutDefinitions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.io.File

class AmmoLevelTest : WorldTest() {

    @ParameterizedTest
    @CsvSource(
        "shortbow, iron_arrow, steel_arrow",
        "oak_shortbow, steel_arrow, mithril_arrow",
        "willow_longbow, mithril_arrow, adamant_arrow",
        "maple_shortbow, adamant_arrow, rune_arrow",
        "yew_longbow, rune_arrow, dragon_arrow",
        "magic_shortbow, rune_arrow_p++, dragon_arrow",
        "crossbow, bronze_bolts, iron_bolts",
        "bronze_crossbow, opal_bolts, runite_bolts",
        "adamant_crossbow, diamond_bolts_e, broad_tipped_bolts",
        "mithril_crossbow, black_bolts, adamant_bolts",
        "steel_crossbow, steel_bolts_p, black_bolts",
        "zaniks_crossbow, adamant_bolts, runite_bolts",
        "zaniks_crossbow, diamond_bolts, diamond_bolts_e",
        "ogre_bow, ogre_arrow, bronze_brutal",
        "comp_ogre_bow, rune_brutal, rune_arrow",
        "comp_ogre_bow, ogre_arrow, bronze_arrow",
        "seeping_elm_shortbow, bathus_arrows, marmaros_arrows",
    )
    fun `Weapons can't fire ammo which is too strong or not meant for them`(weapon: String, usable: String, unusable: String) {
        val player = archer(99)
        assertTrue(fires(player, weapon, usable)) { "$weapon should fire $usable" }
        assertEquals(false, fires(player, weapon, unusable)) { "$weapon shouldn't fire $unusable" }
    }

    @ParameterizedTest
    @CsvSource(
        "dark_bow, dragon_arrow",
        "dark_bow, dragon_arrow_p",
        "shortbow, broad_arrow",
        "rune_crossbow, broad_tipped_bolts",
        "zaniks_crossbow, bone_bolts",
        "dorgeshuun_crossbow, bone_bolts",
        "karils_crossbow, bolt_rack",
        "hunters_crossbow, long_kebbit_bolts",
        "hand_cannon, hand_cannon_shot",
        "red_salamander, tarromin_tar",
        "gravite_shortbow, rune_arrow",
        "magic_shortbow, guthix_arrows",
    )
    fun `Weapons fire the ammo meant for them`(weapon: String, ammo: String) {
        assertTrue(fires(archer(99), weapon, ammo))
    }

    @Test
    fun `Poisoned ammo is as strong as without poison`() {
        val player = archer(99)
        for (group in listOf("arrow", "bolt")) {
            for (id in Tables.itemList("ammo_groups.$group.items").filter { "_p" in it && !it.endsWith("_bound") }) {
                for (weapon in listOf("shortbow", "maple_shortbow", "bronze_crossbow", "steel_crossbow", "utuku_shortbow")) {
                    assertEquals(fires(player, weapon, id.substringBefore("_p")), fires(player, weapon, id)) { "$weapon with $id" }
                }
            }
        }
    }

    @Test
    fun `Bots are only given ammo their weapon can fire`() {
        val ids = configFiles.list("loadouts.toml").flatMap { File(it).readLines() }.filter { it.startsWith("[") }.map { it.substringAfter("[").substringBefore("]") }
        val loadouts = ids.map { LoadoutDefinitions.get(it) }.filter { it.slots.containsKey(EquipSlot.Ammo) && it.slots.containsKey(EquipSlot.Weapon) }
        assertTrue(loadouts.size > 5)
        repeat(20) {
            for (level in listOf(1, 5, 20, 30, 40, 50, 61, 70, 80, 99)) {
                val player = archer(level, "bot_${it}_$level")
                for (loadout in loadouts) {
                    if (!loadout.qualifies(player)) {
                        continue
                    }
                    player.equipment.clear()
                    loadout.equip(player)
                    val weapon = player.equipped(EquipSlot.Weapon)
                    val ammo = player.equipped(EquipSlot.Ammo)
                    if (level < weapon.def["secondary_use_level", 1] || level < ammo.def["secondary_use_level", 1]) {
                        continue
                    }
                    assertTrue(script.checkAmmo(player)) { "${loadout.id} gives a level $level bot ${weapon.id} with ${ammo.id}" }
                }
            }
        }
    }

    @Test
    fun `Bots with a weak bow pick arrows it can fire`() {
        val player = archer(20)
        val worn = LoadoutDefinitions.get("ranged_low").bind(player) { id, _ -> id == "shortbow" || id.endsWith("_arrow") }
        assertEquals("shortbow", worn.getValue(EquipSlot.Weapon).primaryId)
        assertEquals("iron_arrow", worn.getValue(EquipSlot.Ammo).primaryId)
    }

    private val script: Ammo
        get() = scripts.filterIsInstance<Ammo>().single()

    private fun fires(player: Player, weapon: String, ammo: String): Boolean {
        player.equipment.transaction {
            set(EquipSlot.Weapon.index, Item(weapon, 1))
            set(EquipSlot.Ammo.index, Item(ammo, 10))
        }
        return script.checkAmmo(player)
    }

    private fun archer(level: Int, name: String = "archer"): Player {
        val player = createPlayer(name = name)
        for (skill in Skill.all) {
            val stored = if (skill == Skill.Constitution) level.coerceAtLeast(10) * 10 else level
            player.experience.set(skill, Level.experience(skill, stored))
            player.levels.set(skill, stored)
        }
        return player
    }
}
