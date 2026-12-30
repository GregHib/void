package content.minigame.castle_wars

import content.entity.combat.killer
import content.entity.player.bank.bank
import content.minigame.castle_wars.CastleWars.Companion.lanthus
import content.minigame.castle_wars.CastleWars.Companion.playingList
import content.minigame.castle_wars.CastleWars.Companion.playingTeam
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

/**
 * Kills, tickets, capes and the scoreboard shown to players at the end of a game
 */
class CastleWarsRewards : Script {
    init {
        playerDeath {
            val team: String = get("castle_wars_team") ?: return@playerDeath
            recordKill(team)
        }
    }

    /**
     * Credits the killer of a dying player if they're on the opposing team
     */
    private fun Player.recordKill(team: String) {
        val attacker = killer as? Player ?: return
        val attackerTeam = playingTeam(attacker) ?: return
        if (playingTeam(this) == null || attackerTeam == team) {
            return
        }
        val kills = attacker.inc("castle_wars_kills")
        attacker.inc("castle_wars_total_kills")
        lanthus().inc("castle_wars_${attackerTeam}_kills")
        if (kills == KILL_STREAK) {
            // https://youtu.be/5g30mPtSkx8?t=132
            val title = if (attackerTeam == "saradomin") "the might of Saradomin" else "the wrath of Zamorak"
            for (member in playingList("saradomin") + playingList("zamorak")) {
                member.message("<b><red>${attacker.name} is $title!")
            }
        }
    }

    companion object {
        private const val KILL_STREAK = 10
        private val CAPES = listOf("flag", "kills", "hobbyist", "enthusiast", "professional")

        class Summary(
            val saradomin: Int,
            val zamorak: Int,
            val saradominKills: Int,
            val zamorakKills: Int,
            val mostKills: String,
            val mostCaptures: String,
            val topKiller: Player?,
            val topCapturer: Player?,
        ) {
            val winner: String? = when {
                saradomin > zamorak -> "saradomin"
                zamorak > saradomin -> "zamorak"
                else -> null
            }
        }

        /**
         * The results of the game, read before the game's state is reset
         */
        fun summarise(players: List<Player>): Summary {
            val lanthus = lanthus()
            val topKiller = players.maxByOrNull { it["castle_wars_kills", 0] }?.takeIf { it["castle_wars_kills", 0] > 0 }
            val topCapturer = players.maxByOrNull { it["castle_wars_flags_captured", 0] }?.takeIf { it["castle_wars_flags_captured", 0] > 0 }
            return Summary(
                saradomin = lanthus["castle_wars_saradomin_score", 0],
                zamorak = lanthus["castle_wars_zamorak_score", 0],
                saradominKills = lanthus["castle_wars_saradomin_kills", 0],
                zamorakKills = lanthus["castle_wars_zamorak_kills", 0],
                // https://youtu.be/ZSx_uoeSDl8?t=1194
                topKiller = topKiller,
                topCapturer = topCapturer,
                mostKills = topKiller?.let { "${it.name} (${it["castle_wars_kills", 0]})" } ?: "-----",
                mostCaptures = topCapturer?.let { "${it.name} (${it["castle_wars_flags_captured", 0]})" } ?: "-----",
            )
        }

        fun reward(player: Player, team: String, playTime: Int, summary: Summary) = with(player) {
            val winner = summary.winner
            // 2 for a win, 1 for a draw, 0 for a loss: https://oldschool.runescape.wiki/w/Castle_Wars
            val total = Settings["castleWars.gameMinutes", 20]
            val minimumPlay = Settings["castleWars.minPlayMinutes", 15].coerceAtMost(total)
            val eligible = playTime >= TimeUnit.MINUTES.toTicks(minimumPlay)
            val tickets = when {
                !eligible || (winner != null && winner != team) -> 0
                winner == team -> 2
                else -> 1
            }
            if (tickets > 0 && !inventory.add("castle_wars_ticket_gold", tickets)) {
                bank.add("castle_wars_ticket_gold", tickets)
                message("Your Castle Wars tickets have been sent to your bank.") // TODO proper message
            }
            if (winner == team) {
                set("youre_the_dirty_rascal_task", true)
            }
            val games = inc("castle_wars_games_played")
            inc("castle_wars_total_tickets", tickets)
            unlockCapes(games, summary)
            val result = when (winner) {
                null -> "It was a draw!" // https://youtu.be/ZSx_uoeSDl8?t=1194
                team -> "You won!" // https://youtu.be/y5CsLeDx4MU?t=4274
                else -> "You lost!" // https://youtu.be/y5CsLeDx4MU?t=1277
            }
            if (!eligible) {
                message("You must spend at least $minimumPlay minutes in a game to earn tickets.")
            }
            jingle(
                when (winner) {
                    null -> "castle_wars_draw"
                    team -> "castle_wars_win"
                    else -> "castle_wars_loss"
                },
            )
            showSummary(result, tickets, summary)
        }

        /**
         * Capes are unlocked for purchase by being the player named with the most captures or kills, or by the number of games played
         */
        private fun Player.unlockCapes(games: Int, summary: Summary) {
            if (summary.topCapturer === this) {
                unlockCape("flag")
            }
            if (summary.topKiller === this) {
                unlockCape("kills")
            }
            if (games >= 500) {
                unlockCape("hobbyist")
            }
            if (games >= 1000) {
                unlockCape("enthusiast")
            }
            if (games >= 5000) {
                unlockCape("professional")
            }
        }

        private fun Player.unlockCape(type: String) {
            if (get("castle_wars_${type}_cape_unlocked", false)) {
                return
            }
            set("castle_wars_${type}_cape_unlocked", true)
            // https://youtu.be/y5CsLeDx4MU?t=2773 https://youtu.be/BpU1PHc7fDU?t=3
            message("Congratulations! You can now buy the Castle Wars $type cape from the shop.")
        }

        /**
         * The scoreboard shown at the end of a game
         */
        private fun Player.showSummary(result: String, tickets: Int, summary: Summary) {
            val id = "castle_wars_game_end"
            open(id)
            interfaces.sendText(id, "title", result)
            interfaces.sendText(id, "zamorak_score", summary.zamorak.toString())
            interfaces.sendText(id, "saradomin_score", summary.saradomin.toString())
            interfaces.sendText(id, "zamorak_kills", summary.zamorakKills.toString())
            interfaces.sendText(id, "saradomin_kills", summary.saradominKills.toString())
            interfaces.sendText(id, "most_kills", summary.mostKills)
            interfaces.sendText(id, "most_captures", summary.mostCaptures)
            interfaces.sendText(id, "tickets_won", tickets.toString())
            interfaces.sendText(id, "total_tickets", get("castle_wars_total_tickets", 0).toString())
            interfaces.sendText(id, "total_kills", get("castle_wars_total_kills", 0).toString())
            interfaces.sendText(id, "total_captures", get("castle_wars_total_captures", 0).toString())
            interfaces.sendText(id, "games_played", get("castle_wars_games_played", 0).toString())
            for (type in CAPES) {
                val unlocked = get("castle_wars_${type}_cape_unlocked", false)
                interfaces.sendVisibility(id, "${type}_cape_unlocked", unlocked)
                interfaces.sendVisibility(id, "${type}_cape_locked", !unlocked)
                if (unlocked) {
                    interfaces.sendItem(id, "${type}_cape", Item("castle_wars_${type}_cape"))
                }
            }
        }
    }
}
