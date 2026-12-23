package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.entity.combat.hit.hit
import content.entity.effect.freeze
import content.entity.effect.toxin.poison
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * Shielded until Nex calls on them, when they start to fight with their own element's barrage
 * https://runescape.wiki/w/Fumus?oldid=3755465
 */
class NexMages : Script {

    private val spells = mapOf("fumus" to "smoke", "umbra" to "shadow", "cruor" to "blood", "glacies" to "ice")

    init {
        npcSpawn("fumus,umbra,cruor,glacies") {
            softTimers.start("nex_mage")
        }

        npcTimerStart("nex_mage") { 2 }

        npcTimerTick("nex_mage") {
            if (!dead && get("nex_exposed", false) && mode is EmptyMode) {
                players().filter { it.tile.within(tile, 12) }.randomOrNull(random)?.let { interactPlayer(it, "Attack") }
            }
            Timer.CONTINUE
        }

        npcAttack("nex_mage", "magic") { target ->
            val spell = spells.getValue(id)
            val delay = shoot("nex_${spell}_travel", target)
            val damage = hit(target, offensiveType = "magic", delay = delay, damage = random.nextInt(165))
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
