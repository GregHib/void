package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * https://runescape.wiki/w/Transcript:Crate_(NPC)
 */
class Crate : Script {

    init {
        npcOperate("Talk-to", "crate_wilderness_2") {
            npc<Angry>("What you doing here? No one told Crate to expect visitors!")
            player<Confused>("Huh? Wait, what's going on here?")
            npc<Neutral>("Not authorised to tell. It too important.")
            player<Neutral>("Well, it looks like you're just standing around, daydreaming about rocks.")
            npc<Angry>("It much more important - and top secret! Crate too important troll to talk to likes of you.")
            player<Neutral>("Okay, fine. Catch you later.")
        }

        npcOperate("Talk-to", "crate_wilderness_3") { (target) ->
            if (!helps("crate_wilderness")) {
                hungry()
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
        npc<Neutral>("Hmm, pressure of job very great, but I strong and eyes are sharp. They only pick very important trolls for this sort of job.")
        player<Neutral>("You must feel very proud.")
        npc<Neutral>("Of course. But, having so many trolls respect me and having so much work to do make me very, very hungry.")
        player<Neutral>("Hmm, must be difficult.")
        npc<Neutral>("Oh, it is. Someone like you could never understand.")
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("Hmm, me have sharp eyes, can see very far. Can tell you all about lit beacons in both directions from here. But, little flappy macaw can see much further still.")
        player<Quiz>("Flappy macaw?")
        npc<Neutral>("If you brings Crate a little flappy macaw, I tell you anything you want to know about ALL de beacons!")
        npc<Neutral>("Macaw can fly high into air and see long distance. They smart enough to report about things very much far away.")
    }

    private suspend fun Player.hungry() {
        val raw = inventory.contains("raw_lava_eel")
        val cooked = inventory.contains("lava_eel")
        if (!raw && !cooked) {
            npc<Angry>("What you doing here? No one told Crate to expect visitors!")
            player<Neutral>("I'm helping King Roald test the fire beacon network.")
            npc<Neutral>("Hmph, no one tell me about it. But, while you here, maybe you could be of use.")
            player<Quiz>("How so?")
            npc<Neutral>("I very hungry. Want some lava eel. You bring some to me.")
            player<Angry>("What? I'm not an errand ${if (male) "boy" else "girl"}! I'm here to help test these beacons.")
            npc<Quiz>("We talk about that later. For now, me hungry. You bring some lava eel for me or not?")
            choice {
                option<Neutral>("Fine, I'll bring you some lava eel.") {
                    npc<Neutral>("Good. And hurry. It matter of great importance.")
                    player<Neutral>("Sure.")
                }
                option<Angry>("Keep dreaming!") {
                    npc<Angry>("Then begone, before I lose temper.")
                }
            }
            return
        }
        npc<Angry>("Halt! Who goes there?")
        player<Neutral>("Oh, don't worry, it's just me.")
        npc<Quiz>("Do I know you? Are you supposed to be here? Wait minute, I smell lava eel! Is dat for me?")
        choice {
            option<Happy>("Yes, it's all yours, if you want it.") {
                if (raw && cooked) {
                    choice("Which lava eel do you want to give to Crate?") {
                        option("Raw.") {
                            feed("raw_lava_eel")
                        }
                        option("Cooked.") {
                            feed("lava_eel")
                        }
                    }
                } else {
                    feed(if (raw) "raw_lava_eel" else "lava_eel")
                }
            }
            option<Neutral>("Nope, it's all for me.") {
                npc<Angry>("Then begone, before I lose temper.")
            }
        }
    }

    private suspend fun Player.feed(eel: String) {
        if (!inventory.remove(eel)) {
            return
        }
        set("beacon_crate_eel", true)
        npc<Happy>("Thank you very much. Lava eel my very favourite.")
        player<Happy>("Glad you like it.")
        npc<Happy>("Very grateful. If you need any help, let me know.")
    }
}
