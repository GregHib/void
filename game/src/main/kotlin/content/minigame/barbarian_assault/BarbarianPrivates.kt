package content.minigame.barbarian_assault

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

/**
 * The ranks about the outpost and the recruitment rooms
 * https://oldschool.runescape.wiki/w/Transcript:Private_Paldo and the other three
 */
class BarbarianPrivates : Script {
    init {
        npcOperate("Talk-to", "private_paldo_barbarian_assault_lobby") {
            player<Neutral>("Hi, soldier.")
            npc<Happy>("Why, hello there!")
            player<Neutral>("You seem like a jolly chap.")
            npc<Happy>("And why not? 'Tis a greeeaat day!")
            player<Neutral>("Well, I suppose it is.")
        }

        npcOperate("Talk-to", "private_pendron") {
            player<Neutral>("Hi there.")
            npc<Quiz>("Don't suppose you've seen a battleaxe around here?")
            player<Neutral>("A battleaxe? Nope, afraid not.")
            npc<Sad>("The captain is going to kill me if he finds out I've lost my weapon.")
        }

        npcOperate("Talk-to", "private_pierreb") {
            player<Quiz>("Hello. So you're just a private?")
            npc<Neutral>("Show some respect! It's more than you'll achieve.")
            player<Neutral>("I beg to differ. I'm in perfect shape!")
            npc<Neutral>("Prove it!")
            player<Quiz>("How?")
            npc<Neutral>("Give me five star jumps!")
            animDelay("drill_demon_starjump")
            npc<Neutral>("Five sit-ups!")
            animDelay("drill_demon_situp")
            npc<Neutral>("Run on the spot!")
            animDelay("drill_demon_jog")
            npc<Neutral>("Okay. Maybe you have what it takes. Best you speak with the captain.")
        }

        npcOperate("Talk-to", "private_paldon") {
            player<Neutral>("Hi.")
            npc<Scared>("Shhh. Don't talk to me.")
            player<Quiz>("What? Why?")
            npc<Scared>("If I'm seen slacking off by talking to you, I'll be in deep trouble!")
            player<Neutral>("Oh... Sorry.")
        }

        // "Sambur will explain the quickplay room to players" https://runescape.wiki/w/Sergeant_Sambur?oldid=4854054
        npcOperate("Talk-to", "sergeant_sambur") {
            // TODO proper messages
            player<Quiz>("What's in there?")
            npc<Neutral>("That's the quick start room. Tell us which role you'd like to play as you go in, and once there are enough of you to cover all of them we'll start a game for you.")
            npc<Neutral>("You'll all begin on the lowest wave any of you are on, so be warned if you've come a long way.")
        }
    }
}
