package content.skill.constitution.food

import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.random

class PurpleSweets : Script {

    init {
        consumed("purple_sweets") { _, _ ->
            // Heals 10, 20 or 30 in total
            levels.restore(Skill.Constitution, random.nextInt(3) * 10)
            runEnergy += (MAX_RUN_ENERGY / 100) * 20
        }
    }
}
