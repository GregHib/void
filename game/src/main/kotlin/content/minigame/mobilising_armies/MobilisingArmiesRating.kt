package content.minigame.mobilising_armies

import content.bot.isBot
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How well each player commands, an Elo rating they are never shown, so that the bots filling the empty seats of a
 * battle play about as well as they do (mobilisingArmies.botDifficulty=adaptive). Only which of the difficulties each
 * bot plays at changes. The numbers are in the mobilising_armies_rating tables, a bot's rating is its difficulty's.
 *
 * A battle counts as one result against every other army. The controller holds the ratings the armies started with
 * ("mobilising_armies_rating_<colour>") and the tick an army was out of the battle ("mobilising_armies_out_<colour>").
 */
internal object MobilisingArmiesRating {

    /**
     * The difficulty of each bot in the [seats] that [players] leave empty, their average as near the players' as it gets.
     * None when the setting has every bot play at the same difficulty.
     */
    fun levels(scenario: String, players: List<Player>, seats: Int): List<String> {
        if (players.isEmpty() || Settings["mobilisingArmies.botDifficulty", "adaptive"] != "adaptive") {
            return emptyList()
        }
        val target = players.sumOf { rating(it) } / players.size - Tables.int("mobilising_armies_rating_scenarios.$scenario.offset")
        val levels = Tables.get("mobilising_armies_bot_ratings").rows().sortedBy { it.int("rating") }
        val lower = levels.lastOrNull { it.int("rating") <= target } ?: levels.first()
        val upper = levels.firstOrNull { it.int("rating") > target } ?: levels.last()
        val gap = upper.int("rating") - lower.int("rating")
        // What is left of a seat goes to the better difficulty by chance, so a single seat averages out over many battles
        val better = if (gap == 0) 0.0 else (target - lower.int("rating")).coerceAtLeast(0) * seats / gap.toDouble()
        val count = better.toInt() + if (random.nextDouble() < better % 1) 1 else 0
        return List(seats) { if (it < count) upper.rowId else lower.rowId }
    }

    /**
     * Notes what [player] is rated as they take [colour]'s seat, every result of the battle is measured against it
     */
    fun seat(game: NPC, colour: String, player: Player) {
        game["mobilising_armies_rating_$colour"] = rating(player)
    }

    /**
     * The battle is over for [player], who may be leaving it early
     */
    fun record(player: Player, game: NPC) {
        val colour: String = player["mobilising_armies_team", "none"]
        if (!game["mobilising_armies_over", false]) {
            game["mobilising_armies_out_$colour"] = game["mobilising_armies_ticks", 0]
        }
        val results = results(game, colour)
        if (player.isBot || results.isEmpty()) {
            return
        }
        player["mobilising_armies_rating"] = next(rating(player), player["mobilising_armies_rated_games", 0], results, Tables.int("mobilising_armies_rating_scenarios.${game["mobilising_armies_scenario", ""]}.scale"))
        player.inc("mobilising_armies_rated_games")
    }

    /**
     * The rating of each other army and how [colour]'s did against it: 1 for a win, 0.5 for a draw and 0 for a loss
     */
    fun results(game: NPC, colour: String): List<Pair<Int, Double>> {
        val own = standing(game, colour)
        return game["mobilising_armies_teams", emptyList<String>()].filter { it != colour }.map { other ->
            val order = own.zip(standing(game, other)).map { (mine, theirs) -> mine.compareTo(theirs) }.firstOrNull { it != 0 } ?: 0
            game["mobilising_armies_rating_$other", 0] to (order.coerceIn(-1, 1) + 1) / 2.0
        }
    }

    /**
     * [rating] after [games] battles and another that ended in [results], where [scale] points more is ten wins to one.
     * The step is shared between the opponents, so a battle of four armies doesn't move it further than one of two.
     */
    fun next(rating: Int, games: Int, results: List<Pair<Int, Double>>, scale: Int): Int {
        val step = amount(if (games < amount("new_games")) "new_step" else "step")
        val change = results.sumOf { (opponent, score) -> score - 1 / (1 + 10.0.pow((opponent - rating) / scale.toDouble())) } * step / results.size
        return (rating + change.roundToInt()).coerceAtLeast(amount("floor"))
    }

    /**
     * What decides how high [colour]'s army finished, the most important first
     * TODO estimate: only the winner is known, the rest are put in order by when they were defeated, then how near they
     * came to the scenario's objective, then squads left. Armies level on all three drew.
     */
    private fun standing(game: NPC, colour: String): List<Int> {
        val squads = Squads.squads(game, colour).size
        return listOf(
            if (game["mobilising_armies_status_$colour", ""] == "won") 1 else 0,
            game["mobilising_armies_out_$colour"] ?: if (squads == 0) game["mobilising_armies_ticks", 0] else Int.MAX_VALUE,
            MobilisingArmiesGame.scenarios[game["mobilising_armies_scenario", ""]]?.progress(game, colour) ?: 0,
            squads,
        )
    }

    private fun rating(player: Player): Int {
        if (!player.isBot) {
            return player["mobilising_armies_rating", Tables.int("mobilising_armies_bot_ratings.easy.rating")]
        }
        val level: String = player["mobilising_armies_bot_difficulty", Settings["mobilisingArmies.botDifficulty", "normal"]]
        return (Rows.getOrNull("mobilising_armies_bot_ratings.$level") ?: Rows.get("mobilising_armies_bot_ratings.normal")).int("rating")
    }

    private fun amount(row: String) = Tables.int("mobilising_armies_rating.$row.amount")
}
