package content.minigame.bounty_hunter

import content.bot.isBot
import content.entity.player.combat.CombatLevel
import content.entity.player.effect.skull
import content.entity.world.music.unlockTrack
import content.quest.instanceOffset
import content.skill.construction.House.Companion.leaveHouse
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.LoginRefusal
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * Whether this server is a bounty world
 */
val bountyWorld: Boolean
    get() = Settings["world.bounty", false]

/**
 * Limits a bounty world to Edgeville, the Grand Exchange, the Monastery and the Wilderness
 * https://runescape.wiki/w/Bounty_Hunter_world?oldid=3825708
 */
class BountyWorld : Script {

    private val bounds = Areas.tagged("bounty_world")
    private val southOfWall = Tile(3087, 3518)

    init {
        playerLogin {
            if (!restricted(this)) {
                return@playerLogin null
            }
            if (CombatLevel.calculateCombatLevel(levels) < 20) {
                return@playerLogin LoginRefusal.COMBAT_LEVEL
            }
            if (outOfBounds(tile)) {
                tile = Areas["edgeville_teleport"].random()
                steps.previous = tile.add(Direction.WEST.delta)
            }
            null
        }

        playerSpawn {
            set("bounty_world", bountyWorld)
            if (restricted(this) && !get("bounty_world_introduction", false)) {
                introduce()
            }
        }

        moved {
            if (!restricted(this) || contains("random_event") || !outOfBounds(original()) || queue.contains("bounty_world_bounds")) {
                return@moved
            }
            // Moving again while the other movement handlers are still running would leave them with the wrong tile
            strongQueue("bounty_world_bounds") {
                if (outOfBounds(original())) {
                    tele(southOfWall)
                }
            }
        }

        teleportDestination { destination ->
            if (!restricted(this) || !outOfBounds(destination)) {
                return@teleportDestination destination
            }
            // Teleporting home has already placed them in their house
            leaveHouse(teleport = false)
            Areas["edgeville_teleport"].random()
        }

        playerDeath {
            if (bountyWorld) {
                it.teleport = Areas["edgeville_teleport"].random()
            }
        }

        variableSet("in_wilderness") { _, _, to ->
            if (!bountyWorld || isBot) {
                return@variableSet
            }
            if (to == true) {
                markSkull()
                softTimers.start("bounty_minute")
            } else {
                softTimers.stop("bounty_minute")
            }
        }

        // Runs while in the Wilderness so only full minutes there count
        timerStart("bounty_minute") { 100 }

        timerTick("bounty_minute") {
            markSkull()
            Timer.CONTINUE
        }
    }

    private fun restricted(player: Player) = bountyWorld && !player.isBot && !player.isAdmin()

    /**
     * Where the player would be outside of an instance
     */
    private fun Player.original() = tile.minus(instanceOffset())

    private fun outOfBounds(tile: Tile) = bounds.none { tile in it.area }

    private fun Player.markSkull() {
        if (!Settings["world.bounty.keepItem", false]) {
            skull()
        }
    }

    private fun Player.introduce() {
        set("bounty_world_introduction", true)
        message("Welcome to a Bounty World. Players can attack you throughout the Wilderness.") // TODO proper message
        inventory.add("wilderness_manual_bounty_worlds")
        for (level in 1..3) {
            unlockTrack("bounty_hunter_level_$level")
        }
    }
}
