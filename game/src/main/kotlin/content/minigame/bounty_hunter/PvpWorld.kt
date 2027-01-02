package content.minigame.bounty_hunter

import content.bot.isBot
import content.entity.combat.target
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Direction
import java.util.concurrent.TimeUnit

/**
 * Whether this server is a PvP world
 */
val pvpWorld: Boolean
    get() = Settings["world.pvp", false]

/**
 * Whether [this] is in one of the busiest places of a PvP world, or in the Wilderness of a bounty world
 */
val Player.inHotZone: Boolean
    get() = if (pvpWorld) get("pvp_zone", "") == "hot" else inDanger

/**
 * Worlds where players can attack each other everywhere but the safe zones
 * https://runescape.wiki/w/PvP_world?oldid=3809701
 * https://runescape.wiki/w/Hot_zone?oldid=3461925
 */
class PvpWorld : Script {

    private val safe = setOf("bank", "safe_zone", "pvp_safe_zone")
    private val hot = setOf("wilderness", "pvp_hot_zone")

    // Instances, minigames and other places which aren't on the surface or below it
    private val elsewhere = 4160 until 8960

    init {
        playerLogin {
            if (pvpWorld && !isBot && !get("pvp_world_introduction", false)) {
                tile = Areas["lumbridge_teleport"].random()
                steps.previous = tile.add(Direction.WEST.delta)
            }
            null
        }

        playerSpawn {
            if (!pvpWorld || isBot) {
                return@playerSpawn
            }
            updateZone()
            protect()
            if (!get("pvp_world_introduction", false)) {
                set("pvp_world_introduction", true)
                message("Welcome to a PvP World. Players can attack you everywhere outside of safe zones.") // TODO proper message
                inventory.add("wilderness_manual_pvp_worlds")
            }
        }

        moved {
            if (pvpWorld && !isBot) {
                updateZone()
            }
        }

        teleportLand("*") {
            if (pvpWorld && !isBot) {
                protect()
            }
        }

        combatStart { target ->
            if (target is Player) {
                stop("pvp_protection")
            }
        }
    }

    private fun Player.updateZone() {
        val zone = zone()
        if (zone == null) {
            clear("pvp_zone")
        } else {
            set("pvp_zone", zone)
        }
    }

    /**
     * @return null when safe
     */
    private fun Player.zone(): String? {
        if (Instances.reserved(tile.region) || contains("random_event") && !contains("random_event_in_place")) {
            return null
        }
        val tags = Areas.get(tile.zone).filter { tile in it.area }.flatMap { it.tags }
        return when {
            tags.any { it in safe } -> null
            tags.any { it in hot } -> "hot"
            tile.y in elsewhere -> null
            else -> "normal"
        }
    }

    /**
     * Arriving players can't be attacked for a few seconds unless it happens too often, how often isn't known
     */
    private fun Player.protect() {
        if (hasClock("pvp_protection_used")) {
            return
        }
        start("pvp_protection", TimeUnit.SECONDS.toTicks(5))
        start("pvp_protection_used", TimeUnit.SECONDS.toTicks(30))
    }
}
