package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

class Anton : Script {

    private val overheads = listOf(
        "Imported weapons from the finest smithys around the lands!",
        "Ow my toe! That armour is heavy.",
        "A fine selection of blades for you to peruse, come take a look!",
        "Armours and axes to suit your needs.",
    )

    init {
        npcSpawn("anton") {
            softTimers.start("anton_overhead")
        }

        npcTimerStart("anton_overhead") { 35 }

        npcTimerTick("anton_overhead") {
            if (random.nextInt(4) != 0) {
                say(overheads.random(random))
            }
            Timer.CONTINUE
        }

        npcOperate("Talk-to", "anton") {
            npc<Happy>("Ahhh, hello there. How can I help?")
            player<Happy>("Looks like you have a good selection of weapons around here...")
            npc<Happy>("Indeed so, specially imported from the finest smiths around the lands, take a look at my wares.")
            // RS3 has since split the stock into four shops
            openShop("warriors_guild_armoury")
        }
    }
}
