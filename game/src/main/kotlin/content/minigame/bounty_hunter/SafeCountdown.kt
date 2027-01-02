package content.minigame.bounty_hunter

import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.target
import content.entity.combat.underAttack
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

/**
 * Whether [this] left the Wilderness, or dangerous part of a PvP world, mid-fight and isn't safe from their attackers yet
 */
val Character.fleeing: Boolean
    get() = hasClock("bounty_fleeing")

/**
 * Whether [this] and [other] can carry on their fight outside the Wilderness
 */
fun Character.finishingFight(other: Character): Boolean = fledFrom(other) || other.fledFrom(this)

/**
 * Whether [this] was just attacked by another player, only single combat areas keep track of one attacker
 */
val Player.attackedByPlayer: Boolean
    get() = underAttack && (attacker is Player || attackers.any { it is Player })

private fun Character.fledFrom(other: Character) = fleeing && get<Set<Character>>("bounty_pursuers")?.contains(other) == true

/**
 * Reaching safety during a fight only becomes safe after ten seconds
 * https://runescape.wiki/w/PvP_world?oldid=3809701#Countdown_timer
 */
class SafeCountdown : Script {

    private val duration = TimeUnit.SECONDS.toTicks(10)

    init {
        playerSpawn {
            if (playerKillingWorld) {
                updateIcons()
            }
        }

        variableSet("in_wilderness") { _, _, to ->
            if (bountyWorld) {
                moved(safe = to != true)
            }
        }

        variableSet("pvp_zone") { _, from, to ->
            if (from == null || to == null) {
                moved(safe = to == null)
            } else {
                updateIcons()
            }
        }

        timerStart("bounty_countdown") {
            start("bounty_fleeing", duration)
            set("bounty_countdown_active", true)
            inc("bounty_countdown_restart")
            duration
        }

        timerTick("bounty_countdown") { Timer.CANCEL }

        timerStop("bounty_countdown") { logout ->
            val pursuers: Set<Player> = remove("bounty_pursuers") ?: emptySet()
            stop("bounty_fleeing")
            for (player in pursuers + this) {
                player.updateAttackOption()
            }
            // Timers are stopped as if logging out on death too
            if (!logout || dead) {
                set("bounty_countdown_active", false)
                updateIcons()
            }
        }
    }

    private fun Player.moved(safe: Boolean) {
        softTimers.stop("bounty_countdown")
        val pursuers = pursuers()
        if (safe && !dead && underAttack && pursuers.isNotEmpty()) {
            set("bounty_pursuers", pursuers)
            softTimers.start("bounty_countdown")
            pursuers.forEach { it.updateAttackOption() }
        }
        updateIcons()
        updateAttackOption()
    }

    /**
     * Bounty targets who interrupted a single combat fight aren't tracked as attackers
     */
    private fun Player.pursuers(): Set<Player> {
        val pursuers = attackers.filterIsInstance<Player>().toMutableSet()
        val hunter = get<String>("bounty_target")?.let { Players.findByAccount(it) }
        if (hunter != null && hunter.target == this) {
            pursuers.add(hunter)
        }
        return pursuers
    }

    private fun Player.updateAttackOption() {
        if (inDanger || Players.any { finishingFight(it) }) {
            options.set(1, "Attack")
        } else {
            options.remove("Attack")
        }
    }

    private fun Player.updateIcons() {
        interfaces.sendVisibility("area_status_icon", "hot_spot", inHotZone)
        interfaces.sendVisibility("area_status_icon", "safe_area", !inDanger && !fleeing)
        interfaces.sendVisibility("area_status_icon", "safe_countdown", fleeing)
        interfaces.sendVisibility("area_status_icon", "safe_countdown_text", fleeing)
    }
}
