package content.area.kandarin.ardougne.witchaven

import content.quest.questCompleted
import content.skill.mining.Pickaxe
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.remove

/**
 * Way to the rubium mine
 * Source: "Witchaven Dungeon" and "Kennith's Concerns" pages of the RuneScape Wiki, January 2011
 */
class WitchavenMine : Script {

    init {
        objectOperate("Push", "witchaven_dungeon_wall") {
            if (!questCompleted("slug_menace")) {
                message("Nothing interesting happens.")
                return@objectOperate
            }
            message("The wall slides open and you walk through.") // TODO proper message
            tele(2323, 5104)
        }

        objectOperate("Break", "witchaven_mine_rocks") { (target) ->
            val pickaxe = Pickaxe.best(this)
            if (pickaxe == null) {
                message("You need a pickaxe to break the rocks.") // TODO proper message
                return@objectOperate
            }
            anim("${pickaxe.id}_swing_low")
            delay(4)
            clearAnim()
            target.remove(ticks = 20) // TODO how long they stay broken is unknown
        }
    }
}
