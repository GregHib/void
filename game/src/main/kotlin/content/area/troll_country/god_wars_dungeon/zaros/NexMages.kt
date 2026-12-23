package content.area.troll_country.god_wars_dungeon.zaros

import content.entity.combat.hit.Damage
import content.entity.combat.hit.hit
import content.entity.effect.freeze
import content.entity.effect.toxin.poison
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.skill.Skill

/**
 * Shielded until Nex calls on them, when they start to fight with their own element's barrage
 * https://runescape.wiki/w/Fumus?oldid=3755465
 */
class NexMages : Script {

    private val spells = mapOf("fumus" to "smoke", "umbra" to "shadow", "cruor" to "blood", "glacies" to "ice")

    init {
        npcAttack("nex_mage", "magic") { target ->
            val spell = spells.getValue(id)
            val delay = shoot("nex_${spell}_travel", target)
            val damage = hit(target, offensiveType = "magic", delay = delay, damage = Damage.roll(this, target, "magic", range = 0..164))
            if (damage <= 0) {
                return@npcAttack
            }
            target.gfx("${spell}_barrage_impact", delay)
            when (spell) {
                "smoke" -> poison(target, 88)
                "shadow" -> target.levels.drain(Skill.Attack, multiplier = 0.15)
                "blood" -> levels.restore(Skill.Constitution, damage / 4)
                "ice" -> freeze(target, 8)
            }
        }
    }
}
