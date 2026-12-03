package content.minigame.castle_wars

import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

/**
 * The lobby's orb lets players who aren't in a game watch the arena through the camera
 */
class CastleWarsViewingOrb : Script {
    init {
        objectOperate("Use", "viewing_orb_castle_wars") {
            if (contains("castle_wars_team")) {
                message("You can't use the orb while you're in a game.")
                return@objectOperate
            }
            try {
                while (true) {
                    var looking = false
                    choice("Where would you like to look?") {
                        for ((name, view) in views) {
                            option(name) {
                                looking = true
                                look(view)
                            }
                        }
                        option("Stop looking.")
                    }
                    if (!looking) {
                        break
                    }
                }
            } finally {
                clear("castle_wars_orb")
                clearCamera()
            }
        }
    }

    private fun Player.look(view: View) {
        set("castle_wars_orb", true)
        moveCamera(view.camera, 1800)
        turnCamera(view.target, 0)
    }

    private class View(val camera: Tile, val target: Tile)

    companion object {
        private val views = linkedMapOf(
            "Saradomin's base." to View(Tile(2434, 3072), Tile(2427, 3080)),
            "Zamorak's base." to View(Tile(2365, 3136), Tile(2372, 3127)),
            "The middle of the arena." to View(Tile(2406, 3096), Tile(2399, 3104)),
        )
    }
}
