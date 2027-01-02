package content.skill.prayer.active

import content.entity.combat.hit.hit
import content.skill.prayer.Prayer
import content.skill.prayer.PrayerApi
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.config.PrayerDefinition
import world.gregs.voidps.engine.data.definition.PrayerDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.type.random

class PrayerBonus(val definitions: PrayerDefinitions) :
    Script,
    PrayerApi {

    init {
        prayerStart { prayer ->
            val definition = definitions.getOrNull(prayer) ?: return@prayerStart
            val zealots = zealotsBonus(definition)
            for ((bonus, value) in definition.bonuses) {
                set("base_${bonus}_bonus", get("base_${bonus}_bonus", 0) + value)
                set("zealots_${bonus}_bonus", get("zealots_${bonus}_bonus", 0) + zealots)
            }
        }

        prayerStop { prayer ->
            val definition = definitions.getOrNull(prayer) ?: return@prayerStop
            val zealots = zealotsBonus(definition)
            for ((bonus, value) in definition.bonuses) {
                set("base_${bonus}_bonus", get("base_${bonus}_bonus", 0) - value)
                set("zealots_${bonus}_bonus", get("zealots_${bonus}_bonus", 0) - zealots)
            }
        }

        combatAttack(handler = ::attack)
        npcCombatAttack(handler = ::attack)
    }

    /**
     * Percent the amulet of zealots adds to a prayer, nothing for those which boost several stats
     * https://runescape.wiki/w/Amulet_of_zealots?oldid=3913734
     */
    private fun zealotsBonus(definition: PrayerDefinition): Int = if (definition.bonuses.keys.distinctBy { it.substringBefore("_") }.size == 1) 5 else 0

    fun attack(source: Character, attack: world.gregs.voidps.engine.entity.character.mode.combat.CombatAttack) {
        val (target, _, type) = attack
        val delay = attack.delay
        if (!Prayer.usingDeflectPrayer(source, target, type)) {
            return
        }
        // Striking back from Stealing Creation's fog would give a hiding player away
        if (target["stealing_creation_fog", false]) {
            return
        }
        val damage = target["protected_damage", 0]
        if (damage > 0) {
            target.anim("deflect", delay)
            target.gfx("deflect_$type", delay)
            if (random.nextDouble() >= 0.4) {
                target.hit(target = source, offensiveType = "deflect", delay = delay, spell = "", damage = (damage * 0.10).toInt())
            }
        }
    }
}
