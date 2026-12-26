package content.quest.member.all_fired_up

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

/**
 * https://runescape.wiki/w/Transcript:All_Fired_Up
 * https://runescape.wiki/w/Transcript:Squire_Fyre
 */
class SquireFyre : Script {

    init {
        npcOperate("Talk-To", "squire_fyre_silvarea_2") {
            when (quest("all_fired_up")) {
                "unstarted" -> securityInitiative()
                "started" -> whereIsBlaze()
                "first_beacon" -> wrongBeacon()
                "first_beacon_lit" -> anythingToDo()
                "second_beacon" -> beMyGuest()
                "second_beacon_lit" -> beaconLit()
                "restoke_beacon", "beacon_restoked" -> fireDyingDown()
                "report_back" -> allsWell()
            }
        }

        npcOperate("Talk-To", "squire_fyre_silvarea_3") { (target) ->
            beaconKeeper(target) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.securityInitiative() {
        player<Quiz>("So, I'm curious. What are you doing up here and what's that interesting contraption?")
        npc<Neutral>("Well, it's all part of King Roald's new security initiative.")
        player<Quiz>("Security initiative? That sounds intriguing. What's going on?")
        npc<Neutral>("I'm afraid that I can't discuss it in detail at present, but if you're that interested, have a chat with the king. Last I heard, we needed some extra hands on deck.")
        player<Happy>("Thanks, I just might.")
    }

    private suspend fun Player.whereIsBlaze() {
        player<Happy>("Hi there. I'm helping King Roald test the beacon network.")
        npc<Happy>("Fabulous! Pleased to meet you, $name. It's always nice to make the acquaintance of a fellow fire aficionado.")
        player<Quiz>("Do you know where I could find Blaze Sharpeye?")
        npc<Happy>("But of course! You'll find Blaze on the mountainside just south of the Temple of Paterdomus, at the source of the River Salve.")
        player<Happy>("Many thanks.")
    }

    private suspend fun Player.wrongBeacon() {
        player<Happy>("Hi there. I'm helping King Roald test the beacon network.")
        npc<Happy>("Fabulous! Pleased to meet you, $name. It's always nice to make the acquaintance of a fellow fire aficionado.")
        player<Quiz>("Blaze Sharpeye has asked me to light one of the beacons to help test the beacon network. Do you know which beacon I should be lighting?")
        npc<Neutral>("Hmm, I've not heard anything about it, so I suspect it's not this one. Why don't you ask Blaze? He's coordinating the testing.")
        player<Happy>("Thanks.")
    }

    private suspend fun Player.anythingToDo() {
        player<Quiz>("Hi there. I'm helping Blaze and King Roald test the beacon network. Can you see it from here? Blaze said you have pretty sharp eyes.")
        npc<Happy>("Of course I can see it. I haven't spent my entire life practicing my seeing skills for nothing! I'm happy to report that the fire near Blaze is burning brightly.")
        player<Quiz>("Great! Is there anything I need to do here?")
        npc<Neutral>("I'm afraid I don't know; you're best off talking to Blaze about that.")
        player<Happy>("Will do. Thanks.")
    }

    private suspend fun Player.beMyGuest() {
        val loaded = get("beacon_rag_and_bone_man_state", "empty") == "loaded"
        player<Quiz>("Hi there. I'm helping Blaze and King Roald test the beacon network. Can you see it from here? Blaze said you have pretty sharp eyes.")
        npc<Happy>("Of course I can see it. I haven't spent my entire life practicing my seeing skills for nothing! I'm happy to report that the fire near Blaze is burning brightly.")
        player<Happy>("Terrific! Blaze has asked me to light this fire as well, so he can see how things look from his vantage point.")
        if (loaded) {
            npc<Happy>("Be my guest! There are already twenty logs on the beacon, all you need to do now is take a tinderbox to it.")
        } else {
            npc<Happy>("Be my guest!")
        }
        choice {
            option<Quiz>("How do I light the beacon?") {
                combustion()
            }
            if (loaded) {
                option("I don't suppose you have a tinderbox I could borrow?") {
                    player<Quiz>("Um, I don't suppose you have a tinderbox I could borrow, do you?")
                    npc<Neutral>("I'm afraid not; my tinderbox is for official use only.")
                    player<Neutral>("Thanks, anyway.")
                }
            } else {
                option<Quiz>("I don't suppose you have some logs I could have?") {
                    npc<Neutral>("I'm afraid I don't have any spare; all my logs are for official use only.")
                    player<Neutral>("Ah, well, it never hurts to ask.")
                }
            }
            option<Happy>("Okay, thanks.")
        }
    }

    private suspend fun Player.combustion() {
        npc<Neutral>("Well, remember that there are three things that are needed to start a fire: oxygen, a fuel source and heat.")
        npc<Neutral>("Your aim is to subject a flammable material to enough oxygen and heat to begin the complex chemical reaction that we call combustion.")
        npc<Happy>("Which, in practical terms, means piling twenty logs of the same type on the beacon and igniting 'em with a tinderbox.")
        player<Quiz>("Does it matter what type of logs I use?")
        npc<Happy>("Good question! Once you become more experienced at tending the beacons, you'll find that higher-level logs burn for a longer time. However, for the purpose of this training, it doesn't make any difference at all - you might as well use normal logs.")
    }

    private suspend fun Player.beaconLit() {
        player<Happy>("The beacon is lit!")
        npc<Happy>("And doesn't it look fantastic? Ah, I could gaze into such beautiful flames for hours; too bad I have to keep an eye on the horizon as well.")
        npc<Neutral>("But I'm keeping you too long - you should report back to Blaze to make sure he can see the beacon clearly.")
        player<Happy>("I will, thanks.")
    }

    private suspend fun Player.fireDyingDown() {
        npc<Quiz>("Hello there! Are you the volunteer who is helping us test the beacons?")
        player<Happy>("I sure am!")
        npc<Neutral>("Well, just to let you know, the fire near Blaze is dying down. You should really go back and tend to it.")
        player<Neutral>("Oh, okay. Thanks for the information.")
    }

    private suspend fun Player.allsWell() {
        player<Happy>("Just to let you know, Blaze can see the beacon clearly - all's well.")
        npc<Happy>("Wonderful news! King Roald must be so pleased.")
        player<Sad>("Well, I haven't exactly filled him in yet.")
        npc<Neutral>("Oh, but you shouldn't delay! King Roald has so many sleepless nights about the security of Misthalin and he'll be very keen to hear that everything is working smoothly.")
        player<Neutral>("Yes. I suppose I should pay him a visit.")
    }

    private suspend fun Player.chatter() {
        npc<Happy>("Very well, thank you. We're ever so grateful for your help in testing the beacon network.")
        player<Neutral>("Oh, it was no big deal. You're doing most of the hard work, standing watch like that.")
        npc<Neutral>("To be honest, I'd intended to become an 'Arcanist', but due to an administrative error, I ended up being put forward as an 'Arsonist'.")
        player<Neutral>("Go figure.")
        npc<Happy>("Still, things worked out for the best. It's a great honour to play such an important role in protecting the kingdom.")
    }
}
