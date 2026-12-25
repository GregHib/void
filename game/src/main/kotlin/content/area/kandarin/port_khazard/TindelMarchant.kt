package content.area.kandarin.port_khazard

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class TindelMarchant : Script {

    init {
        npcOperate("Talk-to", "tindel_marchant_port_khazard") {
            npc<Happy>("Hello there! Welcome to my special antiques boutique.")
            menu()
        }
    }

    // TODO identifying rusty swords
    private suspend fun Player.menu() {
        choice {
            option<Quiz>("What do you do here?") {
                set("theyre_long_and_pointy_task", true)
                npc<Neutral>("I'm a specialist at identifying exotic and antique weapons, specifically swords, but I plan to branch out.")
                npc<Neutral>("If you have any old and rusty weapons that you want me to check out, just show them to me, pay me 100 Gold and I'll see if you have an antique on your hands.")
                npc<Neutral>("I can also repair some antique weapons and armours, just show me the item and I'll let you know if I can repair it and for how much.")
                menu()
            }
            option<Quiz>("What's involved?") {
                npc<Neutral>("Well, pay me 100 Gold and I'll see if any rusty swords that you've found are actually worth anything.")
                npc<Neutral>("Some of them might be worth some money! If it's an antique item though, I reserve the right to purchase it immediately for adding to my own personal collection.")
                npc<Happy>("I'll give you fair price for it.")
                menu()
            }
            option<Quiz>("What do I get from this?") {
                npc<Neutral>("If I can reclaim the sword with my own specialist skills, I'll return it to you in peak condition. If it's an antique, I'll just give you what I think it's worth and I generally pay quite well.")
                npc<Neutral>("However, if it's just a piece of junk, I'll simply give you the bad news and get rid of the item for you.")
                menu()
            }
            option<Neutral>("Ok, thanks.")
        }
    }
}
