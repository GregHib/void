package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name

/**
 * https://runescape.wiki/w/Transcript:Brother_Fintan
 */
class BrotherFintan : Script {

    init {
        npcOperate("Talk-to", "brother_fintan_2") {
            player<Happy>("Hello there! What might you be up to?")
            npc<Neutral>("Oh, I'm looking after this beacon for King Roald.")
            player<Quiz>("How is that working out for you?")
            npc<Happy>("Oh, very well, thank you. The time away from the Monastery has given me opportunity to meditate and reflect on my path in life.")
            player<Neutral>("That sounds very spiritually fulfilling.")
            npc<Happy>("It is, indeed. It's very satisfying to be able to look after one's spiritual needs while serving one's kingdom as well.")
        }

        npcOperate("Talk-to", "brother_fintan_3") { (target) ->
            if (!helps("brother_fintan")) {
                spiritualGuidance()
                return@npcOperate
            }
            beaconKeeper(target) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.spiritualGuidance() {
        npc<Happy>("Hail, traveler!")
        player<Neutral>("Yeah, hello. So, I was wondering if you might be able to help out...")
        npc<Happy>("But of course I could, pilgrim! You look as if you could, indeed, use some guidance.")
        player<Happy>("Excellent! So, here's the prob-")
        npc<Neutral>("Oh, but the problem is obvious; you're in need of spiritual development!")
        player<Confused>("But, the beac-")
        npc<Neutral>("I am looking after the beacon, ${if (male) "brother" else "sister"}. Have no worries about that. Focus on your inner development - that is what is of most importance.")
        statement("You need to have joined the <blue>Monastery<black> and have at least level <blue>53<black> Prayer before Brother Fintan will be willing to talk to you about non-spiritual matters.")
    }

    private suspend fun Player.chatter() {
        npc<Happy>("Oh, very well, thank you. The time away from the Monastery has given me opportunity to meditate and reflect on my path in life.")
        player<Neutral>("That sounds very spiritually fulfilling.")
        npc<Neutral>("It certainly is. I must admit, it's been very nice to spend some time outdoors. The Monastery is pretty stuffy this time of year, not to mention a bit boring.")
        player<Quiz>("Oh?")
        npc<Sad>("Sometimes, I really wish I'd followed my heart when picking a career, but mother did want a monk in the family. It would have broken her heart.")
        npc<Sad>("Oh, but you won't tell the abbot I said so, will you? He would be so disappointed.")
        choice {
            option<Neutral>("Of course I won't.") {
                npc<Happy>("I thank you.")
            }
            option<Happy>("It's not too late to take up another profession, you know.") {
                npc<Quiz>("Do you really think so?")
                player<Happy>("Of course!")
                npc<Sad>("But, my dear mother...")
                player<Neutral>("Well, what's to say that you can't be a monk AND do something else?")
                npc<Quiz>("A monk and something else? I'd never considered that!")
                player<Neutral>("For example, you seem to be doing a pretty good job at being both a monk and a professional fire tender at present.")
                npc<Happy>("You know, you're right! Thank you, $name, you've given me much to think about. I'm very grateful for your advice.")
            }
        }
    }
}
