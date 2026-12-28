package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.pay
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.scared
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.tai_bwo_wannai_cleanup.TaiBwoWannaiCleanup
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:Murcaily
 * https://oldschool.runescape.wiki/w/Transcript:Murcaily for what he says in between
 */
class Murcaily : Script {

    init {
        npcOperate("Talk-to", "murcaily_*") { (target) ->
            when (get("tai_bwo_wannai_cleanup", "unstarted")) {
                "cut_jungle" -> {
                    if (scared()) {
                        return@npcOperate
                    }
                    npc<Happy>("I see that you've been hacking away at the jungle...good, now if you have some thatching spars you can go and fix the fence. It's just to the south near the jungle, again, you'll need a machete for this.")
                    ask(target)
                }
                "repaired_fence" -> {
                    if (scared()) {
                        return@npcOperate
                    }
                    if (get("tai_bwo_wannai_favour", 0) > 0) {
                        pay(target, "Great, I saw you were fixing the fence earlier, it looks like you've got the hang of this now! Let me give you something for your effort!")
                        return@npcOperate
                    }
                    ask(target)
                }
                else -> talk(target, { interesting(target) }) { about(target) }
            }
        }
    }

    private suspend fun Player.ask(target: NPC) {
        questions(target, { interesting(target) }) { about(target) }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Neutral>("Well, I tend the hardwood grove nearby, you can enter if you like and harvest some of the very fine hardwood that grows within.")
        npc<Neutral>("Apart from that I'm a simple Tai Bwo Wannai villager...I like to try and find out what's going on in the mainland and the rest of the known world.")
        ask(target)
    }

    private suspend fun Player.interesting(target: NPC) {
        if (TaiBwoWannaiCleanup.reached(this, "cut_jungle")) {
            npc<Neutral>("Apart from cutting back the jungle and repairing the fence, I think we've got most things covered now Bwana.")
            choice {
                option("Ask about cutting back the jungle.") {
                    cleanup(target)
                }
                option<Neutral>("Ok, thanks.")
            }
            return
        }
        npc<Neutral>("Well Bwana, if you're stuck for something to do, you could always do a bit of handymanship about the village and cut away the jungle that lies here about.")
        npc<Neutral>("If you's is good with da machete Bwana, you's can get's some thatching spars and put them to use repairing the run-down village fence.")
        TaiBwoWannaiCleanup.advance(this, "started")
        cleanup(target)
    }

    private suspend fun Player.cleanup(target: NPC) {
        choice {
            option<Quiz>("Do I get anything for doing this?") {
                rewards(target)
            }
            option<Quiz>("Where can I get a machete from?") {
                npc<Neutral>("You can purchase a standard machete from Jiminua's store. Gabooty has a selection of local items which you may like to purchase, including better machetes. Also, you may like to chat to Safta Doc, he may have a deal you'll find interesting.")
                cleanup(target)
            }
            option<Quiz>("Where is this jungle?") {
                npc<Neutral>("You'll find much of it to the southern end of Tai Bwo Wannai, outside of the village. Some is tougher than others so you may have difficulties cutting it back.")
                npc<Neutral>("Beware though Bwana, those bushes can conceal a great many dangers or trophies, it could be the death... or the making of you!")
                player<Quiz>("What do you mean by that?")
                npc<Neutral>("It means that you may find something you wish you hadn't but then discover something you never thought you could! If you find me too vague, go and have a chat with Sharimika about it!")
                cleanup(target)
            }
            option<Quiz>("Where is the fence that needs to be repaired?") {
                npc<Neutral>("This is to the South Bwana, you should see that there are sections which are rotten, but some other passers-by sometimes help out repairing it.")
                npc<Neutral>("You'll need some thatching spars and a machete in order to repair the fence though Bwana.")
                cleanup(target)
            }
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.rewards(target: NPC) {
        npc<Happy>("Yes Bwana, you gain experience in woodcutting. In addition many members of the community will reward you with trading sticks, our local currency, for your efforts.")
        player<Quiz>("Trading sticks?")
        npc<Happy>("Correct Bwana, trading sticks! It's our form of local currency! Everything you do to help out in the village will give you some favour, but there's a maximum limit!")
        npc<Neutral>("When you've reached one hundred percent, you cannot gain any more favour, you need to cash in your favour for trading sticks before you can increase your favour again.")
        choice {
            option<Quiz>("Who do I get trading sticks from?") {
                npc<Neutral>("Well Bwana, there's a good ten villagers I know of who would show their appreciation for your effort. Who do you want to ask about?")
                villagers(target)
            }
            option("Ask another question.") {
                cleanup(target)
            }
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.villagers(target: NPC) {
        choice {
            option("Sharimika.") {
                npc<Neutral>("Sharimika is married to Mamma Bufetta, Bwana. They live in the houses just in front of the tribal statue.")
                villagers(target)
            }
            option("Mamma Bufetta.") {
                npc<Neutral>("Mamma Bufetta lives with her family in the building that faces the stone statue, she lives there with her husband Sharimika and her daughter Layleen.")
                villagers(target)
            }
            option("Layleen.") {
                npc<Neutral>("Layleen is a young girl, the daughter of Mamma Bufetta and Sharimika, she lives with her parents.")
                villagers(target)
            }
            option("Karaday.") {
                npc<Neutral>("Karaday is a young man and his chosen profession is fishing, he follows after his father Safta Doc in that respect. You can find him usually around the center of the village, that is when he's not off fishing.")
                villagers(target)
            }
            option("-- Villager Menu 2 --") {
                villagersTwo(target)
            }
        }
    }

    private suspend fun Player.villagersTwo(target: NPC) {
        choice {
            option("Safta Doc.") {
                npc<Neutral>("Safta Doc used to be a fisherman, but he's just about retired now. He has an interesting profession which you might like to talk to him about. You'll find him usually near the building with the anvil in it.")
                npc<Neutral>("It's just slightly north of the village statue.")
                villagersTwo(target)
            }
            option("Gabooty.") {
                npc<Neutral>("Gabooty is a bit of a mystery, no one's sure where he came from! He's quite helpful though, you can find him in the middle of the village enclosure, to the south of Sharimika's house.")
                villagersTwo(target)
            }
            option("Fanellaman.") {
                npc<Neutral>("Fanellaman was a fisherman, he's retired now, but he'll try and regale you with tales of his salty sea dog days. He's often walking up and down the western beach.")
                villagersTwo(target)
            }
            option("Jagbakoba.") {
                npc<Neutral>("Jagbakoba is a wild hunter. He can be a bit aggressive but he'll reward anyone who helps to keep the village in good order. You'll find him to the south of the enclosure, near the fires.")
                villagersTwo(target)
            }
            option("-- Villager Menu 3 --") {
                villagersThree(target)
            }
        }
    }

    private suspend fun Player.villagersThree(target: NPC) {
        choice {
            option("Rionasta.") {
                npc<Happy>("Ah Rionasta! He's an enterprising man! Had a very good idea and is now much in demand, you'll find him between the blacksmith's and Timfraku's hut.")
                villagersThree(target)
            }
            option("Murcaily.") {
                npc<Happy>("Murcaily! That's me! Well, what do you want to know?! I look after the teak and mahogany trees and make sure that we get payment of anyone who uses the facility. And I'm usually standing just about here!")
                villagersThree(target)
            }
            option("* Back to original questions *") {
                cleanup(target)
            }
            option("* Ask another question *") {
                ask(target)
            }
            option("-- Villager Menu 1 --") {
                villagers(target)
            }
        }
    }
}
