package content.area.morytania.mort_ton

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

// https://oldschool.runescape.wiki/w/Transcript:Razmire_Keelgan?oldid=15095243
class RazmireKeelgan : Script {

    init {
        npcOperate("Talk-to", "razmire_keelgan_3") {
            talk()
        }

        npcOperate("Trade-General-Store", "razmire_keelgan_3") {
            openShop("razmire_general_store")
        }

        npcOperate("Trade-Builders-Store", "razmire_keelgan_3") {
            openShop("razmire_builders_merchants")
        }
    }

    private suspend fun Player.talk() {
        npc<Happy>("Ah, it's you, how's it going?")
        player<Quiz>("Can you open a store for me?")
        npc<Neutral>("Sure, which store do you wanna see?")
        choice {
            option("Can I see the general store please?") {
                openShop("razmire_general_store")
            }
            option("Can I see the building store please?") {
                openShop("razmire_builders_merchants")
            }
            option<Neutral>("Ok, thanks.")
        }
    }
}
