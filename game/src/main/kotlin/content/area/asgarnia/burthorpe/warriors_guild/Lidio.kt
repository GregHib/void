package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

class Lidio : Script {

    private val overheads = listOf(
        "Come try my lovely pizza or maybe some fish!",
        "Potatoes are filling and healthy too!",
    )

    init {
        npcSpawn("lidio") {
            softTimers.start("lidio_overhead")
        }

        npcTimerStart("lidio_overhead") { 40 }

        npcTimerTick("lidio_overhead") {
            if (random.nextInt(4) != 0) {
                say(overheads.random(random))
            }
            Timer.CONTINUE
        }

        npcOperate("Talk-to", "lidio") {
            npc<Happy>("Greetings warrior, how can I fill your stomach today?")
            player<Laugh>("With food preferably.")
            openShop("warriors_guild_food_shop")
        }
    }
}
