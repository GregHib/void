package content.skill.melee.weapon.special

import content.entity.combat.hit.hit
import content.entity.player.combat.special.specialAttack
import content.skill.melee.weapon.weapon
import content.skill.summoning.isFamiliar
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.random

/**
 * Reap has a chance of killing anything weak outright, or of taking a third of what's left of a player
 * https://runescape.wiki/w/Penance_trident?oldid=4831937
 */
class PenanceTrident : Script {
    init {
        combatPrepare("melee") { target ->
            if (specialAttack && weapon.def["special", ""] == "reap" && target is NPC && target.def.combat >= MAXIMUM_LEVEL) {
                // "No special attack energy is drained"
                message("The Penance Trident only works on foes with a Combat Level less than 50.")
                specialAttack = false
            }
            true
        }

        specialAttack("reap") { target, _ ->
            anim("penance_trident_special")
            if (random.nextInt(CHANCE) == 0 && reapable(target)) {
                val left = target.levels.get(Skill.Constitution)
                hit(target, damage = if (target is NPC) left else left / 3)
                return@specialAttack
            }
            hit(target)
        }
    }

    /**
     * "Not including bosses, summoning familiars, or creatures that must be killed in a specific way"
     */
    private fun reapable(target: Character) = target !is NPC || !target.isFamiliar && !target.def.contains("immune_death") && !target.def.contains("damage_cap")

    companion object {
        private const val MAXIMUM_LEVEL = 50
        private const val CHANCE = 4 // Only said to be "a chance", guessed
    }
}
