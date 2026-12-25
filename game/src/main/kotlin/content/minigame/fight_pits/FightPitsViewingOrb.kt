package content.minigame.fight_pits

import content.entity.effect.clearTransform
import content.entity.effect.toxin.poisoned
import content.entity.effect.transform
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.Minimap
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.minimap
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.type.Tile

/**
 * The waiting room's orb shows five parts of the pit, from the orb pedestals placed around it.
 * Only the north-west and north-east tiles were checked against the map; the other three are guesses.
 */
class FightPitsViewingOrb : Script {

    init {
        objectOperate("Look-into", "viewing_orb_fight_pits") {
            if (poisoned) {
                message("You can't use the orb while you're poisoned.")
                return@objectOperate
            }
            if (follower != null) {
                message("You can't use the orb with a familiar.")
                return@objectOperate
            }
            set("fight_pits_orb_return", tile)
            appearance.hidden = true
            transform("shadow_mournings_end_part_2")
            flagAppearance()
            minimap(Minimap.HideMap)
            open("fight_pits_orb")
            tele(views.getValue("centre"), clearInterfaces = false)
            walkTrigger = { stopViewing(this) }
        }

        interfaceOption("View", "fight_pits_orb:*") {
            if (contains("fight_pits_orb_return")) {
                tele(views.getValue(it.component), clearInterfaces = false)
            }
        }

        interfaceOption("Exit", "fight_pits_orb:stop") {
            stopViewing(this)
        }

        interfaceClosed("fight_pits_orb") {
            stopViewing(this)
        }

        playerDespawn {
            stopViewing(this)
        }
    }

    companion object {
        private val views = mapOf(
            "centre" to Tile(2398, 5150),
            "north_west" to Tile(2384, 5157),
            "north_east" to Tile(2409, 5158),
            "south_east" to Tile(2411, 5137),
            "south_west" to Tile(2388, 5138),
        )

        /**
         * Returns everyone to the waiting room so they're counted when a round starts
         */
        fun stopAll() {
            for (player in Players) {
                stopViewing(player)
            }
        }

        private fun stopViewing(player: Player) {
            val back: Tile = player.remove("fight_pits_orb_return") ?: return
            player.appearance.hidden = false
            player.clearTransform()
            player.flagAppearance()
            player.clearWalkTrigger()
            player.clearMinimap()
            player.close("fight_pits_orb")
            player.open("inventory")
            player.tele(back)
        }
    }
}
