package content.area.kandarin.tree_gnome_stronghold.training_camp

import content.entity.npc.shop.openShop
import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script

class CombatTrainingCamp : Script {

    init {
        objectOperate("Open", "lathas_training_gate_left_closed,lathas_training_gate_right_closed") { (target) ->
            val entering = tile.y <= target.tile.y
            if (entering && !questCompleted("biohazard")) {
                npc<Neutral>("guard_combat_training_camp", "This is a restricted area, you can only enter under the authority of King Lathas.")
                return@objectOperate
            }
            if (entering) {
                set("boot_camp_task", true)
                npc<Neutral>("guard_combat_training_camp", "The king has granted you access to this training area. Make good use of it, soon all your strength will be needed.")
            }
            enterDoor(target)
        }

        npcOperate("Talk-to", "guard_combat_training_camp") {
            player<Happy>("Hello there.")
            npc<Angry>("What do you want? Leave us be.")
        }

        npcOperate("Talk-to", "guard_combat_training_camp_2") {
            player<Happy>("Hello.")
            npc<Neutral>("Well hello brave warrior. These ogres have been terrorising the area, they've eaten four children this week alone.")
            player<Angry>("Brutes!")
            npc<Neutral>("So we decided to use them for target practice. A fair punishment.")
            player<Neutral>("Indeed.")
        }

        npcOperate("Talk-to", "guard_combat_training_camp_3") {
            player<Happy>("Hello.")
            npc<Neutral>("Hello soldier.")
            player<Confused>("I'm more of an adventurer really.")
            npc<Neutral>("In this day and age we're all soldiers. No time to waste gassing, Fight! Fight!")
        }

        npcOperate("Trade", "shopkeeper_combat_training_camp") { (target) ->
            openShop(target.def["shop"])
        }

        npcOperate("Talk-to", "shopkeeper_combat_training_camp") { (target) ->
            player<Happy>("Hello.")
            npc<Neutral>("So, are you looking to buy weapons? King Lathas keeps us very well stocked.")
            choice {
                option<Neutral>("What do you have?") {
                    npc<Happy>("Take a look.")
                    openShop(target.def["shop"])
                }
                option<Neutral>("No thanks.")
            }
        }
    }
}
