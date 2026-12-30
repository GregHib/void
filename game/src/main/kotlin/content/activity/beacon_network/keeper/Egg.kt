package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:Egg_(NPC)
 */
class Egg : Script {

    init {
        npcOperate("Talk-to", "egg_2") {
            watchingHorizon()
        }

        npcOperate("Talk-to", "egg_3") { (target) ->
            if (!helps("egg")) {
                untrusting()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.untrusting() {
        player<Quiz>("So, what exactly are you doing up here, all by yourself?")
        npc<Neutral>("Der usual. Watch fire. Watch horizon. Watch fire some more.")
        player<Neutral>("Sounds absolutely thrilling. Look, not to change the subject, but is there any way you could help me out? I've got a couple of questions.")
        npc<Neutral>("Hmm, not so sure. Maybe if you help trolls, me help you.")
        player<Happy>("Oh but I'm a great friend of the trolls. Just ask anybo- I mean any troll.")
        npc<Neutral>("Don't know. I think about it. Meanwhile, leave me alone and let me get back to watching fire.")
        statement("You must have completed <blue>Troll Romance<black> and <blue>My Arm's Big Adventure<black> in order to earn Egg's trust.")
    }

    private suspend fun Player.chatter() {
        npc<Happy>("Oh, it going great! Nice, rocky mountain. Nice, scenic dirt. Best of all, it a nice, quiet day - so far, no danger in sight, though me not stop looking.")
        watchingHorizon()
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("Hmm, me have sharp eyes, can see very far. Can tell you about all lit beacons in both directions from here. But, little flappy macaw can see much further still.")
        player<Quiz>("Flappy macaw?")
        npc<Neutral>("If you brings Egg a little flappy macaw, I tell you anything you want to know about ALL de beacons!")
        npc<Neutral>("Macaw can fly high into air and see long distance. They smart enough to report about things very much far away.")
    }

    private suspend fun Player.watchingHorizon() {
        player<Quiz>("So, what exactly are you doing up here, all by yourself?")
        npc<Neutral>("Oh, me keeping very close watch on horizon - it very important job, keeping watch for king.")
        player<Quiz>("Don't you ever get lonely?")
        npc<Happy>("Oh, not at all. There lots of rocks and sticks to talk to - dey make very good company.")
        player<Confused>("You talk to rocks and sticks?")
        npc<Happy>("Yeah, dey very good listeners.")
        player<Neutral>("Well, I can't argue with that.")
    }
}
