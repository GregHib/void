package content.entity.npc.combat.magic

import content.entity.combat.hit.directHit
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.skill.magic.spell.Spell
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class Wizards : Script {

    init {
        npcCondition("not_confused") { target -> Spell.canDrain(target, "confuse") == true }
        npcCondition("not_weakened") { target -> Spell.canDrain(target, "weaken") == true }
        npcCondition("not_cursed") { target -> Spell.canDrain(target, "curse") == true }
        npcCondition("not_vulnerable") { target -> Spell.canDrain(target, "vulnerability") == true }
        npcCondition("not_frozen") { target -> !target.frozen && !target.frozenImmune }

        npcCombatDamage("air_wizard") {
            if (it.spell.startsWith("wind_") && it.spell != "wind_rush") {
                directHit(it.damage, "healed")
                (it.source as? Player)?.set("elementary_medicine_task", true)
            }
        }

        npcCombatDamage("water_wizard") {
            if (it.spell.startsWith("water_")) {
                directHit(it.damage, "healed")
                (it.source as? Player)?.set("elementary_medicine_task", true)
            }
        }

        npcCombatDamage("earth_wizard") {
            if (it.spell.startsWith("earth_")) {
                directHit(it.damage, "healed")
                (it.source as? Player)?.set("elementary_medicine_task", true)
            }
        }

        npcCombatDamage("fire_wizard") {
            if (it.spell.startsWith("fire_")) {
                directHit(it.damage, "healed")
                (it.source as? Player)?.set("elementary_medicine_task", true)
            }
        }
    }
}
