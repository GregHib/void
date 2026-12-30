package content.minigame.soul_wars

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.soul_wars.SoulWarsTutorial.Companion.startTutorial
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Nomad and Zimberfizz in their camp. Nomad explains the game and offers a demonstration of it.
 * The wording is read from recordings made the week it was released: https://youtu.be/afh7G1-4cMs
 */
class SoulWarsNomad : Script {
    init {
        // https://runescape.wiki/w/Transcript:Nomad's_Requiem
        npcOperate("Talk-to", "zimberfizz") {
            npc<Happy>("zimberfizz_2", "Wotcha guv'na!")
            npc<Angry>("nomad_soul_wars_2", "Hey! Talk to me if you want to know anything worth knowing.")
            npc<Neutral>("zimberfizz_2", "Best talk to his highness over there, 'fore he gets his knickers in a twist.")
        }

        // Once Nomad's Requiem is finished Zimberfizz runs the camp
        npcOperate("Talk-to", "nomad_soul_wars,zimberfizz_3") {
            if (!get("soul_wars_met_nomad", false)) {
                introduce()
                return@npcOperate
            }
            npc<Happy>(host(this), if (questCompleted("nomads_requiem")) "Wotcha guv'na!" else "Aha, you again. How can I help?")
            choice {
                option<Quiz>("Can you tell me more about Soul Wars?") {
                    explain()
                }
                option<Quiz>("Can we talk about rewards?") {
                    open("soul_wars_rewards")
                }
                option<Neutral>("Actually, I don't want to talk to you.")
            }
        }
    }

    /**
     * The first time a player speaks to him: https://youtu.be/gvcoS03RI6M?t=138
     */
    private suspend fun Player.introduce() {
        set("soul_wars_met_nomad", true)
        player<Quiz>("What is this place?")
        npc<Neutral>(host(this), "This is Soul Wars, an ancient battleground where you must fight to crush the souls of your enemies!")
        choice {
            option<Quiz>("Can you tell me more about Soul Wars?") {
                explain()
            }
            option<Neutral>("I have to go; I think I left my house on fire.")
        }
    }

    private suspend fun Player.explain() {
        npc<Happy>(host(this), "Of course! I can give you a brief demonstration, or a book to read in your own time.")
        choice {
            option<Quiz>("Could you give me the demonstration?") {
                if (equipped(EquipSlot.Cape).isNotEmpty()) {
                    // https://youtu.be/LuGG5Gsem4Y?t=82
                    npc<Neutral>(host(this), "I'm afraid that I can't allow capes, non-combat items, or food into the battleground. Rules are rules.")
                    npc<Neutral>(host(this), "There is a bank chest here; deposit the items you don't need and speak with me again for a demonstration.")
                    return@option
                }
                npc<Neutral>(host(this), "Very well, I'll take us there now.")
                startTutorial()
            }
            option<Quiz>("The book sounds good; could I have a copy?") {
                giveGuide()
            }
            option<Quiz>("Can't I just get started?") {
                npc<Neutral>(host(this), "Just head south to the waiting rooms if you want to join a battle.") // TODO proper message
            }
        }
    }

    companion object {
        /**
         * Who runs the camp, Zimberfizz's own wording for most of what he takes over isn't known
         */
        internal fun host(player: Player) = if (player.questCompleted("nomads_requiem")) "zimberfizz_3" else "nomad_soul_wars_2" // TODO proper messages

        /**
         * Less certain wording, from a much smaller recording: https://youtu.be/yZYNSQVFfxA
         */
        internal suspend fun offerGuide(player: Player) {
            player.npc<Neutral>(host(player), "I have a copy of the Soul Wars guide here. It contains information that I didn't have time to cover.")
            player.npc<Neutral>(host(player), "You don't need to know it all to get started, but the section on burying bones could be useful.")
            player.npc<Quiz>(host(player), "Did you want to take it and read it in your own time?")
            player.choice {
                option<Happy>("Yes please.") {
                    giveGuide()
                }
                option<Neutral>("No thanks.")
            }
        }

        private suspend fun Player.giveGuide() {
            if (inventory.contains("soul_wars_guide")) {
                npc<Neutral>(host(this), "It looks like you already have one.") // What he says in the 2021 version
                return
            }
            if (!inventory.add("soul_wars_guide")) {
                message("You don't have enough inventory space.") // TODO proper message
                return
            }
            npc<Happy>(host(this), "Here you go.")
            player<Happy>("Thanks!")
        }
    }
}
