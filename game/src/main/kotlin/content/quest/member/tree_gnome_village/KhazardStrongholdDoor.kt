package content.quest.member.tree_gnome_village

import content.entity.obj.door.enterDoor
import content.entity.obj.door.openDoor
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.type.Tile

class KhazardStrongholdDoor : Script {

    init {
        objectOperate("Open", "door_39_closed") { (target) ->
            if (target.tile != Tile(2502, 3250)) {
                openDoor(target)
                return@objectOperate
            }
            if (tile.y <= target.tile.y) {
                statement("The door seems to be locked from the inside. You'll need to find another way to get in.")
                return@objectOperate
            }
            enterDoor(target)
        }
    }
}
