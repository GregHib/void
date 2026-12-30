package content.skill.ranged.ammo

import content.entity.player.combat.special.specialAttack
import content.skill.melee.weapon.fightStyle
import content.skill.melee.weapon.weapon
import content.skill.ranged.Ammo
import content.skill.ranged.ammo
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasUseLevel
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class Ammo : Script {

    init {
        combatPrepare {
            !(fightStyle != "range" && weapon.def["weapon_style", 0] == 21 && !checkAmmo(this)) // Salamanders
        }

        combatPrepare("range") {
            if (!checkAmmo(this)) {
                sound("out_of_ammo")
                false
            } else {
                true
            }
        }
    }

    fun checkAmmo(player: Player): Boolean {
        player.ammo = ""
        if (!player.hasUseLevel(Skill.Ranged, player.weapon, message = true)) {
            player.specialAttack = false
            player.message("You are not high enough level to use this weapon.")
            player.message("You need to have a Ranged level of ${player.weapon.def.get<Int>("secondary_use_level")}.")
            return false
        }
        val style = Tables.get("weapon_styles").rows().getOrNull(player.weapon.def["weapon_style", 0])
        val groupId = player.weapon.def["ammo_group", -1]
        val group = Tables.getOrNull("ammo_groups")?.rows()?.firstOrNull { it.int("id") == groupId }
        val slot = when (style?.rowId) {
            "pie", "chinchompa", "thrown" -> EquipSlot.Weapon
            "crossbow", "fixed_device", "salamander" -> EquipSlot.Ammo
            "bow" -> if (group == null || group.rowId == "none") EquipSlot.Weapon else EquipSlot.Ammo
            else -> EquipSlot.Weapon
        }
        if (slot == EquipSlot.Weapon) {
            val weapon = player.equipped(EquipSlot.Weapon)
            when {
                weapon.id.startsWith("zaryte_bow") -> player.ammo = "zaryte_arrow"
                weapon.id.endsWith("sling") -> player.ammo = "sling_rock"
                weapon.id.startsWith("crystal_bow") || weapon.id == "new_crystal_bow" -> player.ammo = "special_arrow"
                else -> player.ammo = weapon.id
            }
            return true
        }
        val ammo = player.equipped(slot)
        if (!player.hasUseLevel(Skill.Ranged, ammo)) {
            player.message("You are not high enough level to use this item.")
            player.message("You need to have a Ranged level of ${ammo.def.get<Int>("secondary_use_level")}.")
            return false
        }
        val required = Ammo.requiredAmount(player.weapon, player.specialAttack)
        if (ammo.amount < required) {
            player.message("There is no ammo left in your quiver.")
            return false
        }
        if (!usable(group, ammo, player)) {
            player.message("You can't use that ammo with your ${style?.rowId?.toLowerSpaceCase()}.")
            return false
        }
        // Ammo is kept track of as EquipSlot.Ammo could've been used up
        if (ammo.id == "barbed_bolts" || ammo.id == "bone_bolts") {
            player.ammo = ammo.id
        } else if (group?.rowId == "crossbow") {
            player.ammo = "crossbow_bolt"
        } else if (ammo.id.endsWith("fire_arrows_lit")) {
            player.ammo = "fire_arrows_lit"
        } else if (ammo.id.endsWith("fire_arrows_unlit")) {
            player.ammo = "fire_arrows_unlit"
        } else {
            player.ammo = ammo.id
        }
        return true
    }

    private fun usable(group: RowDefinition?, ammo: Item, player: Player): Boolean {
        val weapon = player.equipped(EquipSlot.Weapon)
        if (weapon.def["dungeoneering", 0] != ammo.def["dungeoneering", 0]) {
            return false
        }
        // Any bow can fire broad arrows whatever their level
        // https://runescape.wiki/w/Broad_arrow?oldid=3722434
        if (ammo.id != "broad_arrow" && rangedLevel(ammo) > rangedLevel(weapon)) {
            return false
        }
        if (ammo.id == "bone_bolts" && (weapon.id == "dorgeshuun_crossbow" || weapon.id == "zaniks_crossbow")) {
            return true
        }
        // The chaotic crossbow fires every kind of bolt, including those made for other crossbows
        if (weapon.id == "chaotic_crossbow" && ammo.id.contains("_bolts")) {
            return true
        }
        // Brutal arrows need the composite bow
        // https://runescape.wiki/w/Brutal_arrow?oldid=3586733
        if (weapon.id == "ogre_bow" && ammo.id != "ogre_arrow") {
            return false
        }
        // https://runescape.wiki/w/Zanik%27s_crossbow?oldid=3800553
        if (weapon.id == "zaniks_crossbow" && ammo.id.endsWith("_bolts_e")) {
            return false
        }
        if (weapon.id.startsWith("bow_class_") && ammo.id != weapon.id.replace("bow_", "arrows_")) {
            return false
        }
        return group != null && group.itemList("items").contains(ammo.id)
    }

    /**
     * The level needed to wear [item] or to use it, as some only have one or the other
     */
    private fun rangedLevel(item: Item): Int {
        val use: Int = item.def["secondary_use_level", 1]
        for (i in 1..6) {
            val skill: Int = item.def.getOrNull("equip_skill_$i") ?: break
            if (Skill.all[skill] == Skill.Ranged) {
                return maxOf(use, item.def["equip_level_$i", 1])
            }
        }
        return use
    }
}
