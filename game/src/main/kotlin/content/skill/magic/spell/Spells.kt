package content.skill.magic.spell

import content.area.wilderness.inMultiCombat
import content.entity.combat.Target
import content.entity.combat.hit.directHit
import content.skill.magic.book.ancient.applyIceFreeze
import content.skill.melee.weapon.multiTargets
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.SoundDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.type.random
import kotlin.random.nextInt

class Spells(val sounds: SoundDefinitions) : Script {

    init {
        combatDamage(handler = ::damage)
        npcCombatDamage(handler = ::damage)

        combatAttack("magic") { (target, damage, type, weapon, spell) ->
            if (!target.inMultiCombat || damage <= 0) {
                return@combatAttack
            }
            if (spell.endsWith("_burst") || spell.endsWith("_barrage")) {
                val targets = multiTargets(this, target, 9)
                for (targ in targets) {
                    if (!Target.attackable(this, targ, message = false)) continue
                    val before = targ.levels.get(Skill.Constitution)
                    targ.directHit(this, random.nextInt(0..damage), type, weapon, spell)
                    applyIceFreeze(targ, before - targ.levels.get(Skill.Constitution), spell)
                }
            }
        }
    }

    fun damage(character: Character, it: CombatDamage) {
        val spell = it.spell
        if (spell.isBlank()) {
            return
        }
        // Spells can hit for zero without splashing https://runescape.wiki/w/Magic?oldid=3831146#Combat_spells
        // Npc attacks reuse the spell for their name, only actual spells splash
        val splash = it.damage < 0 && Rows.getOrNull("spells.$spell") != null
        val sound = when {
            !splash -> "${spell}_impact"
            sounds.contains("${spell}_splash") -> "${spell}_splash"
            else -> "spell_splash"
        }
        character.gfx(if (splash) "spell_splash" else "${spell}_impact")
        character.sound(sound)
        it.source.sound(sound)
    }
}
