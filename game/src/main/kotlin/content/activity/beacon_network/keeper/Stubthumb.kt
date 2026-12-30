package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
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
 * https://runescape.wiki/w/Transcript:Stubthumb
 */
class Stubthumb : Script {

    init {
        npcOperate("Talk-to", "stubthumb_2") {
            player<Happy>("Hi there!")
            npc<Angry>("Hmmph. Hi yourself.")
            player<Sad>("That doesn't sound very friendly!")
            npc<Sad>("It hard to feel friendly when feet hurt.")
            player<Neutral>("I take your point. Have you tried, you know, just sitting down?")
            npc<Sad>("Sitting makes back hurt.")
            player<Neutral>("Ah. That is a dilemma.")
        }

        npcOperate("Talk-to", "stubthumb_3,stubthumb_4") { (target) ->
            if (!helps("stubthumb")) {
                coldEars()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.chatter() {
        npc<Angry>("Awful! Why you ask such stupid questions?")
        player<Sad>("That doesn't sound very friendly!")
        npc<Sad>("It hard to be friendly when feet hurt.")
        player<Neutral>("I take your point. Have you tried, you know, just sitting down?")
        npc<Sad>("Sitting makes back hurt.")
        player<Neutral>("Ah. That is a dilemma.")
    }

    private suspend fun Player.farAway() {
        npc<Angry>("Hmm, what you saying? Dat my eyes aren't good? They much better than yours! I can tell you about all beacons in either direction, as long as they lit.")
        player<Quiz>("Yes, but what about beacons that aren't lit?")
        npc<Neutral>("I could tell about the other beacons as well, if I have help from macaw.")
        player<Quiz>("A macaw?")
        npc<Neutral>("Yes. Macaws can fly high into air and see long distance. They also very smart creature.")
        npc<Neutral>("Can fly into air and then report back about whole beacon network.")
    }

    private suspend fun Player.coldEars() {
        if (!inventory.contains("davy_kebbit_hat")) {
            player<Happy>("Hi there. I was wondering if you could help me out.")
            npc<Sad>("Sorry. Can't hear you. My ears too cold and my feet hurt.")
            player<Quiz>("How does your feet hurting stop you from hearing?")
            npc<Angry>("Am glad I can't hear - you sound very annoying.")
            player<Neutral>("Right. So, say I were to bring you - oh, I don't know - a nice, warm hat to cover your ears. Then would you be able to hear me?")
            npc<Neutral>("If it were nice, warm, furry kebbit hat made by Frawd the ogress. Those very good to look at AND very warm.")
            player<Neutral>("You're not very subtle, you know.")
            npc<Neutral>("What? Sorry. Ears too cold to hear you and all.")
            return
        }
        npc<Happy>("Oh, kebbit hat! That exactly what I always wanted. It would be perfect thing to keep wind out of hair.")
        player<Quiz>("What hair? You don't have any hair!")
        npc<Angry>("Are you going to give it or are you here to taunt me?")
        choice {
            option<Happy>("Go ahead and take it.") {
                if (inventory.remove("davy_kebbit_hat")) {
                    set("beacon_stubthumb_hat", true)
                    set("beacon_keepers", "hatted")
                    npc<Happy>("Thank you very much. It fit like dream! My ears so warm now.")
                    player<Happy>("Glad you like it. It suits you to a 'T'.")
                    npc<Happy>("Very grateful. I in your debt, human.")
                }
            }
            option<Laugh>("Sorry, I just brought it here to taunt you.") {
                npc<Angry>("Harrumph. It good thing my ears too cold to hear you or I'd get real angry.")
            }
        }
    }
}
