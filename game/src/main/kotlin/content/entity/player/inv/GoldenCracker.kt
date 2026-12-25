package content.entity.player.inv

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.isMod
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class GoldenCracker : Script {

    init {
        itemOption("Info", "golden_cracker") {
            showInfo("Jagex is proud to have won the Golden Joystick Award for Best UK Games Developer in 2009 and 2010. To celebrate with us, use this cracker on another player and see what you get!")
        }

        itemOption("Info", "golden_hammer") {
            showInfo("Jagex is proud to have won the Golden Joystick Award for Best UK Games Developer in 2009 and 2010. To celebrate with us, equip this golden hammer and see what it can do!")
        }

        itemOnPlayerOperate("golden_cracker", handler = ::useGoldenCracker)
    }

    private fun Player.showInfo(description: String) {
        open("golden_joystick")
        interfaces.sendText("golden_joystick", "description", description)
    }

    private fun useGoldenCracker(player: Player, interact: ItemOnPlayerInteract) {
        if (interact.target.isMod()) {
            player.message("Sorry, but you can't do that to Staff Mods.")
            return
        }
        if (!player.inventory.transaction {
                remove(interact.slot, "golden_cracker")
                add("golden_hammer")
            }
        ) {
            player.message("Nothing interesting happens.")
            return
        }
        val target = interact.target
        player.face(target)
        target.face(player)
        player.anim("golden_cracker_pull")
        target.anim("golden_cracker_pull_target")
        target.gfx("golden_cracker_burst", delay = 1, height = 30)
        player.message("You pull a golden cracker and receive the prize!")
        target.message("You pull a golden cracker...and ${player.name} receives the prize!")
    }
}
