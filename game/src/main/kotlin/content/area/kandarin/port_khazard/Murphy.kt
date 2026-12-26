package content.area.kandarin.port_khazard

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.fishing_trawler.FishingTrawler
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:Murphy?oldid=37086383
 */
class Murphy : Script {

    init {
        npcOperate("Talk-to", "murphy_port_khazard") {
            if (get("fishing_trawler_sailed", false)) {
                returning()
            } else {
                introduction()
            }
        }
    }

    private suspend fun Player.introduction() {
        player<Happy>("Good day to you Sir.")
        npc<Happy>("Well hello my brave adventurer.")
        player<Quiz>("What are you up to?")
        npc<Neutral>("Getting ready to go fishing of course. There's no time to waste!")
        npc<Neutral>("I've got all the supplies I need from the shop at the end of the pier. They sell good rope, although their bailing buckets aren't too effective.")
        questions(fish = true, boat = true)
    }

    private suspend fun Player.questions(fish: Boolean, boat: Boolean) {
        choice {
            if (fish) {
                option<Quiz>("What fish do you catch?") {
                    npc<Happy>("I get all sorts, anything that lies on the sea bed, you never know what you're going to get until you pull up the net!")
                    questions(fish = false, boat = true)
                }
            }
            if (boat) {
                option<Confused>("Your boat doesn't look too safe.") {
                    npc<Bored>("That's because it's not, the darn thing's full of holes.")
                    player<Quiz>("Oh, so I suppose you can't go out for a while?")
                    npc<Neutral>("Oh no, I don't let a few holes stop an experienced sailor like me. I could sail these seas in a barrel, I'll be going out soon enough.")
                    questions(fish = true, boat = false)
                }
            }
            option<Neutral>("Could I help?") {
                help()
            }
        }
    }

    private suspend fun Player.help() {
        npc<Happy>("Well of course you can! I'll warn you though, the seas are merciless and without fishing experience you won't catch much.")
        advice()
        player<Quiz>("Right...ok.")
        npc<Bored>("There's also a slight problem with leaks.")
        player<Shock>("Leaks?!")
        npc<Happy>("Nothing some swamp paste won't fix...")
        player<Quiz>("Swamp paste?")
        npc<Neutral>("Oh, and one more thing... I hope you're a good swimmer?")
        choice {
            option<Neutral>("Actually, I think I'll leave it.") {
                npc<Angry>("Bloomin' land lovers!!!")
            }
            option<Happy>("I'll be fine, let's go.") {
                npc<Happy>("Aye aye! Meet me on board the trawler. I just need to get a few things together.")
            }
            option<Quiz>("What's swamp paste?") {
                npc<Neutral>("Swamp tar mixed with flour which is then heated over a fire.")
                player<Quiz>("Where can I find swamp tar?")
                npc<Sad>("Unfortunately the only supply of swamp tar is in the swamps below Lumbridge.")
            }
        }
    }

    private suspend fun Player.advice() {
        npc<Neutral>("You need a Fishing level of 15 or above to catch any fish on the trawler.")
        npc<Neutral>("On occasions the net rips, so you'll need some rope to repair it.")
        npc<Neutral>("Repairing the net is difficult in the harsh conditions so you'll find it easier with a higher Crafting level.")
    }

    private suspend fun Player.returning() {
        player<Happy>("Hello again Murphy.")
        npc<Happy>("Good day to you land lover. Fancy hitting the high seas again?")
        choice {
            option<Neutral>("No thanks, I still feel ill from last time.") {
                npc<Laugh>("Hah! ...Softy.")
            }
            option<Quiz>("We keep sinking! Can you give me some advice?") {
                npc<Happy>("Aye aye matey! We'll soon get you ship shape!")
                advice()
                player<Neutral>("Ah yes, got it.")
                npc<Bored>("There's also a slight problem with leaks.")
                player<Shock>("Don't say!")
                npc<Happy>("Nothing some swamp paste won't fix...")
                player<Happy>("Right so I need lots of swamp paste and plenty of rope. Thanks Murphy!")
                npc<Neutral>("If all else fails use a bailing bucket!")
            }
            option<Happy>("Yes, let's do it!") {
                ready()
            }
        }
    }

    private suspend fun Player.ready() {
        if (FishingTrawler.murphy()?.contains("trawler_step") != true) {
            npc<Happy>("Aye aye! Meet me on board the trawler. I just need to get a few things together.")
            return
        }
        npc<Happy>("Aye aye! Meet me on board the trawler.")
        npc<Neutral>("Oh hang on. I'm already on a fishing trip with someone. You'll have to try back in a few minutes.")
        player<Confused>("How can you be here and on board the boat?!")
        npc<Laugh>("That's Game Magic son.")
        player<Shock>("What?!")
        npc<Neutral>("Never mind. Just try back later OK?")
    }
}
