package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class Elkoy : Script {

    init {
        npcOperate("Follow", "elkoy_tree_gnome_village,elkoy_tree_gnome_village_2,elkoy_tree_gnome_village_4") { (target) ->
            if (quest("tree_gnome_village") == "unstarted") {
                return@npcOperate
            }
            escort(out = target.tile.y < 3180)
        }

        npcOperate("Talk-to", "elkoy_tree_gnome_village,elkoy_tree_gnome_village_2,elkoy_tree_gnome_village_3,elkoy_tree_gnome_village_4") { (target) ->
            // Elkoy stands at both ends of the maze, at the village end he offers to lead the way out
            val out = target.tile.y < 3180
            when (quest("tree_gnome_village")) {
                "unstarted" -> introduction(out)
                "started" -> orbStolen(out)
                "logs_delivered", "coordinates_obtained", "stronghold_open" -> retrieveOrb(out)
                "orb_recovered" -> orbRecovered(out)
                "hunt_warlord" -> pillaged(out)
                "warlord_defeated", "orbs_recovered" -> hero(out)
                "completed" -> completed(out)
            }
        }
    }

    private suspend fun Player.introduction(out: Boolean) {
        player<Neutral>("Hello there.")
        npc<Neutral>(if (out) "Hello, welcome to our village. I'm Elkoy the tree gnome." else "Hello, welcome to our maze. I'm Elkoy the tree gnome.")
        player<Neutral>(if (out) "I haven't heard of your sort before." else "I haven't heard of your sort.")
        npc<Neutral>("There's not many of us left. Once you could find tree gnomes anywhere in the world, now we hide in small groups to avoid capture.")
        player<Neutral>("Capture by whom?")
        npc<Neutral>("Tree gnomes have been hunted for so called 'fun' since as long as I can remember.")
        npc<Neutral>("Our main threat nowadays are General Khazard's troops. They know no mercy, but are also very dense. They'll never find their way through our maze.")
        npc<Neutral>("Have fun.")
    }

    private suspend fun Player.orbStolen(out: Boolean) {
        npc<Neutral>("Oh my! The orb, they have the orb. We're doomed.")
        player<Neutral>("Perhaps I'll be able to get it back for you.")
        npc<Neutral>(if (out) "Would you like me to show you the way out?" else "Would you like me to show you the way to the village?")
        offerEscort(out, "Here we are. I hope you get the orb back soon.", follow = false)
    }

    private suspend fun Player.retrieveOrb(out: Boolean) {
        player<Neutral>("Hello.")
        if (out) {
            npc<Neutral>("You must retrieve the orb, or this village is doomed.")
            npc<Neutral>("Would you like me to show you the way out?")
        } else {
            npc<Neutral>("You must retrieve the orb, or the gnome village is doomed. Would you like me to guide you there?")
        }
        offerEscort(out, "Here we are. I hope you get the orb back soon.", follow = false)
    }

    private suspend fun Player.orbRecovered(out: Boolean) {
        if (!inventory.contains("orb_of_protection")) {
            // TODO not seen in recordings
            player<Neutral>("Hello Elkoy.")
            npc<Neutral>("You're back! And the orb?")
            player<Neutral>("No, I'm afraid not.")
            npc<Neutral>("Please, we must have the orb if we are to survive. Do you need me to show you through the maze?")
            offerEscort(out, "Please help us get our orb back.", follow = false)
            return
        }
        if (out) {
            player<Neutral>("Hello Elkoy. I have the orb.")
            npc<Neutral>("Take it to King Bolren, I'm sure he'll be pleased to see you.")
            choice {
                option<Neutral>("Alright, I'll do that.")
                option<Neutral>("Can you guide me out of the maze now?") {
                    // TODO reply not seen in recordings
                    npc<Neutral>("Ok then, follow me.")
                    escort(out)
                    npc<Neutral>("elkoy_tree_gnome_village", "Please return with our orb soon.")
                }
            }
            return
        }
        player<Neutral>("Hello Elkoy.")
        npc<Neutral>("You're back! And the orb?")
        player<Neutral>("I have it here.")
        npc<Neutral>("You're our saviour. Please return it to the village and we are all saved. Would you like me to show you the way to the village?")
        offerEscort(out, "Here we are. Take the orb to King Bolren, I'm sure he'll be pleased to see you.")
    }

    private suspend fun Player.pillaged(out: Boolean) {
        // TODO not seen in recordings
        player<Neutral>("Hello Elkoy.")
        npc<Neutral>("Did you hear?")
        npc<Neutral>("Khazard's men have pillaged the village! They slaughtered many, and took the other orbs in an attempt to lead us out of the maze. When will the misery end?")
        npc<Neutral>(if (out) "Would you like me to show you the way out?" else "Would you like me to show you the way to the village?")
        offerEscort(out, if (out) "Please help us find the orbs." else "Here we are. Despite what has happened here, I hope you feel welcome.")
    }

    private suspend fun Player.hero(out: Boolean) {
        player<Neutral>("Hello Elkoy.")
        npc<Neutral>("You truly are a hero.")
        player<Neutral>("Thanks.")
        npc<Neutral>("You saved us by defeating the warlord. I'm humbled and wish you well.")
        npc<Neutral>(if (out) "Would you like me to show you the way out?" else "Would you like me to show you the way to the village?")
        offerEscort(out, if (out) "Here we are. Have a safe journey." else "Here we are. Feel free to have a look around.")
    }

    private suspend fun Player.completed(out: Boolean) {
        player<Happy>("Hello Elkoy.")
        npc<Happy>(if (out) "Hi there, I hope life is treating you well. Would you like me to show you the way out of the village?" else "Hi there, I hope life is treating you well. Would you like me to show you the way to the village?")
        offerEscort(out, if (out) "Here we are. Have a safe journey." else "Here we are. Feel free to have a look around.")
    }

    private suspend fun Player.offerEscort(out: Boolean, arrival: String, follow: Boolean = true) {
        choice {
            option<Neutral>("Yes please.") {
                if (follow) {
                    npc<Neutral>("Ok then, follow me.")
                }
                escort(out)
                npc<Neutral>("elkoy_tree_gnome_village", arrival)
            }
            option<Neutral>("No thanks Elkoy.") {
                npc<Neutral>("Ok then, take care.")
            }
        }
    }

    private suspend fun Player.escort(out: Boolean) {
        statement("Elkoy escorts you through the maze...", clickToContinue = false)
        open("fade_out")
        delay(3)
        tele(if (out) Tile(2504, 3192) else Tile(2515, 3159))
        delay(1)
        open("fade_in")
        delay(3)
        close("dialogue_message_np1")
    }
}
