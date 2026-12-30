package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import content.area.wilderness.wildernessLevel
import content.bot.BotTeam.Companion.teamedWith
import content.bot.isBot
import content.entity.combat.underAttack
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Whether [other] is the player [this] was told to hunt
 */
fun Character.hunts(other: Character): Boolean = bountyWorld && this is Player && other is Player && get<String>("bounty_target") == other.accountName

/**
 * Pairs up players who spend time in the Wilderness to hunt each other
 * https://web.archive.org/web/20090819003739/http://www.runescape.com/kbase/guid/pvp_worlds
 */
class BountyTargets : Script {

    private val full = 60
    private val half = 30

    // Time spent in safe areas is counted every ten ticks
    private val safeLimit = 100

    init {
        playerSpawn {
            if (!bountyHunter) {
                return@playerSpawn
            }
            resume()
            showPanel()
            timeSafety()
        }

        playerDespawn {
            val target = target(this) ?: return@playerDespawn
            if (isBot && target.isBot) {
                // Bots don't wait for each other
                clear("bounty_target")
                abandoned(target)
                return@playerDespawn
            }
            target.start("bounty_target_away", target["bounty_target_patience", TimeUnit.MINUTES.toTicks(10)])
            clearArrow(target)
            showTarget(target)
            target.message("Your target has logged out. You will lose them if they don't return within 10 minutes.") // TODO proper message
        }

        interfaceRefresh("bounty_hunter_target") { id ->
            interfaces.sendText(id, "name", targetName())
        }

        interfaceRefresh("wilderness_skull") { id ->
            interfaces.sendVisibility(id, "target", bountyWorld)
            interfaces.sendText(id, "target_name", targetName())
        }

        // Every overlay takes the place of the panel
        interfaceClosed("*") { id ->
            if (bountyWorld && id != "bounty_hunter_target" && InterfaceDefinitions.getOrNull(id)?.type == "overlay") {
                showPanel()
            }
        }

        // Fading in is left open once finished
        interfaceOpened("fade_in") {
            if (bountyWorld) {
                softTimers.start("bounty_panel")
            }
        }

        timerStart("bounty_panel") { 3 }

        timerTick("bounty_panel") {
            if (interfaces.contains("fade_in")) {
                showPanel()
            }
            Timer.CANCEL
        }

        variableSet("bounty_target") { _, _, _ ->
            showTarget(this)
            clearArrow(this)
        }

        moved {
            // Dying stops the timer without always leaving the Wilderness
            timeSafety()
            val target = target(this) ?: return@moved
            point(this, target)
            point(target, this)
        }

        variableSet("in_wilderness") { _, _, _ ->
            timeSafety()
        }

        timerStart("bounty_safe") { 10 }

        // Leaving and coming back doesn't start the ten minutes over
        timerTick("bounty_safe") {
            if (!contains("bounty_target")) {
                return@timerTick Timer.CANCEL
            }
            val spent = inc("bounty_safe_time")
            if (spent >= safeLimit) {
                target(this)?.let { abandoned(it) }
                clear("bounty_target")
                clear("bounty_bullseye")
                message("You spent too long in safe areas and have lost your target.") // TODO proper message
                return@timerTick Timer.CANCEL
            }
            if (spent % 10 == 0) {
                val minutes = (safeLimit - spent) / 10
                message("You will lose your target after another $minutes ${"minute".plural(minutes)} in safe areas.") // TODO proper message
            }
            Timer.CONTINUE
        }

        timerTick("bounty_minute") {
            if (contains("bounty_target") && target(this) == null && !hasClock("bounty_target_away")) {
                abandoned(this)
            }
            if (wildernessLevel > 0) {
                // Footage from 2010 shows it filling up further while hunting a target
                inc("bounty_bullseye", max = full)
                findTarget()
            }
            Timer.CONTINUE
        }
    }

    /**
     * Not at fault for losing their target so they'll be given another as soon as there is one
     */
    private fun abandoned(player: Player) {
        player.message("Your target is no longer hunting you, you will be given a new one soon.") // TODO proper message
        player.clear("bounty_target")
        player["bounty_bullseye"] = full
    }

