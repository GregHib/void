package content.area.fremennik_province.miscellania

import content.area.fremennik_province.miscellania.Kingdom.Companion.askApproval
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * https://runescape.wiki/w/Transcript:Gardener_Gunnhild
 */
class GardenerGunnhild : Script {

    init {
        npcOperate("Talk-to", "gardener_gunnhild_miscellania") {
            npc<Neutral>(if (Kingdom.regent(this)) "Good day, Your Royal Highness." else "Hello.")
            choice("What would you like to talk about?") {
                option("Gardener Gunnhild.") {
                    gardening()
                }
                option("Your approval rating.") {
                    askApproval()
                }
            }
        }
    }

    private suspend fun Player.gardening() {
        val regent = Kingdom.regent(this)
        player<Quiz>("Good day. What are you doing?")
        npc<Neutral>("I'm weeding this herb garden. It's hard work! I also sell a few gardening supplies.")
        choice {
            option<Neutral>("Good luck with that.") {
                npc<Happy>(if (regent) "Thank you, Your Royal Highness." else "Thanks.")
            }
            option<Quiz>("What do you have for sale?") {
                npc<Neutral>("At the moment I'm selling garden rakes and iron sickles. ${if (regent) "If you'd like one, Your Royal Highness, they're 15gp each." else "They're 15gp each, if you'd like one?"}")
                choice {
                    supplies()
                    option<Quiz>("What are iron sickles for?") {
                        npc<Neutral>("I can't think of anything just now. But you can buy one if you like${if (regent) ", Your Highness" else ""}!")
                        choice {
                            supplies()
                        }
                    }
                }
            }
        }
    }

    private fun ChoiceOption.supplies() {
        option<Neutral>("I'd like a rake, please.") {
            buy("rake")
        }
        option<Neutral>("I'd like an iron sickle, please.") {
            buy("iron_sickle")
        }
        option<Neutral>("No, thank you.")
    }

    private suspend fun Player.buy(item: String) {
        if (!inventory.remove("coins", 15)) {
            player<Sad>("I don't have enough money.")
            return
        }
        addOrDrop(item)
        npc<Happy>("Thank you! Here you go.")
    }
}
