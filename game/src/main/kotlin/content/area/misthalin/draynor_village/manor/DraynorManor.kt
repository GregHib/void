package content.area.misthalin.draynor_village.manor

import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.dialogue.type.warning
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject

class DraynorManor : Script {
    init {
        objectOperate("Open", "draynor_manor_door_sign_closed,draynor_manor_door_closed") { (target) ->
            if (tile.y >= 3354) {
                message("The doors won't open.")
                return@objectOperate
            }
            if (!get("entered_draynor_manor", false)) {
                // https://youtu.be/a7cswRncFAo?t=249
                player<Quiz>("There's a sign on the door that says:")
                statement("Adventurers beware: Going in doesn't mean you'll come out again.")
                choice("Do you want to go in?") {
                    option("Yes.") {
                        set("entered_draynor_manor", true)
                        enter(target)
                    }
                    option("No.")
                }
                return@objectOperate
            }
            enter(target)
        }
    }

    private suspend fun Player.enter(target: GameObject) {
        enterDoor(target)
        message("The doors slam shut behind you.")
        sound("big_door_close")
    }
}
