package content.minigame.blast_furnace

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

/**
 * https://oldschool.runescape.wiki/w/Transcript:Jorzik
 */
class Jorzik : Script {

    init {
        npcOperate("Talk-to", "jorzik") {
            npc<Quiz>("Do you want to trade?")
            choice {
                option<Quiz>("What are you selling?") {
                    npc<Happy>("The finest smiths from all over Gielinor come here to work, and I buy the fruit of their craft. Armour made from the higher metals!")
                    choice {
                        option<Happy>("Let's have a look then.") {
                            openShop("armour_store")
                        }
                        noThanks()
                    }
                }
                noThanks()
            }
        }
    }

    private fun ChoiceOption.noThanks() {
        option<Neutral>("No thanks.") {
            npc<Sad>("You just don't appreciate the beauty of fine metalwork.")
        }
    }
}
