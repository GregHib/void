package content.achievement

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class KaramjaGloves : Script {

    init {
        itemOption("Teleport", "karamja_gloves_#", "*") {
            Teleport.teleport(this, "shilo_village_gem_mine_teleport", "modern")
        }

        // The ladder down to the gem mine can only be seen when wearing the gloves
        itemAdded("karamja_gloves_3,karamja_gloves_4", "worn_equipment", EquipSlot.Hands) {
            set("shilo_village_gem_mine_ladder", true)
        }

        itemRemoved("karamja_gloves_3,karamja_gloves_4", "worn_equipment", EquipSlot.Hands) {
            set("shilo_village_gem_mine_ladder", false)
        }

        objectApproach("Jump", "brimhaven_dungeon_hole") {
            approachRange(4)
            if (taskRewardWorn("karamja_gloves", EquipSlot.Hands) < 4) {
                message("You need to be wearing Karamja gloves 4 to use this shortcut.") // TODO proper message
                return@objectApproach
            }
            anim("jump_down")
            delay(1)
            tele(2695, 9525) // TODO exact landing tile is unknown
            anim("jump_land")
        }
    }
}
