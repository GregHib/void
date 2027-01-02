package content.skill.melee.weapon.special

import content.entity.combat.hit.Damage
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.player.combat.special.specialAttack
import content.minigame.barbarian_assault.penanceWave
import content.skill.melee.weapon.Weapon
import content.skill.melee.weapon.weapon
import content.skill.summoning.isFamiliar
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatAttack
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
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
                reap(this, target)
                return@specialAttack
            }
            hit(target)
        }
    }

    private fun reap(player: Player, target: Character) {
        val left = target.levels.get(Skill.Constitution)
        if (target !is NPC) {
            player.hit(target, damage = left / 3)
            return
        }
        // Large hits are partly absorbed, which would leave it alive
        val type = Weapon.type(player, player.weapon)
        val damage = Damage.modify(player, target, type, left, player.weapon, "", special = true).coerceAtMost(left)
        CombatApi.attack(player, CombatAttack(target, damage, type, player.weapon, "", true, 0))
        target.queue("hit") {
            directHit(player, damage, "instant_kill")
        }
    }

    /**
     * "Not including bosses, summoning familiars, or creatures that must be killed in a specific way"
     */
    private fun reapable(target: Character) = target !is NPC || !target.isFamiliar && !target.def.contains("immune_death") && !target.def.contains("damage_cap") && target.penanceWave == null

    companion object {
        private const val MAXIMUM_LEVEL = 50
        private const val CHANCE = 11 // "Out of 34 special attacks, 3 were successful" https://runescape.wiki/w/Talk:Penance_trident?oldid=4293378
    }
}
