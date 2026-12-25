package content.bot.behaviour.condition

import content.entity.combat.target
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Checks [child] against the player being fought instead of the bot itself, e.g.
 * `target = { praying = { id = "protect_from_melee" } }`. Fails when not fighting a player.
 */
data class BotTarget(val child: Condition) : Condition(child.priority) {
    override fun keys(): Set<String> = emptySet()
    override fun events(): Set<String> = emptySet()
    override fun check(player: Player): Boolean {
        val target = player.combatTarget() ?: return false
        return child.check(target)
    }

    companion object {
        /**
         * The player being attacked, both while moving into range and once combat has started
         */
        fun Player.combatTarget(): Player? = when (val mode = mode) {
            is PlayerOnPlayerInteract -> mode.target
            is CombatMovement -> target as? Player
            else -> null
        }
    }
}
