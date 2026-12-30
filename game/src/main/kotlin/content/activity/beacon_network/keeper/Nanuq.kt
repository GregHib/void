package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax

/**
 * https://runescape.wiki/w/Transcript:Nanuq
 */
class Nanuq : Script {

    init {
        npcOperate("Talk-to", "nanuq_2") {
            if (hasMax(Skill.Summoning, 81)) {
                chatter()
            } else {
                growl()
            }
        }

        npcOperate("Talk-to", "nanuq_3") { (target) ->
            if (!helps("nanuq")) {
                growl()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.growl() {
        npc<Angry>("Grrrrrrrrrrr. Groooowliowlioooo!")
    }

    private suspend fun Player.chatter() {
        npc<Quiz>("Grrrrrrrrrrr. Groooowliowlioooo!<br>(Oo, are you the snack that I ordered? I must say, I'm impressed at the speed of deliveries these days.)")
        player<Angry>("I'm no snack! You can get that thought right out of your head.")
        npc<Neutral>("Raaaargh, grrrrrrowl groooo.<br>(Sincerest apologies, my mistake.)")
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("Grrroooorrgh.<br>(I can tell you about the beacons in either direction, up to and including the first one that's out.)")
        npc<Neutral>("Grrrummmbberggrah.<br>(Of course, a macaw has much sharper eyes than I do. If I could work with a macaw, we could tell you about the entire beacon network.)")
        player<Quiz>("A macaw?")
        npc<Neutral>("Grrrummmbble.<br>(Yes. Macaws have the ability to fly high into the air and see things that are much further away.)")
        npc<Neutral>("Grrr-bah.<br>(They are also highly intelligent and can be trained to provide the exact information needed for a complete overview of the beacon network.)")
    }
}
