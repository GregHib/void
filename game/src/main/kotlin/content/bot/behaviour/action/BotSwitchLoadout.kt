package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.activity.BotActivity
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.condition.Condition
import content.bot.behaviour.loadout.Loadout
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.entity.combat.underAttack
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.entity.player.combat.special.specialAttack
import content.skill.melee.weapon.fightStyle
import content.skill.prayer.praying
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Reactive action for hybrid PvP bots: swap the worn kit between the activity's bound [Loadout]
 * and the loadouts it lists in [Loadout.swaps]. Two safety rails:
 * 1. Change-trigger — short-circuits when the bot is already on (or transitioning into) the target.
 * 2. Cooldown — stamps `last_loadout_swap_tick` and gates new swaps for [cooldown] ticks.
 *
 * Target resolution:
 * - Explicit: `to = "pvp_dangerous_hybrid_magic"` always picks the loadout with that id.
 * - Auto-counter: `counter_attacker = true` reads `incomingAttackStyle` and picks the loadout whose
 *   [Loadout.style] counters it from the OSRS combat triangle (melee→magic, ranged→melee, magic→ranged).
 *   If there's no loadout for the counter style (e.g. a melee/magic-only hybrid hit by magic looks
 *   for "ranged"), falls back to the "melee" loadout so the bot still moves to a defensive kit.
 * - Exploit: `exploit_target = true` attacks with whatever the target isn't ready for, magic to freeze them
 *   whenever that's possible and otherwise the first style they aren't praying against.
 *
 * Once the rails clear, delegates to [BotSwitchSetup] for the per-slot equip (up to
 * [swapsPerTick] slots committed per tick). When the target loadout declares an
 * `autocast` spell, that autocast is bound on entry so subsequent attacks fire the spell.
 */
data class BotSwitchLoadout(
    val to: String? = null,
    val counterAttacker: Boolean = false,
    val condition: Condition? = null,
    val cooldown: Int = 3,
    val swapsPerTick: Int = 1,
    val exploitTarget: Boolean = false,
) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (condition != null && !condition.check(player)) return BehaviourState.Success

        val activity = frame.behaviour as? BotActivity ?: return BehaviourState.Success
        val bound = LoadoutDefinitions.getOrNull(activity.boundLoadout ?: return BehaviourState.Success) ?: return BehaviourState.Success
        if (bound.swaps.isEmpty()) return BehaviourState.Success
        val options = listOf(bound) + bound.swaps.map(LoadoutDefinitions::get)

        // Would put away the weapon a special attack was queued for, which is only worth it if it can't reach
        if ((exploitTarget || counterAttacker) && player.specialAttack && !stuck(player)) return BehaviourState.Success
        val target = if (exploitTarget) {
            exploit(player, bound, options) ?: return BehaviourState.Success
        } else if (counterAttacker) {
            val style = bot.combatContext?.incomingAttackStyle ?: return BehaviourState.Success
            val counter = COUNTERS[style] ?: return BehaviourState.Success
            options.firstOrNull { it.style == counter } ?: options.firstOrNull { it.style == COUNTER_FALLBACK } ?: return BehaviourState.Success
        } else {
            options.firstOrNull { it.id == to } ?: return BehaviourState.Success
        }
        val resolved = target.id

        val current = player["current_loadout", bound.id]
        if (current == resolved) {
            return equip(bot, world, frame, target)
        }

        val last = player["last_loadout_swap_tick", -10_000]
        if (GameLoop.tick - last <= cooldown) return BehaviourState.Success

        if (exploitTarget) {
            player.specialAttack = false
        }
        player["current_loadout"] = resolved
        player["last_loadout_swap_tick"] = GameLoop.tick
        return equip(bot, world, frame, target)
    }

    private fun equip(bot: Bot, world: BotWorld, frame: BehaviourFrame, target: Loadout): BehaviourState {
        val state = BotSwitchSetup(target.equipment.items, condition = null, maxPerTick = swapsPerTick).update(bot, world, frame)
        // Changing weapon clears the spell, they'd hit with the staff first if it wasn't chosen afterwards
        ensureAutocast(bot.player, spell(bot.player, target))
        return state
    }

    /**
     * The best spell of [loadout] which [player] can cast right now, Saradomin brews lower magic below what it needs
     */
    private fun spell(player: Player, loadout: Loadout): String? {
        val spells = ICE_SPELLS.dropWhile { it != loadout.autocast }.ifEmpty { return loadout.autocast }
        return spells.firstOrNull { BotCastSpell.castable(player, ANCIENT_SPELLBOOK, it) }
    }

    private fun exploit(player: Player, bound: Loadout, loadouts: List<Loadout>): Loadout? {
        // Running away is safest in the armour they set out with
        val target = player.combatTarget() ?: return if (player.underAttack) bound else null
        val options = loadouts.filter { it.style != "magic" || spell(player, it) != null }
        val magic = options.firstOrNull { it.style == "magic" }
        // Whoever fights with magic resists it best and doesn't need to come closer
        val freezable = !target.frozen && !target.frozenImmune && target.fightStyle != "magic"
        if (magic != null && freezable && !protected(target, "magic")) {
            // Robes don't protect much so freezing is only tried for a while at a time
            val ticks = GameLoop.tick - player["last_loadout_swap_tick", -10_000]
            if (if (player["current_loadout", bound.id] == magic.id) ticks <= FREEZE_TICKS else ticks > FREEZE_INTERVAL) {
                return magic
            }
        }
        // Nor is there a reason to walk back up to a melee fighter who's frozen
        val stuck = stuck(player) || (target.frozen && target.fightStyle == "melee")
        // Robes don't stop arrows and metal armour doesn't stop spells
        val styles = if (target.fightStyle == "magic") listOf("melee", "ranged", "magic") else listOf("melee", "magic", "ranged")
        return (listOfNotNull(bound.style) + styles).firstNotNullOfOrNull { style ->
            if (protected(target, style) || (stuck && style == "melee")) null else options.firstOrNull { it.style == style }
        } ?: options.firstOrNull { it.style == "melee" && !stuck(player) && !protected(target, "melee") } ?: bound.takeIf { options.none { it.id == player["current_loadout", bound.id] } }
    }

    /**
     * Whether [player] is frozen where they can't get next to the player they're fighting
     */
    private fun stuck(player: Player): Boolean {
        val target = player.combatTarget() ?: return false
        return player.frozen && player.tile.distanceTo(target.tile) > 1
    }

    private fun protected(target: Player, style: String): Boolean {
        val type = if (style == "ranged") "missiles" else style
        return target.praying("protect_from_$type") || target.praying("deflect_$type")
    }

    companion object {
        private val ICE_SPELLS = listOf("ice_barrage", "ice_blitz", "ice_burst", "ice_rush")
        private const val FREEZE_TICKS = 10
        private const val FREEZE_INTERVAL = 15

        // Combat triangle: each style is countered by the one that beats it.
        // melee > ranged > magic > melee (cycle). Bot picks counter to attacker's style.
        private val COUNTERS = mapOf(
            "melee" to "magic",
            "ranged" to "melee",
            "magic" to "ranged",
        )
        private const val COUNTER_FALLBACK = "melee"
    }
}
