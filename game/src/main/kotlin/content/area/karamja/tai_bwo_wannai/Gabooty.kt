package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:Gabooty
 */
class Gabooty : Script {

    init {
        npcOperate("Talk-to", "gabooty_tai_bwo_wannai_*") { (target) ->
            greet(target)
        }

        npcOperate("Trade-Co-op", "gabooty_tai_bwo_wannai_*") { (target) ->
            trade(target, "gabootys_tai_bwo_wannai_cooperative")
        }

        npcOperate("Trade-Drinks", "gabooty_tai_bwo_wannai_*") { (target) ->
            trade(target, "gabootys_tai_bwo_wannai_drinky_store")
        }
    }

    /**
     * "Both stores can only be used after asking Gabooty what he does around there"
     * https://runescape.wiki/w/Gabooty?oldid=3655885
     */
    private suspend fun Player.trade(target: NPC, shop: String) {
        if (!get("gabooty_shops_unlocked", false)) {
            greet(target)
            return
        }
        openShop(shop)
    }

    private suspend fun Player.greet(target: NPC) {
        talk(target) {
            about(target)
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Neutral>("Not much really... I run a local shop which earns me a few trading sticks, but that's about it. I keep myself to myself really.")
        set("gabooty_shops_unlocked", true)
        choice {
            option<Quiz>("What are trading sticks?") {
                tradingSticks(target)
            }
            option<Quiz>("You run a shop?") {
                shop(target)
            }
            anotherQuestion(target)
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.tradingSticks(target: NPC) {
        npc<Neutral>("They're the local currency Bwana, it's used in Tai Bwo Wannai, there's usually some odd jobs that need doing around the village which you could do to earn some trading sticks.")
        npc<Neutral>("Or, if you have something which the local villagers might like, you could sell it to me and I'll pay you for it in trading sticks.")
        choice {
            option<Quiz>("What sort of things do the local villagers like?") {
                npc<Happy>("Gnome cocktails! It's amazing but we all just love them! Luckily I've managed to get stocks of the gnome made cocktails and I supply those to my favourite customers. However, many of the customers really like the cocktails")
                npc<Happy>("made by the adventurers passing through this way. If you ever happen to have any, bring them my way! I'll give you a good deal on it that's for sure!")
                player<Quiz>("How did the villagers ever get to try any gnome cocktails?")
                npc<Neutral>("I think it was that gnome pilot who crashed his glider, perhaps he had a little mini-bar on board? Come to think about it, you'd expect the little guy to get his stuff together and move on out of here wouldn't you?")
                npc<Neutral>("He must love the jungle to have stayed here so long!")
                ask(target)
            }
            option<Quiz>("You run a shop?") {
                shop(target)
            }
            anotherQuestion(target)
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.shop(target: NPC) {
        npc<Happy>("Yes, it's the Tai Bwo cooperative... catchy name huh! We sell a few local village trinkets and tools. Also, there are a few items that we're actually looking to stock for the locals' sake.")
        npc<Neutral>("If you happen across any of them please bring them to me, I'll pay a good price for them. I'm sure you'll find the prices very reasonable.")
        shopQuestions(target)
    }

    private suspend fun Player.shopQuestions(target: NPC) {
        choice {
            option<Quiz>("What are trading sticks?") {
                tradingSticks(target)
            }
            option<Quiz>("Can I take a look at what you have to sell?") {
                npc<Happy>("Sure you can...which shop would you like to see? The Cooperative or Drinks store?")
                choice {
                    option("The Cooperative") {
                        openShop("gabootys_tai_bwo_wannai_cooperative")
                    }
                    option("The Drinks Store") {
                        openShop("gabootys_tai_bwo_wannai_drinky_store")
                    }
                    option<Neutral>("None thanks...")
                }
            }
            option<Quiz>("Why do you only take one sort of Gnome cocktail?") {
                npc<Neutral>("It's funny that actually. I've managed to get a good deal with the pilot of that gnome glider. He can supply me directly now. However, it's really interesting that the local villagers really like the gnome cocktails")
                npc<Neutral>("made by the adventurers passing through this way.")
                player<Quiz>("Why, what's the difference?")
                npc<Neutral>("I think it may just be that they're made fresher, or there is a slight twist in the flavour of the drink, you know, a little more of this, a little less of that, it all adds up and makes for an interesting tipple!")
                shopQuestions(target)
            }
            anotherQuestion(target)
        }
    }

    private fun ChoiceOption.anotherQuestion(target: NPC) {
        option<Neutral>("I want to ask another question.") {
            npc<Happy>("Sure, what do you want to ask?")
            ask(target)
        }
    }

    private suspend fun Player.ask(target: NPC) {
        questions(target) {
            about(target)
        }
    }
}
