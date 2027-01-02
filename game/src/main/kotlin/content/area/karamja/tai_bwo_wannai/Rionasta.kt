package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.scared
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Rionasta
 */
class Rionasta : Script {

    init {
        npcOperate("Talk-to", "rionasta_tai_bwo_wannai_*") { (target) ->
            talk(target, { npc<Neutral>("Well, I think that there's some work to be done...perhaps Murcaily can help you. He usually tends to the hardwood grove to the east of Trufitus' hut.") }) {
                npc<Neutral>("Well, it's funny you should ask that actually, I run the local parcel service to the mainland.")
                player<Quiz>("Parcel service?")
                npc<Neutral>("Yes, we sometimes get asked to send items back to the mainland. We can send items to individuals' bank accounts, for a small fee of course.")
                parcels()
            }
        }

        npcOperate("Send-parcel", "rionasta_tai_bwo_wannai_*") {
            if (!scared()) {
                sendParcel()
            }
        }
    }

    private suspend fun Player.parcels() {
        choice {
            option<Quiz>("How much does it cost?") {
                npc<Neutral>("It costs 10 trading sticks per item, unfortunately, even stackable items cost the same.")
                choice {
                    option<Quiz>("What are trading sticks and how do I get some?") {
                        tradingSticks()
                    }
                    option<Quiz>("Can I send a parcel please?") {
                        sendParcel()
                    }
                    option<Neutral>("Ok, thanks.")
                }
            }
            option<Quiz>("Can I send a parcel please?") {
                sendParcel()
            }
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.tradingSticks() {
        npc<Neutral>("Trading sticks are our local currency, you could perhaps earn some trading sticks by doing some work around the village.")
        npc<Neutral>("Have a chat with Murcaily, I think he was looking for someone to help him, he works near the hardwood grove to the east of Trufitus' hut.")
        parcels()
    }

    private suspend fun Player.sendParcel() {
        if (!inventory.contains("trading_sticks", 10)) {
            npc<Sad>("It costs at least 10 trading sticks to use this service. Sorry but you don't have enough.")
            choice {
                option<Quiz>("What are trading sticks and how do I get some?") {
                    tradingSticks()
                }
                option<Neutral>("Ok, thanks.")
            }
            return
        }
        npc<Happy>("Of course...which items would you like to send to your bank?")
        open("tai_bwo_wannai_parcel")
    }
}
