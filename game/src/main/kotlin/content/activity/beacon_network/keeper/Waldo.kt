package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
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

/**
 * https://runescape.wiki/w/Transcript:Waldo
 */
class Waldo : Script {

    init {
        npcOperate("Talk-to", "waldo_wilderness_2") {
            player<Quiz>("So, what are you up to, this fine day?")
            npc<Neutral>("Oh, just tending this fire.")
            player<Confused>("What fire? I don't see any fire.")
            npc<Neutral>("Oh, it is not lit yet.")
            player<Confused>("So, you're just standing here, watching an empty fire pit?")
            npc<Neutral>("Of course not. When tending a beacon, it's much more important to watch your surroundings than to watch the fire itself.")
            player<Quiz>("It is?")
            npc<Neutral>("Of course. One must be constantly vigilant for any sign of danger. In fact, talking to you is distracting me a bit from duties to the kingdom. I'm afraid I'll have to say goodbye now.")
            player<Sad>("Oh, right. Sorry.")
        }

        npcOperate("Talk-to", "waldo_wilderness_3") { (target) ->
            if (!helps("waldo_wilderness")) {
                intimidated()
                return@npcOperate
            }
            beaconKeeper(target) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.intimidated() {
        player<Happy>("Hello there. I was wondering if you could help me out...")
        npc<Sad>("I suppose I could, but I must admit, I feel a bit intimidated talking to someone who looks so brave and adventurous.")
        player<Quiz>("Are you being serious?")
        npc<Neutral>("Oh, quite serious. I don't feel we have enough in common for me to even begin to be able to have a conversation with you.")
        player<Confused>("So, ignoring the fact that we are, in fact, having a conversation at this very moment, are you saying that you'd help me out if... we shared some interests?")
        npc<Happy>("That's exactly it.")
        player<Quiz>("So, what are you interested in, then?")
        npc<Neutral>("Well, perhaps if you learned more about the exciting world of trade and commerce, I'd feel more able to talk to you.")
        player<Neutral>("You are a very strange individual.")
        npc<Sad>("That sort of comment doesn't help, you know.")
        statement("Waldo won't feel able to help you until you've learned more about the <blue>Grand Exchange<black>.")
    }

    private suspend fun Player.chatter() {
        npc<Neutral>("Not bad, not bad.")
        player<Quiz>("So, what are you up to, this fine day?")
        npc<Neutral>("Oh, the usual.")
        player<Quiz>("What's 'the usual'?")
        npc<Neutral>("Well, I'm keeping close watch for signs of danger and I'm constantly scanning the horizon for the glow of other beacons.")
        player<Quiz>("Is that all you think about?")
        npc<Neutral>("Oh, no. It's quite important to keep the mind active in a job like this. If you get lazy in your thinking, you might get lazy in your observation.")
        player<Quiz>("Intriguing... So, what do you think about to keep your mind active?")
        npc<Neutral>("Oh, I suppose I mostly think about my stamp collection.")
        player<Quiz>("Mostly?")
        npc<Neutral>("I also think about the birds I've seen lately.")
        player<Quiz>("Birds? You think about birds?")
        npc<Happy>("Yes. I am an avid ornithologist.")
        player<Happy>("You like birdwatching, eh? You must see a lot of birds on the job!")
        npc<Happy>("Oh, quite. It's very convenient to have a hobby that integrates so well with one's career.")
    }
}