    private fun Player.timeSafety() {
        if (inWilderness) {
            softTimers.stop("bounty_safe")
        } else if (bountyWorld && contains("bounty_target")) {
            softTimers.startIfAbsent("bounty_safe")
        }
    }

    private fun Player.showPanel() {
        if (!isBot && !inWilderness && !contains("logged_out")) {
            open("bounty_hunter_target")
        }
    }

    private fun target(player: Player): Player? {
        if (!bountyWorld) {
            return null
        }
        return Players.findByAccount(player["bounty_target"] ?: return null)?.takeIf { !it.contains("logged_out") }
    }

    /**
     * Carry on with the same target as long as they still wait for the player
     */
    private fun Player.resume() {
        val target = target(this)
        if (target != null && target.hunts(this)) {
            target["bounty_target_patience"] = target.remaining("bounty_target_away").coerceAtLeast(0)
            target.stop("bounty_target_away")
            target.message("Your target has returned.") // TODO proper message
            showTarget(target)
            point(this, target)
            point(target, this)
        } else if (contains("bounty_target")) {
            clear("bounty_target")
            clear("bounty_bullseye")
        }
    }

    private fun Player.findTarget() {
        if (!available(this)) {
            return
        }
        // Takes anything from a few minutes up to an hour in total, more likely the fuller the bullseye
        if (random.nextInt(half) > get("bounty_bullseye", 0) - half) {
            return
        }
        val target = closest { available(it) && it.isBot == isBot }
            // Bots make up for a lack of players, giving up on each other for one
            ?: closest { !isBot && it.isBot && available(it) }
            ?: closest { !isBot && it.isBot && huntsBot(it) }?.also { bot -> target(bot)?.let(::abandoned) }
            ?: return
        pair(this, target)
        pair(target, this)
        point(this, target)
        point(target, this)
    }

    private fun Player.closest(predicate: (Player) -> Boolean): Player? = Players
        .filter { it != this && !teamedWith(it) && abs(it.combatLevel - combatLevel) <= 5 && predicate(it) }
        .minByOrNull { abs(it.combatLevel - combatLevel) }

    private fun huntsBot(player: Player) = player.inWilderness && !player.dead && !player.underAttack && target(player)?.isBot == true

    /**
     * Bots who logged out to escape would otherwise be hunted by the same one again
     */
    private fun available(player: Player) = player.bountyHunter && player.inWilderness && !player.dead && !player.contains("bounty_target") && player["bounty_bullseye", 0] >= half && !player.hasClock("bot_logged_out")

    private fun pair(player: Player, target: Player) {
        player["bounty_target"] = target.accountName
        player.clear("bounty_safe_time")
        player.clear("bounty_target_patience")
        player.message("You've been given a target: ${target.name}.") // TODO proper message
    }

    /**
     * Point an arrow over the head of a nearby target or towards one out of sight
     */
    private fun point(player: Player, target: Player) {
        if (player.isBot) {
            return
        }
        val visible = player.tile.within(target.tile, 14)
        if (visible && player["bounty_target_visible", false]) {
            return
        }
        player["bounty_target_visible"] = visible
        if (visible) {
            player.clearHint(HintType.TILE)
            player.markHint(target)
        } else {
            player.clearHint(HintType.PLAYER)
            player.markHint(target.tile)
        }
    }

    private fun clearArrow(player: Player) {
        player.clear("bounty_target_visible")
        player.clearHint(HintType.PLAYER)
        player.clearHint(HintType.TILE)
    }

    private fun showTarget(player: Player) {
        player.interfaces.sendText("bounty_hunter_target", "name", player.targetName())
        player.interfaces.sendText("wilderness_skull", "target_name", player.targetName())
    }

    private fun Player.targetName(): String {
        if (!contains("bounty_target")) {
            return "None"
        }
        return target(this)?.name ?: "(Is Away)"
    }
}
