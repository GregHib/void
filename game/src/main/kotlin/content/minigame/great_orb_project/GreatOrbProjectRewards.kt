package content.minigame.great_orb_project

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Frustrated
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import content.minigame.great_orb_project.GreatOrbProjectGame.Companion.opponent
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.random

/**
 * Tokens given by a player's senior wizard at the end of a game.
 */
class GreatOrbProjectRewards : Script {
    companion object {
        fun give(player: Player, game: GreatOrbProjectGame) {
            // Assumed, otherwise tokens could be earned by repeatedly leaving before the first round is over
            if (game.winners.isEmpty()) {
                return
            }
            val team = player["gop_team", ""]
            val amount = tokens(player, game, team)
            player.addOrDrop("runecrafting_guild_token", amount)
            player.message("Wizard ${if (team == "yellow") "Vief" else "Acantha"} gives you $amount tokens.", ChatType.Filter)
            val contributed = game.altars.all { player["gop_contributed_${it.rowId}", false] }
            val wins = game.wins(team)
            val ties = game.wins("")
            // Altars which weren't reached count towards the other team
            val losses = game.altars.size - wins - ties
            player.closeInterfaces()
            player.strongQueue("gop_reward", 1) {
                if (team == "yellow") {
                    vief(wins, losses, contributed)
                } else {
                    acantha(wins, losses, contributed)
                }
            }
        }

        /**
         * Altars only count in full for players who moved an orb there
         */
        private fun tokens(player: Player, game: GreatOrbProjectGame, team: String): Int {
            var tokens = 0
            for ((index, altar) in game.altars.withIndex()) {
                val winner = game.winners.getOrNull(index)
                val contributed = player["gop_contributed_${altar.rowId}", false]
                tokens += when {
                    contributed && winner == team -> 100
                    contributed && winner == "" -> 25
                    else -> 10
                }
            }
            if (game.winners.size < game.altars.size) {
                return tokens
            }
            // https://runescape.wiki/w/The_Great_Orb_Project
            val wins = game.wins(team)
            val losses = game.wins(opponent(team))
            return tokens + when {
                wins > losses -> if (World.members) 200 else 150
                wins == losses -> if (World.members) 100 else 75
                else -> 0
            }
        }

        private suspend fun Player.vief(wins: Int, losses: Int, contributed: Boolean) {
            when {
                wins > losses && !contributed -> npc<Confused>("wizard_vief", "Hmmm, our team did well, but you didn't make much of an effort did you? You must contribute at each altar!") // https://youtu.be/On1sAphh1Bo?t=83
                wins > losses -> npc<Happy>("wizard_vief", "Excellent! We claimed $wins ${"altar".plural(wins)} and Acantha's followers only got $losses! This should really put our efforts beyond that of Wizard Acantha's.") // https://youtu.be/On1sAphh1Bo?t=83
                wins == losses -> npc<Neutral>("wizard_vief", "A draw? Both teams claimed $wins ${"altar".plural(wins)}.") // TODO proper message
                wins == 0 -> npc<Frustrated>("wizard_vief", "This was a disaster! I'm making a note here: HUGE FAILURE") // https://runescape.wiki/w/The_Great_Orb_Project
                random.nextBoolean() -> npc<Quiz>("wizard_vief", "Have a nice relaxing trip, did you? You managed to capture $wins ${"altar".plural(wins)}, so I suppose that's something, but Acantha's followers took $losses!")
                else -> npc<Shock>("wizard_vief", "You captured $wins ${"altar".plural(wins)}, but you let Acantha's followers take $losses! At this rate, the science of Runecrafting will never progress.")
            }
            if (wins < losses && !contributed) {
                npc<Angry>("wizard_vief", "Well, it's no wonder we lost! You didn't make much of an effort did you? You must contribute at each altar if we are to win!")
            }
        }

        private suspend fun Player.acantha(wins: Int, losses: Int, contributed: Boolean) {
            when {
                wins > losses && !contributed -> npc<Confused>("wizard_acantha", "Hmmm, our team did well, but you didn't make much of an effort did you? You must contribute at each altar!") // TODO proper message
                wins > losses -> npc<Happy>("wizard_acantha", "Well done! You saved $wins ${"altar".plural(wins)} and Vief's team only got $losses.") // TODO proper message
                wins == losses -> npc<Frustrated>("wizard_acantha", "A stalemate? I could have done better blindfolded. How can you expect to save the altars when both teams claimed $wins ${"altar".plural(wins)}?") // https://youtu.be/01EWnc60K6o?t=419
                wins == 0 -> npc<Sad>("wizard_acantha", "No altars? Did you even pay attention when I explained what you were supposed to do? You let Vief's team get $losses altars.")
                else -> npc<Sad>("wizard_acantha", "You only saved $wins ${"altar".plural(wins)}. You let Vief's team get $losses altars.") // TODO proper message
            }
            if (wins < losses && !contributed) {
                npc<Angry>("wizard_acantha", "Well, it's no wonder we lost! You didn't make much of an effort did you? You must contribute at each altar if we are to win!")
            }
        }
    }
}
