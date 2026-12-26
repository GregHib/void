package content.minigame.shades_of_mortton

import content.entity.obj.door.doorTarget
import content.entity.obj.door.enterDoor
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

/**
 * Doors open for any shade key of their metal or better, keys aren't used up.
 * https://runescape.wiki/w/Shades_of_Mort'ton_(minigame)?oldid=3940664
 * Messages: https://youtu.be/pf9_Jbnf9i4 https://youtu.be/qmRgP3-QtGc?t=237
 */
class ShadeCatacombs : Script {

    init {
        objectOperate("Open", "shade_catacombs_entrance") {
            if (questCompleted("shades_of_mortton") && holdsKey("bronze")) {
                message("You use your shade key to unlock the door.")
                tele(3493, 9725)
            }
        }

        objectOperate("Open", "shade_catacombs_exit") {
            message("You make your way back out of the shade tombs.")
            tele(Tile(3484, 3321))
        }

        for (metal in METALS) {
            objectOperate("Open", "solid_${metal}_door_closed") { (target) ->
                // Doors are on the outside of the room they lead to
                if (doorTarget(this, target) == target.tile) {
                    message("You walk back through the ominous door.")
                    enterDoor(target)
                } else if (holdsKey(metal)) {
                    message("You open the ominous tomb door.")
                    enterDoor(target)
                }
            }
        }
    }

    private fun Player.holdsKey(metal: String): Boolean {
        val metals = METALS.drop(METALS.indexOf(metal))
        if (inventory.items.any { item -> COLOURS.any { item.id.endsWith("_key_$it") } && item.id.substringBefore("_") in metals }) {
            return true
        }
        message("The door seems securely locked.") // TODO proper message
        sound("locked")
        return false
    }

    companion object {
        // Worst to best
        private val METALS = listOf("bronze", "steel", "black", "silver")
        private val COLOURS = listOf("red", "brown", "crimson", "black", "purple")
    }
}
