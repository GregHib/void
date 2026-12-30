package content.area.misthalin.varrock

import content.quest.questCompleted
import content.skill.mining.Pickaxe
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.type.Tile

class TunnelOfChaos : Script {

    init {
        objectOperate("Excavate", "varrock_statue_4") { (target) ->
            if (!questCompleted("what_lies_below")) {
                message("You can't see any reason to do that.") // TODO proper message
                return@objectOperate
            }
            if (!has(Skill.Mining, 42, message = true)) {
                return@objectOperate
            }
            val pickaxe = Pickaxe.bestRequirements(this, true) ?: return@objectOperate
            face(target)
            anim("${pickaxe.id}_swing_low")
            delay(3)
            clearAnim()
            set("tunnel_of_chaos_open", true)
            message("You excavate the base of the statue and find a hole leading underground.") // TODO proper message
        }

        objectOperate("Enter", "varrock_statue_saradomin_open") {
            anim("climb_down")
            delay(2)
            tele(3179, 5191)
        }

        objectOperate("Climb", "tunnel_of_chaos_stairs") {
            tele(3284, 3467)
        }

        // Needs a talisman or tiara: "Tunnel of Chaos" page of the RuneScape Wiki, January 2011
        objectOperate("Enter", "tunnel_of_chaos_portal") {
            if (!carriesItem("chaos_talisman") && !carriesItem("omni_talisman") && !get("chaos_altar_ruins", false)) {
                message("You need a chaos talisman or tiara to enter the portal.") // TODO proper message
                return@objectOperate
            }
            set("what_lies_below_task", true)
            Teleport.teleport(this, Tile(2270, 4836, 1), "chaos_altar_portal")
        }
    }
}
