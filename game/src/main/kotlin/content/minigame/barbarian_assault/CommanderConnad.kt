package content.minigame.barbarian_assault

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Commander_Connad
 */
class CommanderConnad : Script {
    init {
        npcOperate("Talk-to", "commander_connad_barbarian_outpost") {
            if (get("barbarian_assault_tutorial", 0) <= AssaultTutorial.SECTIONS) {
                player<Quiz>("Hello?")
                npc<Neutral>("Sorry soldier, you don't have permission to speak with me yet. Go and talk to the Captain.")
                return@npcOperate
            }
            player<Quiz>("I believe you might be able to reward me for my progress in this arena?")
            npc<Neutral>("Well, that depends upon your skill levels for each role. What's your name, soldier?")
            player<Neutral>("$name, Sir!")
            npc<Neutral>("Okay. What exactly do you want to know, $name?")
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("Can I trade some of my points?") {
                npc<Neutral>("Of course.")
                open("barbarian_assault_rewards")
            }
            option<Quiz>("What points do I have so far, sir?") {
                val points = AssaultTeam.ROLES.map { AssaultScore.points(this, it) }
                if (points.sum() == 0) {
                    npc<Neutral>("Let me check... You have absolutely no points, whatsoever. Best you get back into that arena!")
                    return@option
                }
                val (attacker, defender, collector, healer) = points
                npc<Neutral>("Let me check... You have: $attacker Attacker Honour Points, $defender Defender Honour Points, $collector Collector Honour Points, and $healer Healer Honour Points.")
                menu()
            }
            option("Could I have a 'Queen Help' book?") {
                player<Quiz>("Could I have a Queen Help book?")
                when {
                    inventory.contains("queen_help_book") -> {
                        npc<Neutral>("You already have one!")
                        player<Neutral>("Oh yes, sorry.")
                    }
                    inventory.add("queen_help_book") -> npc<Neutral>("By all means.")
                    else -> {
                        player<Neutral>("Oh, no. Wait, I don't have enough space to carry one.")
                        npc<Neutral>("Well, you can come back and get one at any time from me.")
                    }
                }
                menu()
            }
            option<Quiz>("Could I change my current wave?") {
                if (get("barbarian_assault_wave", 1) == 1) {
                    npc<Neutral>("You do realise that you're already on wave one?")
                    player<Neutral>("Ah. Yes. Sorry about that.")
                } else {
                    resetWave(this@menu, "commander")
                }
                menu()
            }
            option<Neutral>("That is all, sir.") {
                npc<Neutral>("Very well, on your way.")
            }
        }
    }

    companion object {
        suspend fun resetWave(player: Player, officer: String) {
            val wave = player["barbarian_assault_wave", 1]
            player.npc<Neutral>("I can change it down to wave 1 and you're currently on wave $wave. I'll give you a ticket for use on the wave $wave door, so you can change your wave back to that room.")
            // https://youtu.be/HwNyiC1ijyA?t=46, https://youtu.be/ylzdrSOnGjQ?t=10
            player.choice("Reset your current wave to ${if (officer == "commander") "1" else "one"}?") {
                option<Neutral>("Yes, reset my wave to one.") {
                    npc<Neutral>("Very well.")
                    val ticket = "barbarian_assault_ticket_wave_$wave"
                    if (!inventory.add(ticket)) {
                        npc<Neutral>("You don't have enough space to carry the ticket.") // TODO proper message
                        return@option
                    }
                    set("barbarian_assault_wave", 1)
                    item(ticket, "The $officer hands you a ticket. Your Barbarian Assault wave is now 1.")
                }
                option<Neutral>("No, I want to stay on wave $wave.")
            }
        }
    }
}
