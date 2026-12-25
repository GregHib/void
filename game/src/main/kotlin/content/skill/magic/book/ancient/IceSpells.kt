package content.skill.magic.book.ancient

import content.entity.effect.freeze
import content.entity.effect.frozen
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatAttack

class IceSpells : Script {

    init {
        combatAttack("magic", handler = ::attack)
    }

    fun attack(source: Character, attack: CombatAttack) {
        val (target, damage, _, _, spell) = attack
        if (damage <= 0 || !spell.startsWith("ice_")) {
            return
        }
        val ticks = Tables.int("spells.$spell.freeze_ticks")
        if (ticks <= 0) {
            return
        }
        val wasAlreadyFrozen = target.frozen
        val applied = source.freeze(target, ticks)
        if (applied && !wasAlreadyFrozen) {
            target["just_frozen"] = true
        }
    }
}
