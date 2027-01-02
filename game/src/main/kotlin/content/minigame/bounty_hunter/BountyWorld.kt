package content.minigame.bounty_hunter

import content.bot.isBot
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
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * Whether this server is a bounty world
 */
val bountyWorld: Boolean
    get() = Settings["world.bounty", false]

/**
 * Whether [this] can't leave the parts of the map open in a bounty world
 */
val Player.restrictedToBountyWorld: Boolean
    get() = bountyWorld && !isBot && !isAdmin()

/**
 * Limits a bounty world to Edgeville, the Grand Exchange, the Monastery and the Wilderness
 * https://runescape.wiki/w/Bounty_Hunter_world?oldid=3825708
 * https://web.archive.org/web/20090819003739/http://www.runescape.com/kbase/guid/pvp_worlds
 */
class BountyWorld : Script {

    private val bounds = Areas.tagged("bounty_world")
    private val southOfWall = Tile(3087, 3518)

    init {
        playerLogin {
            if (!restrictedToBountyWorld) {
                return@playerLogin null
            }
            if (outOfBounds(tile)) {
                tile = Areas["edgeville_teleport"].random()
                steps.previous = tile.add(Direction.WEST.delta)
            }
            null
        }

        playerSpawn {
            if (restrictedToBountyWorld && !get("bounty_world_introduction", false)) {
                introduce()
            }
        }

        moved {
            if (!restrictedToBountyWorld || inEventArea() || !outOfBounds(original()) || queue.contains("bounty_world_bounds")) {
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
            if (!restrictedToBountyWorld || !outOfBounds(destination)) {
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
    }

    /**
     * Where the player would be outside of an instance
     */
    private fun Player.original() = tile.minus(instanceOffset())

    private fun Player.inEventArea() = contains("random_event") && !contains("random_event_in_place")

    private fun outOfBounds(tile: Tile) = bounds.none { tile in it.area }

    private fun Player.introduce() {
        set("bounty_world_introduction", true)
        message("Welcome to a Bounty World. Players can attack you throughout the Wilderness.") // TODO proper message
        inventory.add("wilderness_manual_bounty_worlds")
        for (level in 1..3) {
            unlockTrack("bounty_hunter_level_$level")
        }
    }
}
