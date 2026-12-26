package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male

/**
 * https://runescape.wiki/w/Transcript:Orry
 */
class Orry : Script {

    init {
        npcOperate("Talk-to", "orry_wilderness_2") {
            player<Happy>("Hi there! What are you up to today?")
            npc<Neutral>("Man, I'd just be chillin', takin' it easy, like, but there's so much to do.")
            player<Quiz>("Oh? Like what?")
            npc<Neutral>("Sorry, ${if (male) "dude" else "dudette"}, I know it's a total bummer, but I've got to focus right now. Catch ya later, yeah?")
            player<Happy>("Oh, sure. Good luck with everything.")
        }

        npcOperate("Talk-to", "orry_wilderness_3") { (target) ->
            if (!helps("orry_wilderness")) {
                friendIsAiling()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.friendIsAiling() {
        player<Happy>("Hi, there. I was wondering if you could help me ou-")
        npc<Sad>("Like, I can't possibly tune in to your wavelength right now, man! I'm way too angstin'.")
        player<Quiz>("What's wrong?")
        npc<Sad>("It's my friend, Johnathon, in the Jolly Boar, like. He's really ailin', and I'm stuck watchin' this beacon so I can't help out.")
        player<Sad>("I'm sorry to hear that. If it hel-")
        npc<Sad>("Look, just don't even talk to me, okay? I need some head space, like. Johnathon's my best friend, man.")
        statement("Orry won't help you until his friend is feeling better. You can find out more by starting the <blue>Family Crest<black> quest.")
    }

    private suspend fun Player.chatter() {
        npc<Neutral>("Man, I'd just be chillin', takin' it easy, like, but there's so much to do!")
        player<Quiz>("Oh? Like what?")
        npc<Neutral>("Well, there's these beacons, man. They need lookin' after.")
        player<Quiz>("Isn't it exhausting, constantly keeping your eyes peeled like that?")
        npc<Neutral>("Well, actually, staring intently at anything for too long can be a strain on one's eyes.")
        npc<Neutral>("And when I'm not doin' that, I need to keep the peepers glued to the horizon, constantly watching for signs of trouble.")
        player<Neutral>("That does sound like a lot of work!")
        npc<Happy>("Totally, like. Can't wait to meet up with Johnathon later at the Jolly Boar - I'm *parched*!")
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("My eyes are pretty awesome - I can tell you all about the beacons in either direction, like, as long as the fires are lit.")
        npc<Neutral>("To tell you about the other ones, I'd need the help of a macaw, like.")
        player<Quiz>("A macaw?")
        npc<Neutral>("Yeah. Macaws can fly high into the air and see things that are much further away, like.")
        npc<Neutral>("They are also highly intelligent and can be trained up to, like, to return with the exact information I'd need to tell you everything about the beacon network.")
    }
}
