package content.bot.behaviour.perception

import content.bot.Bot
import content.bot.BotMetrics
import content.bot.behaviour.condition.Condition
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.target
import content.entity.combat.underAttack
import content.minigame.castle_wars.CastleWars
import content.skill.melee.weapon.Weapon
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players

class BotCombatContext(
    val incomingAttackStyle: String?,
    private var scan: Map<Int, List<Player>>? = null,
    /**
     * [incomingAttackStyle] a tick ago
     */
    val previousAttackStyle: String? = null,
    private val spiralScanner: () -> Map<Int, List<Player>>,
) {
    /**
     * Holds the spiral-scan output. Only built the first time [enemiesByTile] is read. Reactive
     * actions that don't touch this field (e.g. BotAttackerStyle) pay nothing for the scan.
     */
    val enemiesByTile: Map<Int, List<Player>>
        get() {
            val cached = scan
            if (cached != null) {
                return cached
            }
            val fresh = spiralScanner.invoke()
            scan = fresh
            return fresh
        }

    /**
     * Whether any enemy in the scan matches [filter], lets target searches skip spiralling over every tile when there's nothing to find
     */
    fun hasEnemy(filter: Condition? = null): Boolean {
        for (enemies in enemiesByTile.values) {
            for (enemy in enemies) {
                if (filter == null || filter.check(enemy)) {
                    return true
                }
            }
        }
        return false
    }

    companion object {
        private const val DEFAULT_RADIUS = 15

        /**
         * Builds the cheap part of the context immediately and defers the spiral scan to first access
         * of [BotCombatContext.enemiesByTile]. Reactive actions that only need
         * [BotCombatContext.incomingAttackStyle] pay nothing for the scan.
         */
        operator fun invoke(bot: Bot, radius: Int = DEFAULT_RADIUS): BotCombatContext {
            val player = bot.player
            val attacker = if (player.underAttack) incomingAttacker(player) else null
            return BotCombatContext(
                incomingAttackStyle = attacker?.let { categorize(it) },
                previousAttackStyle = bot.combatContext?.incomingAttackStyle,
                spiralScanner = { scan(player, radius) },
            )
        }

        /**
         * [Character.attacker] is only set in single combat, so in multi-combat areas (Castle Wars) the most recent
         * player in [Character.attackers] who is still targeting [player] is used instead.
         */
        private fun incomingAttacker(player: Player): Player? {
            (player.attacker as? Player)?.let { return it }
            val attackers = player.attackers
            for (i in attackers.indices.reversed()) {
                val other = attackers[i] as? Player ?: continue
                if (!other.dead && other.target == player) {
                    return other
                }
            }
            return null
        }

        private fun scan(player: Player, radius: Int): Map<Int, List<Player>> {
            BotMetrics.incScans()
            val byTile = mutableMapOf<Int, MutableList<Player>>()
            if (!Target.canAttackPlayers(player)) {
                return byTile
            }
            val team = Target.alliedTeam(player)
            Players.forEachInRadius(player.tile, radius) { other ->
                if (other === player || other.dead || player.get<Bot>("bot")?.ignores(other) == true) {
                    return@forEachInRadius
                }
                if (team != null && CastleWars.playingTeam(other) == team) {
                    return@forEachInRadius
                }
                if (Target.attackable(player, other, message = false)) {
                    byTile.getOrPut(other.tile.id) { mutableListOf() }.add(other)
                }
            }
            return byTile
        }

        private fun categorize(attacker: Player): String? = when (Weapon.type(attacker)) {
            "melee" -> "melee"
            "range" -> "ranged"
            "magic" -> "magic"
            else -> null
        }
    }
}
