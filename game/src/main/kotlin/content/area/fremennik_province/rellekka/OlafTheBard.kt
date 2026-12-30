package content.area.fremennik_province.rellekka

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

class OlafTheBard : Script {

    init {
        // https://runescape.wiki/w/Transcript:Olaf_the_Bard
        npcOperate("Talk-to", "olaf_the_bard") {
            if (!questCompleted("fremennik_trials")) {
                player<Quiz>("Hello there. So you're a bard?")
                npc<Neutral>("I am afraid I cannot speak to outerlanders. Besides, I am busy composing an epic.")
                return@npcOperate
            }
            npc<Happy>("Hello again to you, $name. Us bards should stick together, what?")
            val destinations = destinations()
            choice {
                option("I was wondering...") {
                    player<Quiz>("I was wondering... Can I learn to play my lyre again?")
                    npc<Neutral>("Well, that is an interesting question. Let me let you into a little secret. If you make another offering to the Fossegrimen you will learn a secret melody.")
                    player<Quiz>("What kind of melody?")
                    npc<Happy>("It is the song of Rellekka. When you play it, it will bring you back to this town wherever you are in this world. We often go adventuring with bards for precisely this reason. No matter where we have ended up we can return safe and sound to home.")
                    player<Happy>("Thanks, Olaf!")
                }
                if (destinations.size > 1) {
                    // TODO proper messages
                    option<Quiz>("Can you teach me a different melody?") {
                        chooseDestination(destinations)
                    }
                }
                option<Neutral>("I forget now...")
            }
        }
    }

    /**
     * Waterbirth Island is a reward for the hard Fremennik tasks, Jatizso and Neitiznot for the elite
     * https://runescape.wiki/w/Fremennik_sea_boots_3?oldid=3624783
     * https://runescape.wiki/w/Fremennik_sea_boots_4?oldid=3774045
     */
    private fun Player.destinations(): Map<String, String> = buildMap {
        put("rellekka", "Rellekka")
        val elite = ownsItem("fremennik_sea_boots_4")
        if (elite || ownsItem("fremennik_sea_boots_3")) {
            put("waterbirth", "Waterbirth Island")
        }
        if (elite) {
            put("jatizso", "Jatizso")
            put("neitiznot", "Neitiznot")
        }
    }

    private suspend fun Player.chooseDestination(destinations: Map<String, String>) {
        npc<Quiz>("Of course. Where would you like your lyre to take you?")
        choice {
            for ((id, name) in destinations) {
                option("$name.") {
                    set("lyre_destination", id)
                    npc<Happy>("Then I shall teach you the song of $name.")
                }
            }
        }
    }
}
