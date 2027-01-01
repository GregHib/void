package content.minigame.gnomeball

import content.activity.treasure_trails.ClueScroll
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class GnomeballReferee : Script {

    init {
        npcOperate("Talk-to", "gnome_ball_referee") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            if (!Gnomeball.playing(this)) {
                // TODO unsure what the referee says to someone who isn't playing
                npc<Neutral>("Come onto the pitch if you want a game.")
                return@npcOperate
            }
            if (get("gnomeball_prize", false)) {
                prize()
                return@npcOperate
            }
            if (Gnomeball.hasBall(this)) {
                npc<Neutral>("You've already got the ball, get on with it!") // TODO proper dialogue
                return@npcOperate
            }
            if (!get("gnomeball_introduction", false)) {
                introduction(target)
                return@npcOperate
            }
            if (!get("gnomeball_in_play", false)) {
                npc<Happy>("Have a new ball!")
                throwIn(target)
                return@npcOperate
            }
            npc<Happy>("You have a ball in play. Do you need to hear the rules again?")
            choice {
                option("Yes please.") {
                    npc<Happy>("It's pretty simple really: You take the ball from me, charge at the gnome defence and try to throw the ball through the net using your ranged skill.")
                    npc<Neutral>("It's a rough game but great fun. It's also great for improving agility.")
                    rules()
                    throwIn(target)
                }
                option<Neutral>("No thanks.") {
                    npc<Neutral>("Okay, good luck.")
                }
            }
        }
    }

    private suspend fun Player.introduction(referee: NPC) {
        npc<Happy>("Hi, welcome to Gnomeball. It's pretty simple really: You take the ball from me, charge at the gnome defence and try to throw the ball through the net using your ranged skill.")
        npc<Neutral>("It's a rough game but great fun. It's also great for improving agility. So do you fancy a game?")
        choice {
            option<Neutral>("Looks too dangerous for me!") {
                npc<Neutral>("You may be right, we've seen humans die on this field.")
            }
            option<Neutral>("Okay then, I'll have a go.") {
                npc<Neutral>("Great stuff! There are few rules to Gnomeball, so it can get a bit rough.")
                rules()
                set("gnomeball_introduction", true)
                throwIn(referee)
            }
        }
    }

    private suspend fun Player.prize() {
        // A second ball while still carrying the first swaps it into the ref's care
        Gnomeball.storeBalls(this)
        if (!inventory.add("gnomeball")) {
            inventoryFull()
            return
        }
        clear("gnomeball_prize")
        npc<Happy>("Well played! Here's your gnomeball.") // TODO proper dialogue
    }

    private suspend fun Player.rules() {
        npc<Neutral>("You can pass to the green winger gnomes. Then you can make a run and they'll pass back. Otherwise, if you're feeling brave, you can just charge and dodge.")
        player<Neutral>("Sounds easy enough.")
        npc<Neutral>("The main aim is to leave with no broken limbs. I think you should be fine.")
    }

    private suspend fun Player.throwIn(referee: NPC) {
        // Playing another game means handing back a won ball
        Gnomeball.storeBalls(this)
        message("The ref throws the ball into the air.")
        referee.say("Peeeeeeeeeep")
        referee.face(this)
        referee.anim("gnome_throw")
        referee.shoot("gnomeball_travel", this, delay = 34, flightTime = 26, height = 36, endHeight = 41, curve = 60)
        sound("gnomeball_referee_throw")
        sound("gnomeball_referee_catch")
        anim("human_gnomeball_catch", delay = 27)
        delay(1)
        message("You jump up and catch it.", ChatType.Filter)
        delay(1)
        Gnomeball.giveBall(this)
    }
}
