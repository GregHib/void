package content.minigame.barbarian_assault

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.modal.book.openBook
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Captain_Cain, https://oldschool.runescape.wiki/w/Transcript:Captain_Cain
 */
class CaptainCain : Script {
    init {
        npcOperate("Talk-to", "captain_cain_barbarian_outpost") {
            if (get("barbarian_assault_tutorial", 0) == 0) {
                introduction()
                return@npcOperate
            }
            player<Neutral>("Hi...I mean, $name reporting, sir!")
            npc<Angry>("Straighten that back when you talk to me! You want my help?")
            menu()
        }

        npcOperate("Tutorial", "captain_cain_barbarian_outpost") {
            if (get("barbarian_assault_tutorial", 0) == 0) {
                message("You'd best introduce yourself first!")
                return@npcOperate
            }
            train()
        }

        itemOption("Read", "queen_help_book") {
            openBook("queen_help_book")
        }
    }

    private suspend fun Player.introduction() {
        player<Neutral>("Hello. What's this place?")
        npc<Angry>("Why you wretched Son-of-a-Big-Nosed-Warty-Smelly-Goblin! How dare you speak to a commanding officer like that?")
        player<Confused>("I...err... What?")
        npc<Angry>("Stand straight! Chest out, shoulders back!")
        player<Confused>("Okay, okay.")
        npc<Angry>("You'll address me as captain!")
        player<Neutral>("Yea...yes, captain!")
        npc<Angry>("Better. Now what is a low-life, pathetic excuse for a human being doing sniffing around my arena?")
        player<Neutral>("Exploring, captain. Looked like a chance for combat, sir!")
        npc<Angry>("And you think you have what is necessary to take on the Penance? No chance.")
        player<Neutral>("With respect, captain, I don't understand what this place is.")
        npc<Angry>("You really are useless, aren't you? Very well, make the most of this because I don't suffer idiots easily! This is the Barbarian Assault arena. You want to sign up with us?")
        choice {
            option<Neutral>("Sir, yes sir!") {
                npc<Angry>("Then listen closely.")
                set("barbarian_assault_tutorial", 1)
                train()
            }
            option("Nah, sounds boring.") {
                boring()
            }
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Neutral>("Sir! Can we do some training?") {
                npc<Angry>("Again? Very well. Listen closely this time!")
                train()
            }
            option<Neutral>("Sir! Could I change my current wave?") {
                if (get("barbarian_assault_tutorial", 0) <= AssaultTutorial.SECTIONS) {
                    npc<Angry>("What? Finish with your training first, soldier!")
                    menu()
                    return@option
                }
                if (get("barbarian_assault_wave", 1) == 1) {
                    npc<Angry>("You can only change it down to wave 1, and you're already on wave 1!")
                    player<Neutral>("Ah, I see. Thanks anyway.")
                    menu()
                    return@option
                }
                CommanderConnad.resetWave(this, "captain")
            }
            // "You will have to ask Captain Cain for another" https://runescape.wiki/w/Queen_help_book?oldid=4396944
            if (get("barbarian_assault_tutorial", 0) > AssaultTutorial.SECTIONS && !ownsItem("queen_help_book")) {
                option<Neutral>("Sir! Could I have a Queen Help book?") {
                    giveBook(this)
                }
            }
            option("Nah, sounds boring.") {
                boring()
            }
        }
    }

    /**
     * Those carrying anything which isn't allowed in the arena are sent off to get rid of it
     */
    private suspend fun Player.train() {
        if (!AssaultRooms.allowed(this)) {
            npc<Angry>("captain_cain_barbarian_outpost", "Wait a minute! I'm not giving a tutorial to someone carrying that stuff.")
            return
        }
        open("barbarian_assault_tutorial")
    }

    private suspend fun Player.boring() {
        player<Neutral>("Nah, sounds boring.")
        npc<Angry>("Boring? You'll get nowhere with that kind of attitude! Drop and give me ten!")
        choice {
            option("Maybe next time. I need to go wash my hair.") {
                player<Neutral>("Maybe next time, I need to go wash my hair.")
                npc<Angry>("You'll do as I say!")
                player<Confused>("Arrrghhh. Okay, okay!")
                pushUps()
            }
            option<Neutral>("Sir, yes sir!") {
                npc<Angry>("Good to see you've learned some respect. Make it five.")
                pushUps()
                player<Neutral>("Yes sir!")
            }
            option("But I already did...") {
                player<Neutral>("But I already did!")
                npc<Angry>("You did?")
                player<Neutral>("Sir, yes sir!")
                npc<Angry>("I don't trust you in the slightest. Do as I tell you!")
                pushUps()
            }
        }
    }

    private suspend fun Player.pushUps() {
        animDelay("drill_demon_pushup")
    }

    companion object {
        suspend fun offerBook(player: Player) {
            player.npc<Angry>("captain_cain_barbarian_outpost", "So, would you like a book to remind you of your role?")
            if (player.choice(listOf("Yes please.", "No thanks.")) == 1) {
                giveBook(player)
            } else {
                player.npc<Angry>("captain_cain_barbarian_outpost", "You may regret that, but remember you can come back and get one from me at any time.")
            }
        }

        private suspend fun giveBook(player: Player) {
            if (!player.inventory.add("queen_help_book")) {
                player.player<Neutral>("I don't have enough space to carry one.")
                player.npc<Angry>("captain_cain_barbarian_outpost", "Well, you can come back and get one from me at any time.")
                return
            }
            player.item("queen_help_book", "Captain Cain gives you the book.")
        }
    }
}
