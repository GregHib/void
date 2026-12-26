package content.entity.player.inv

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.isMod
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * https://runescape.wiki/w/Golden_hammer
 * https://runescape.wiki/w/Golden_cracker#Trivia
 * https://www.youtube.com/watch?v=JMrKbaXv45k
 * https://www.youtube.com/watch?v=6csiRdTdnu8 (1:32)
 */
class GoldenCracker : Script {

    init {
        itemOption("Info", "golden_cracker") {
            showInfo("Jagex is proud to have won the Golden Joystick Award for Best UK Games Developer in 2009 and 2010. To celebrate with us, use this cracker on another player and see what you get!")
        }

        itemOption("Info", "golden_hammer") {
            showInfo("Jagex is proud to have won the Golden Joystick Award for Best UK Games Developer in 2009 and 2010. To celebrate with us, equip this golden hammer and see what it can do!")
        }

        itemOnPlayerOperate("golden_cracker") { (target, _, _, slot) ->
            pullCracker(target, slot)
        }
    }

    private fun Player.showInfo(description: String) {
        open("golden_joystick")
        interfaces.sendText("golden_joystick", "description", description)
    }

    private fun Player.pullCracker(target: Player, slot: Int) {
        if (target.isMod()) {
            message("Sorry, but you can't do that to Staff Mods.")
            return
        }
        val success = inventory.transaction {
            remove(slot, "golden_cracker")
            add("golden_hammer")
        }
        if (!success) {
            noInterest()
            return
        }
        face(target)
        target.face(this)
        anim("golden_cracker_pull")
        target.anim("golden_cracker_pull_target")
        target.gfx("golden_cracker_burst", delay = 1, height = 30)
        message("You pull a golden cracker and receive the prize!") // TODO proper message
        target.message("You pull a golden cracker...and $name receives the prize!") // TODO proper message
    }
}
