package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

class Lilly : Script {

    private val overheads = listOf(
        "It's not an optical illusion, it just looks like one.",
        "Pink bananas... mmmmm.",
        "Madness takes its toll. Please have exact change.",
        "If you don't care where you are, then you ain't lost.",
    )

    init {
        npcSpawn("lilly") {
            softTimers.start("lilly_overhead")
        }

        npcTimerStart("lilly_overhead") { 30 }

        npcTimerTick("lilly_overhead") {
            if (random.nextInt(4) != 0) {
                say(overheads.random(random))
            }
            Timer.CONTINUE
        }

        npcOperate("Talk-to", "lilly") { (target) ->
            npc<Happy>("Uh..... hi... didn't see you there. Can.... I help?")
            player<Confused>("Umm... do you sell potions?")
            npc<Happy>("Erm... yes. When I'm not drinking them.")
            menu(target)
        }
    }

    private suspend fun Player.menu(lilly: NPC) {
        choice("What would you like to say?") {
            option("I'd like to see what you have for sale.") {
                openShop("warrior_guild_potion_shop")
            }
            option<Happy>("That's a pretty wall hanging.") {
                npc<Happy>("Do you think so? I made it myself.")
                player<Quiz>("Really? Is that why there's all this cloth and dye around?")
                npc<Happy>("Yes, it's a hobby of mine when I'm.... relaxing.")
            }
            option<Happy>("Bye!") {
                npc<Happy>("Have fun and come back soon!")
                lilly.anim("emote_wave")
            }
        }
    }
}
