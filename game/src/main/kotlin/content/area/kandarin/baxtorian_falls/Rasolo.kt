package content.area.kandarin.baxtorian_falls

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

class Rasolo : Script {
    init {
        npcOperate("Talk-to", "rasolo_baxtorian_falls") {
            npc<Neutral>("Greetings friend. I am Rasolo, the famous merchant. Would you care to see my wares?")
            choice {
                option("Yes") {
                    openShop("rasolo_the_wandering_merchant")
                }
                option("No") {
                    player<Neutral>("No, not really.")
                    npc<Neutral>("As you wish. I will travel wherever the business takes me.")
                }
            }
        }
    }
}
