package content.minigame.barbarian_assault

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

class CaptainCain : Script {

    init {
        npcOperate("Talk-to", "captain_cain_barbarian_outpost") {
            player<Quiz>("Hello. What's this place?")
            npc<Angry>("Why you wretched Son-of-a-Big-Nosed-Warty-Smelly-Goblin! How dare you speak to a commanding officer like that?")
            player<Confused>("I...err... What?")
            npc<Angry>("Stand straight! Chest out, shoulders back!")
            player<Neutral>("Okay, okay.")
            npc<Angry>("You'll address me as captain!")
            player<Neutral>("Yea...yes, captain!")
            npc<Neutral>("Better. Now what is a low-life, pathetic excuse for a human being doing sniffing around my arena?")
            player<Neutral>("Exploring, captain. Looked like a chance for combat, sir!")
            npc<Angry>("And you think you have what is necessary to take on the Penance? No chance.")
            player<Neutral>("With respect, captain, I don't understand what this place is.")
            npc<Neutral>("You really are useless, aren't you? Very well, make the most of this because I don't suffer idiots easily! This is the Barbarian Assault arena. You want to sign up with us?")
            choice {
                option<Neutral>("Sir, yes sir!") {
                    npc<Neutral>("Then listen closely.")
                    tutorial()
                }
                option<Neutral>("Nah, sounds boring.")
            }
        }

        npcOperate("Tutorial", "captain_cain_barbarian_outpost") {
            tutorial()
        }
    }

    // TODO the arena tour, roles and the rest of the activity
    private suspend fun Player.tutorial() {
        // Source: "Fremennik achievements" page of the RuneScape Wiki, January 2011
        if (inventory.items.any { it.id.endsWith("_rune") || it.id.endsWith("_arrow") }) {
            npc<Angry>("You can't bring runes or arrows in here!") // TODO proper message
            return
        }
        npc<Neutral>("Fight back enough waves of Penance and you'll earn Honour points to spend on rewards. Take a look.") // TODO proper message
        open("barbarian_assult_rewards")
        set("assaulted_goodies_task", true)
    }
}
