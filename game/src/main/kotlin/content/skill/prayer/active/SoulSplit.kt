package content.skill.prayer.active

import content.entity.proj.shoot
import content.skill.prayer.praying
import content.skill.summoning.isFamiliar
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.*

class SoulSplit : Script {

    private var hits = 0

    init {
        combatAttack { (target, damage, type) ->
            if (!usingSoulSplit(this) || damage < 5 || type == "deflect" || type == "cannon" || target.isFamiliar) {
                return@combatAttack
            }
            val time = shoot("soul_split", target, height = 10, endHeight = 10)
            target.gfx("soul_split_impact", time)
            // Named uniquely so that hits landing together are all healed from
            World.queue("soul_split_${hits++}", CLIENT_TICKS.toTicks(time)) {
                heal(this, target, damage)
            }
        }
    }

    private fun heal(player: Player, target: Character, damage: Int) {
        if (player.dead) {
            return
        }
        var heal = if (target is Player) 0.4 else 0.2
        if (target.dead) {
            heal += 0.05
        }
        player.levels.restore(Skill.Constitution, (damage * heal).toInt())
        if (damage >= 50) {
            target.levels.drain(Skill.Prayer, damage / 50)
        }
        target.shoot("soul_split", player, height = 10, endHeight = 10)
    }

    fun usingSoulSplit(player: Player) = player.praying("soul_split") && player.levels.getOffset(Skill.Constitution) < 0
}
