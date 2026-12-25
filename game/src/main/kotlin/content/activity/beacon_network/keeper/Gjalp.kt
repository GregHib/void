package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Gjalp
 */
class Gjalp : Script {

    init {
        npcOperate("Talk-to", "gjalp_2") {
            npc<Angry>("I'm busy here. No time to chat.")
            player<Confused>("You don't look busy to me.")
            npc<Angry>("How little you understand.")
            player<Quiz>("Exactly what don't I understand, then?")
            npc<Angry>("It take too long to explain.")
            player<Neutral>("Well, I've got nothing urgent I need to do - please explain.")
            npc<Angry>("It not worth it. You annoy me, be off with you!")
            player<Neutral>("Right, I'll see you later then, shall I?")
            npc<Angry>("Begone!")
            player<Happy>("Bye!")
            npc<Angry>("BEGONE!")
        }

        npcOperate("Talk-to", "gjalp_3") { (target) ->
            if (!helps("gjalp")) {
                wastingTime()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.wastingTime() {
        npc<Angry>("You waste my time.")
        player<Quiz>("Pardon me?")
        npc<Angry>("I need to keep sharp eyes peeled on horizon, not talk to likes of you.")
        player<Neutral>("But, I'm here to help test the beacon network for King Roald!")
        npc<Angry>("You? You who know nothing of security?")
        player<Sad>("Bu-")
        npc<Angry>("No 'buts'! You go gain some experience of world around you, *then* come back to talk of helping.")
        statement("Gjalp will not help you until you have mastered all four floors of the <blue>Stronghold of Security<black>.")
    }

    private suspend fun Player.chatter() {
        npc<Neutral>("Very, very quiet. No danger in sight.")
        player<Happy>("That's great!")
        npc<Angry>("On contrary. Then when danger is greatest! Nothing more dangerous than danger one can't see or hear.")
        npc<Angry>("Now, unless you have good questions, begone. I must watch and listen.")
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("Hmm. My eyes good. Can tell you about all beacons in either direction, as long as they lit.")
        npc<Neutral>("I could tell about the other beacons as well, if I have help of macaw.")
        player<Quiz>("A macaw?")
        npc<Neutral>("Yes. Macaw can fly high into air and see long distance. They also very smart creatures.")
        npc<Neutral>("Macaw can fly into air and then report back about whole beacon network.")
        if (!inventory.contains("macaw_pouch")) {
            npc<Neutral>("If you give me a macaw, I can tell you about other beacons, too.")
        }
    }
}
