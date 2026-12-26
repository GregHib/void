package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * https://runescape.wiki/w/Transcript:Ube
 */
class Ube : Script {

    init {
        npcOperate("Talk-to", "ube_wilderness_2") {
            player<Quiz>("Hi there. What are you doing here?")
            npc<Neutral>("I'm afraid that I don't have much time to chat right now.")
            player<Quiz>("Really? You don't seem to be doing anything but standing around.")
            npc<Neutral>("Well, that's where your eyes deceive you! I'm not only standing around, I'm also scanning the horizon. It takes a lot of energy and concentration to remain prepared for emergencies.")
            player<Neutral>("I see.")
        }

        npcOperate("Talk-to", "ube_wilderness_3") { (target) ->
            if (!helps("ube_wilderness")) {
                exhausted()
                return@npcOperate
            }
            beaconKeeper(target) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.chatter() {
        npc<Neutral>("Pretty good, for the most part. I've done quite a lot of looking at the horizon today - it's quite hard work.")
        player<Quiz>("Have you seen anything worrying?")
        npc<Neutral>("Not so far, thankfully, but one has to stay constantly vigilant for threats coming from the north.")
        player<Quiz>("Isn't it exhausting, constantly keeping your eyes peeled like that?")
        npc<Neutral>("Well, actually, staring intently at anything for too long can be a strain on one's eyes.")
        npc<Neutral>("I take a little break every hour or so and look away from the horizon for a few minutes, just to rest my eyes.")
        player<Quiz>("Oh? What do you look at, then?")
        npc<Neutral>("Well, actually, I'm also using this opportunity to increase my knowledge about local moulds and fungi.")
        player<Quiz>("Are you being serious?")
        npc<Happy>("Not only can I spot danger from miles away, but I'm the quickest identifier of bread moulds this side of the River Lum!")
        player<Neutral>("That's a...unique claim to fame.")
        npc<Happy>("I'm quite proud of it, really. I'm hoping to branch out to yeasts next, then mushrooms.")
    }

    private suspend fun Player.exhausted() {
        if (!inventory.contains("white_tree_fruit")) {
            npc<Quiz>("Hello, traveller! Could I impose on you for a moment?")
            player<Quiz>("What is it?")
            npc<Sad>("Well, I'm supposed to be looking after these beacons, but I'm utterly exhausted. Constantly scanning the horizon is hard work.")
            npc<Sad>("I've heard that the fruit from the White Tree can pep one up a bit. Is there any way you could bring me one? I'd be eternally grateful.")
            choice {
                option("I'd be happy to help.") {
                    player<Happy>("I'd be happy to help. The safety of the kingdom is paramount, after all.")
                    npc<Happy>("Thank you very much. I'm worried that if I carry on in this state, I might miss something important.")
                }
                option<Sad>("Sorry, I'm busy at the moment.") {
                    npc<Neutral>("Ah, well. It costs nothing to ask.")
                }
            }
            return
        }
        npc<Quiz>("Hello, traveller! Look, I hate to be rude, but is that the aroma of White Tree fruit I smell?")
        player<Neutral>("It might be.")
        npc<Quiz>("You wouldn't happen to have one on you going spare, would you? I'm utterly exhausted and could really use a pick-me-up.")
        choice {
            option<Happy>("Of course; I brought one just for you.") {
                if (inventory.remove("white_tree_fruit")) {
                    set("beacon_ube_fruit", true)
                    npc<Happy>("Thank you ever so much. I can't tell you how much I was craving White Tree fruit.")
                    player<Happy>("Glad to help.")
                    npc<Happy>("Should I ever be able to repay the favour, just let me know.")
                }
            }
            option<Sad>("Sorry, I can't help you right now.") {
                npc<Neutral>("Ah, well. It costs nothing to ask.")
            }
        }
    }
}
