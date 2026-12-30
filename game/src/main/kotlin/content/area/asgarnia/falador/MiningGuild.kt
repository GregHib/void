package content.area.asgarnia.falador

import content.entity.obj.door.enterDoor
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has

class MiningGuild : Script {

    init {
        objTeleportTakeOff("Climb-down", "falador_ladder_down") { _, _ ->
            if (has(Skill.Mining, 60)) Teleport.CONTINUE else refuse()
        }

        objectOperate("Open", "door_38_closed") { (target) ->
            if (tile.y > target.tile.y && !has(Skill.Mining, 60)) {
                refuse()
                return@objectOperate
            }
            enterDoor(target)
        }
    }

    private fun Player.refuse(): Int {
        message("You need a Mining level of 60 to enter the Mining Guild.") // TODO proper message
        return Teleport.CANCEL
    }
}
