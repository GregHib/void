package content.minigame.castle_wars

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.type.Tile

/**
 * The lobby's orb lets players who aren't in a game watch the arena.
 *
 * Best guess of how it works; there's little to no evidence of its functionality.
 * https://www.youtube.com/watch?v=dLBJnTF6KS8
 */
class CastleWarsViewingOrb : Script {
    init {
        objectOperate("Use", "viewing_orb_castle_wars") {
            if (contains("castle_wars_team")) {
                message("You can't use the orb while you're in a game.")
                return@objectOperate
            }
            chooseView(0)
        }

        playerDespawn {
            stopLooking()
        }
    }

    private suspend fun Player.chooseView(page: Int) {
        choice("Where would you like to look?") {
            for ((name, view) in views.entries.drop(page * 3).take(3)) {
                option(name) {
                    look(view)
                    chooseView(page)
                }
            }
            if (page == 0) {
                option("More locations.") {
                    chooseView(1)
                }
            } else {
                option("Previous locations.") {
                    chooseView(0)
                }
            }
            option("Cancel") {
                stopLooking()
            }
        }
    }

    private fun Player.look(view: View) {
        if (!contains("castle_wars_orb")) {
            set("castle_wars_orb_return", tile)
            set("castle_wars_orb", true)
            appearance.hidden = true
            transform("shadow_mournings_end_part_2")
            flagAppearance()
            walkTrigger { stopLooking() }
        }
        tele(view.tile, clearInterfaces = false)
        moveCamera(view.tile.add(0, -CAMERA_DISTANCE), CAMERA_HEIGHT)
        turnCamera(view.tile, 0)
    }

    private fun Player.stopLooking() {
        val back: Tile = remove("castle_wars_orb_return") ?: return
        clear("castle_wars_orb")
        appearance.hidden = false
        clearTransform()
        flagAppearance()
        clearWalkTrigger()
        clearCamera()
        tele(back)
    }

    private class View(val tile: Tile)

    companion object {
        private const val CAMERA_DISTANCE = 8
        private const val CAMERA_HEIGHT = 1200

        private val views = linkedMapOf(
            "Saradomin's base." to View(Tile(2416, 3089)),
            "Zamorak's base." to View(Tile(2383, 3118)),
            "Saradomin's bridge." to View(Tile(2407, 3101)),
            "Zamorak's bridge." to View(Tile(2392, 3106)),
            "The south-west corner." to View(Tile(2373, 3088)),
            "The north-east corner." to View(Tile(2423, 3123)),
        )
    }
}
