package content.entity.player.combat.special

import content.entity.combat.hit.hit
import content.skill.melee.weapon.weapon
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class SpecialAttacks : Script {

    init {
        variableSet("special_attack") { _, from, to ->
            if (to == true && from != true) {
                val blocked: String? = get("no_special_message")
                if (blocked != null) {
                    message(blocked)
                    specialAttack = false
                    return@variableSet
                }
                val id: String = weapon.def.getOrNull("special") ?: return@variableSet
                if (!CombatApi.prepareSpec(this, id)) {
                    specialAttack = false
                }
            }
        }

        // https://github.com/LostCityRS/Content/blob/a922d4220611f13384058fed2843c512cd06cca1/scripts/player/scripts/equip.rs2
        slotChanged("worn_equipment", EquipSlot.Weapon) {
            // Using up thrown weapons or degrading isn't a change of weapon
            if (it.item.id == it.fromItem.id || it.item.id == it.fromItem.def.getOrNull("degrade")) {
                return@slotChanged
            }
            specialAttack = false
        }

        specialAttackPrepare("*") {
            SpecialAttack.hasEnergy(this)
        }

        specialAttack { target, id ->
            anim("${id}_special")
            gfx("${id}_special")
            sound("${id}_special")
            val damage = hit(target)
            if (damage >= 0) {
                target.gfx("${id}_impact")
            }
            CombatApi.damageSpec(this, target, id, damage)
        }
    }
}
