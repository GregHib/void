package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import content.bot.isBot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintType
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Whether [other] is the player [this] was told to hunt
 */
fun Character.hunts(other: Character): Boolean = bountyWorld && this is Player && other is Player && get<String>("bounty_target") == other.accountName

/**
 * Pairs up players who spend time in the Wilderness to hunt each other
 * https://runescape.wiki/w/Bounty_Hunter_world?oldid=3825708#Targets
 */
class BountyTargets : Script {

    private val full = 60
    private val half = 30

    init {
        playerSpawn {
            if (!bountyWorld || isBot) {
                return@playerSpawn
            }
            resume()
            if (!inWilderness) {
                open("bounty_hunter_target")
            }
        }

        playerDespawn {
            val target = target(this) ?: return@playerDespawn
            target.start("bounty_target_away", TimeUnit.MINUTES.toTicks(10))
            clearArrow(target)
            target.message("Your target has logged out. You will lose them if they don't return within 10 minutes.") // TODO proper message
        }

        interfaceRefresh("bounty_hunter_target") { id ->
            interfaces.sendText(id, "name", targetName())
        }

        interfaceRefresh("wilderness_skull") { id ->
            interfaces.sendVisibility(id, "target", bountyWorld)
            interfaces.sendText(id, "target_name", targetName())
        }

        interfaceClosed("wilderness_skull") {
            if (bountyWorld && !isBot && !inWilderness && !contains("logged_out")) {
                open("bounty_hunter_target")
            }
        }

        variableSet("bounty_target") { _, _, _ ->
            interfaces.sendText("bounty_hunter_target", "name", targetName())
            interfaces.sendText("wilderness_skull", "target_name", targetName())
            clearArrow(this)
        }

        moved {
            val target = target(this) ?: return@moved
            point(this, target)
            point(target, this)
        }

        timerTick("bounty_minute") {
            if (contains("bounty_target") && target(this) == null && !hasClock("bounty_target_away")) {
                message("Your target didn't return, you will be given a new one soon.") // TODO proper message
                clear("bounty_target")
                set("bounty_bullseye", full)
            }
            if (!contains("bounty_target")) {
                inc("bounty_bullseye", max = full)
                findTarget()
            }
            Timer.CONTINUE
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
            target.stop("bounty_target_away")
            target.message("Your target has returned.") // TODO proper message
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
        // How far apart levels could be isn't known, only that a full bullseye searched wider
        val difference = if (get("bounty_bullseye", 0) >= full) 20 else 10
        val target = Players
            .filter { it != this && available(it) && abs(it.combatLevel - combatLevel) <= difference }
            .minByOrNull { abs(it.combatLevel - combatLevel) }
            ?: return
        pair(this, target)
        pair(target, this)
        point(this, target)
        point(target, this)
    }

    private fun available(player: Player) = !player.isBot && player.inWilderness && !player.dead && !player.contains("bounty_target") && player["bounty_bullseye", 0] >= half

    private fun pair(player: Player, target: Player) {
        player["bounty_target"] = target.accountName
        player.clear("bounty_bullseye")
        player.message("You've been given a target: ${target.name}.") // TODO proper message
    }

    /**
     * Point an arrow over the head of a nearby target or towards one out of sight
     */
    private fun point(player: Player, target: Player) {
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

    private fun Player.targetName(): String {
        val account: String = get("bounty_target") ?: return "None"
        return Players.findByAccount(account)?.name ?: "Offline"
    }
}
