package content.bot.behaviour.condition

import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.entity.combat.attackers
import content.entity.combat.underAttack
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory

/**
 * Whether staying would likely end in death. The fewer pieces of food are left compared to how many players are attacking
 * the healthier a bot has to be to keep going, unless the player they're fighting is about to die first.
 */
data class BotLosing(val food: Int = 2, val percent: Int = 50) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        val meals = player.inventory.items.count { it.isNotEmpty() && it.def.options.contains("Eat") }
        val attackers = player.attackers.count { it is Player && !it.dead && it.combatTarget() == player }
        val enough = food * attackers.coerceAtLeast(1)
        if (meals > enough) {
            return false
        }
        val target = player.combatTarget()
        if (target == null && !player.underAttack) {
            // Not worth starting another fight with next to no food
            return true
        }
        val health = percent(player)
        if (target != null && attackers <= 1 && percent(target) <= minOf(FINISH_PERCENT, health)) {
            return false
        }
        return health < percent
    }

    private fun percent(player: Player) = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1)

    private companion object {
        private const val FINISH_PERCENT = 25
    }
}
