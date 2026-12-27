package content.minigame.mobilising_armies

import WorldTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.type.setRandom
import java.io.File
import kotlin.random.Random

/**
 * Plays whole battles between commander bots and writes how they went to game/build/ma-sim/<label>.txt, for tuning the
 * mobilising_armies_bots table and the scenarios' numbers. Only runs when asked for:
 *
 * `MA_SIM=<label> ./gradlew :game:test --tests '*MobilisingArmiesBotSimulation' --rerun`
 *
 * with optionally `MA_SIM_GAMES` (battles per scenario, 20), `MA_SIM_SCENARIOS` (comma separated, all four),
 * `MA_SIM_LEVELS` (difficulties handed to the bots in turn, e.g. "hard,easy"; the setting's when not given) and
 * `MA_SIM_SEED` (1).
 */
@EnabledIfEnvironmentVariable(named = "MA_SIM", matches = ".+")
class MobilisingArmiesBotSimulation : WorldTest() {

    @Test
    fun `Bots play whole battles against each other`() {
        val label = System.getenv("MA_SIM")
        val games = System.getenv("MA_SIM_GAMES")?.toInt() ?: 20
        val scenarios = System.getenv("MA_SIM_SCENARIOS")?.split(",") ?: listOf("conflict", "siege", "hoard", "rescue")
        val levels = System.getenv("MA_SIM_LEVELS")?.split(",") ?: emptyList()
        val seed = System.getenv("MA_SIM_SEED")?.toInt() ?: 1
        val lines = mutableListOf<String>()
        for (scenario in scenarios) {
            val minutes = mutableListOf<Double>()
            val wins = mutableMapOf<String, Int>()
            val ends = mutableMapOf<String, Int>()
            for (number in 0 until games) {
                setRandom(Random(seed * 1000 + number))
                val bots = MobilisingArmiesBot.fill(scenario, emptyList())
                for ((index, bot) in bots.withIndex()) {
                    if (levels.isNotEmpty()) {
                        bot["mobilising_armies_bot_difficulty"] = levels[index % levels.size]
                    }
                }
                val game = MobilisingArmiesGame.start(scenario, bots)
                val teams: List<String> = game["mobilising_armies_teams", emptyList()]
                val level = bots.associate { it["mobilising_armies_team", "none"] to it["mobilising_armies_bot_difficulty", "setting"] }
                val orders = bots.associateBy { it["mobilising_armies_team", "none"] }
                var given = emptyMap<String, Int>()
                while (!game["mobilising_armies_over", false]) {
                    given = orders.mapValues { (colour, bot) -> maxOf(given[colour] ?: 0, bot["mobilising_armies_orders", 0]) }
                    tick()
                }
                val ticks = game["mobilising_armies_ticks", 0]
                val winner = teams.firstOrNull { game["mobilising_armies_status_$it", ""] == "won" }
                val standing = teams.count { Squads.squads(game, it).isNotEmpty() }
                val end = when {
                    winner == null -> "timeout"
                    standing > 1 -> "objective"
                    else -> "wipe-out"
                }
                minutes.add(ticks / 100.0)
                ends[end] = (ends[end] ?: 0) + 1
                val key = if (levels.isEmpty()) winner ?: "nobody" else "${level[winner] ?: "nobody"}"
                wins[key] = (wins[key] ?: 0) + 1
                val detail = teams.joinToString(" ") { colour ->
                    val score = game["mobilising_armies_gold_$colour", 0] + game["mobilising_armies_tzhaar_$colour", 0]
                    "$colour(${level[colour]}):${Squads.squads(game, colour).size}left/${game["mobilising_armies_kills_$colour", 0]}kills/${given[colour]}orders/$score"
                }
                val walls = if (scenario == "siege") " | walls " + listOf("north", "east", "south", "west").joinToString(" ") { "$it:${game["mobilising_armies_wall_$it", 0] / 1000}k" } else ""
                lines.add("$scenario #$number: ${"%.1f".format(ticks / 100.0)} min, $end, winner ${winner ?: "nobody"} | $detail$walls")
                tick(12)
                assertTrue(Players.size == 0, "bots left after the battle: ${Players.map { it.accountName }}")
                assertTrue(!NPCs.contains(game))
            }
            minutes.sort()
            lines.add("== $scenario: median ${minutes[minutes.size / 2]} min (min ${minutes.first()}, max ${minutes.last()}), ends $ends, wins $wins")
            lines.add("")
        }
        val file = File("build/ma-sim/$label.txt")
        file.parentFile.mkdirs()
        file.writeText(lines.joinToString("\n"))
        println(lines.filter { it.startsWith("==") }.joinToString("\n"))
    }
}
