package content.minigame.mobilising_armies

import WorldTest
import interfaceOption
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class MobilisingArmiesRatingTest : WorldTest() {

    @Test
    fun `A rating moves by how unexpected the result was`() {
        val step = amount("step")

        assertEquals(1200 + step / 2, MobilisingArmiesRating.next(1200, 50, listOf(1200 to 1.0)))
        assertEquals(1200 - step / 2, MobilisingArmiesRating.next(1200, 50, listOf(1200 to 0.0)))
        assertEquals(1200, MobilisingArmiesRating.next(1200, 50, listOf(1200 to 0.5)))
        // Ten wins to one are expected of 400 points more
        assertEquals(1600 + Math.round(step / 11.0).toInt(), MobilisingArmiesRating.next(1600, 50, listOf(1200 to 1.0)))
        assertEquals(1600 - Math.round(step * 10 / 11.0).toInt(), MobilisingArmiesRating.next(1600, 50, listOf(1200 to 0.0)))
    }

    @Test
    fun `Three opponents move a rating no further than one`() {
        val one = MobilisingArmiesRating.next(1200, 50, listOf(1200 to 1.0))

        assertEquals(one, MobilisingArmiesRating.next(1200, 50, List(3) { 1200 to 1.0 }))
        assertEquals(1200, MobilisingArmiesRating.next(1200, 50, listOf(1200 to 1.0, 1200 to 0.5, 1200 to 0.0)))
    }

    @Test
    fun `The first battles move a rating further`() {
        val first = amount("new_games")

        assertEquals(1200 + amount("new_step") / 2, MobilisingArmiesRating.next(1200, first - 1, listOf(1200 to 1.0)))
        assertEquals(1200 + amount("step") / 2, MobilisingArmiesRating.next(1200, first, listOf(1200 to 1.0)))
        assertTrue(amount("new_step") > amount("step"))
    }

    @Test
    fun `A rating never sinks below the floor`() {
        assertEquals(amount("floor"), MobilisingArmiesRating.next(amount("floor") + 1, 0, listOf(1000 to 0.0)))
        assertTrue(amount("floor") <= rating("easy"))
    }

    @Test
    fun `The bots' average is the players' rating less the offset`() {
        setRandom(Random(5))
        for ((scenario, seats) in listOf("conflict" to 1, "hoard" to 3, "siege" to 2)) {
            val player = commander("$scenario$seats")
            for (target in listOf(rating("easy") + 40, rating("normal"), rating("normal") + 100, rating("hard") - 30)) {
                player["mobilising_armies_rating"] = target + offset(scenario)
                val draws = List(4000) { MobilisingArmiesRating.levels(scenario, listOf(player), seats) }

                assertEquals(target.toDouble(), draws.flatten().map { rating(it) }.average(), 8.0, "$scenario $target")
                // The chance is only in the last seat
                assertTrue(draws.map { draw -> draw.count { it == draw.first() } to draw.first() }.distinct().size <= 3)
                assertTrue(draws.all { it.size == seats && it.distinct().size <= 2 })
            }
        }
    }

    @Test
    fun `Beyond the best and worst difficulty every bot plays at it`() {
        val player = commander("player")
        // A new player's rating is easy's
        player.clear("mobilising_armies_rating")
        assertEquals(List(3) { "easy" }, MobilisingArmiesRating.levels("hoard", listOf(player), 3))
        player["mobilising_armies_rating"] = 3000
        assertEquals(List(3) { "hard" }, MobilisingArmiesRating.levels("hoard", listOf(player), 3))
    }

    @Test
    fun `Bots suit the average of several players`() {
        val first = commander("first")
        val second = commander("second")
        // Halfway between is normal
        first["mobilising_armies_rating"] = rating("normal") + offset("hoard") - 200
        second["mobilising_armies_rating"] = rating("normal") + offset("hoard") + 200

        val bots = MobilisingArmiesBot.fill("hoard", listOf(first, second))

        assertEquals(listOf("normal", "normal"), bots.map { it["mobilising_armies_bot_difficulty", "none"] })
    }

    @Test
    fun `A forced difficulty is every bot's but results still count`() {
        val player = commander("player")
        player["mobilising_armies_rating"] = 3000
        for (level in listOf("easy", "normal", "hard")) {
            Settings.load(mapOf("mobilisingArmies.botDifficulty" to level))
            try {
                assertTrue(MobilisingArmiesRating.levels("hoard", listOf(player), 3).isEmpty())
                val bots = MobilisingArmiesBot.fill("conflict", listOf(player))
                assertFalse(bots.single().contains("mobilising_armies_bot_difficulty"))
                player["mobilising_armies_rating"] = 1200
                val game = MobilisingArmiesGame.start("conflict", listOf(player) + bots)
                assertEquals(rating(level), game["mobilising_armies_rating_${bots.single()["mobilising_armies_team", ""]}", 0])
                wipe(game, bots.single())
                tick(6)
                assertEquals(MobilisingArmiesRating.next(1200, 0, listOf(rating(level) to 1.0)), player["mobilising_armies_rating", 0])
                player.clear("mobilising_armies_rated_games")
                tick(12)
                refill(player)
            } finally {
                Settings.load(mapOf("mobilisingArmies.botDifficulty" to "adaptive"))
            }
        }
    }

    @Test
    fun `Results between players count for both`() {
        val (first, second) = listOf(commander("first"), commander("second"))
        first["mobilising_armies_rating"] = 1300
        second["mobilising_armies_rating"] = 1200
        val game = MobilisingArmiesGame.start("conflict", listOf(first, second))

        wipe(game, first)
        tick(6)

        assertEquals(MobilisingArmiesRating.next(1300, 0, listOf(1200 to 0.0)), first["mobilising_armies_rating", 0])
        assertEquals(MobilisingArmiesRating.next(1200, 0, listOf(1300 to 1.0)), second["mobilising_armies_rating", 0])
        assertEquals(1, first["mobilising_armies_rated_games", 0])
        assertEquals(1, second["mobilising_armies_rated_games", 0])
    }

    @Test
    fun `A forfeit loses to every army still in the battle`() {
        val players = listOf("first", "second", "third", "fourth").map { commander(it) }
        val game = MobilisingArmiesGame.start("hoard", players)
        tick(8)
        wipe(game, players[0])
        tick(6)

        players[1].interfaceOption("mobilising_armies_side_forfeit", "confirm", "Confirm forfeit")
        assertEquals(MobilisingArmiesRating.next(1200, 0, listOf(1200 to 1.0, 1200 to 0.0, 1200 to 0.0)), players[1]["mobilising_armies_rating", 0])
        tick(3)
        runBlocking { get<AccountManager>().logout(players[2], false) }
        tick(2)
        assertEquals(MobilisingArmiesRating.next(1200, 0, listOf(1200 to 1.0, 1200 to 1.0, 1200 to 0.0)), players[2]["mobilising_armies_rating", 0])
        tick(6)
        assertEquals(MobilisingArmiesRating.next(1200, 0, List(3) { 1200 to 1.0 }), players[3]["mobilising_armies_rating", 0])
        assertTrue(players.all { it["mobilising_armies_rated_games", 0] == 1 })
    }

    @Test
    fun `Four armies finish in order of defeat, objective and squads left`() {
        val players = listOf("first", "second", "third", "fourth").map { commander(it) }
        val game = MobilisingArmiesGame.start("rescue", players)
        val colours = players.map { it["mobilising_armies_team", "none"] }
        fun scores(index: Int): List<Double> {
            val teams = game["mobilising_armies_teams", emptyList<String>()] - colours[index]
            return colours.filter { it != colours[index] }.map { MobilisingArmiesRating.results(game, colours[index])[teams.indexOf(it)].second }
        }
        tick(8)
        assertEquals(listOf(0.5, 0.5, 0.5), scores(0))

        // More squads left, then more rescued, which counts for more
        NPCs.remove(Squads.squads(game, colours[1]).first())
        assertEquals(listOf(1.0, 0.5, 0.5), scores(0))
        game["mobilising_armies_tzhaar_${colours[1]}"] = 5
        assertEquals(listOf(0.0, 0.5, 0.5), scores(0))
        assertEquals(listOf(1.0, 1.0, 1.0), scores(1))

        // Out of the battle is behind anyone still in it. Two out at once with as little rescued drew
        game["mobilising_armies_tzhaar_${colours[1]}"] = 0
        wipe(game, players[1])
        wipe(game, players[2])
        tick(6)
        assertEquals(listOf(0.0, 0.5, 0.0), scores(1))
        assertEquals(listOf(0.0, 0.5, 0.0), scores(2))
        assertEquals(MobilisingArmiesRating.next(1200, 0, listOf(1200 to 0.5, 1200 to 0.0, 1200 to 0.0)), players[1]["mobilising_armies_rating", 0])
        assertEquals(players[1]["mobilising_armies_rating", 0], players[2]["mobilising_armies_rating", 0])

        // The later of two defeats is the better
        wipe(game, players[0])
        tick(6)
        assertEquals(listOf(1.0, 1.0, 0.0), scores(0))
        assertEquals(listOf(1.0, 1.0, 1.0), scores(3))
        assertEquals("won", game["mobilising_armies_status_${colours[3]}", ""])
    }

    @Test
    fun `Bots are never rated`() {
        val player = commander("player")
        val bot = MobilisingArmiesBot.fill("conflict", listOf(player)).single()
        val game = MobilisingArmiesGame.start("conflict", listOf(player, bot))
        wipe(game, player)
        tick(6)

        assertTrue(bot["mobilising_armies_settled", false])
        // What is saved with each of them
        val variables = listOf("mobilising_armies_rating", "mobilising_armies_rated_games", "mobilising_armies_bot_difficulty")
        assertEquals(variables.take(2), variables.filter { it in player.variables.data })
        assertTrue(variables.none { it in bot.variables.data })
    }

    @Test
    fun `A battle without an opponent doesn't count`() {
        val player = commander("player")
        MobilisingArmiesGame.start("conflict", listOf(player))
        tick(6)

        assertTrue(player["mobilising_armies_settled", false])
        assertFalse(player.contains("mobilising_armies_rated_games"))
    }

    private fun wipe(game: NPC, player: Player) {
        for (squad in Squads.squads(game, player["mobilising_armies_team", "none"])) {
            squad["mobilising_armies_life_points"] = 0
        }
    }

    private fun rating(level: String) = Tables.int("mobilising_armies_bot_ratings.$level.rating")

    private fun offset(scenario: String) = Tables.int("mobilising_armies_rating_offsets.$scenario.offset")

    private fun amount(row: String) = Tables.int("mobilising_armies_rating.$row.amount")

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(4000, 5921), name)
        refill(player)
        player["mobilising_armies_rating"] = 1200
        return player
    }

    private fun refill(player: Player) {
        repeat(5) {
            player.inventory.add("dwarf_squad_heavy")
            player.inventory.add("goblin_squad_light")
        }
    }
}
