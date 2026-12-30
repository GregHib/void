package content.minigame.mobilising_armies

import WorldTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.rsmod.game.pathfinder.PathFinder
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import world.gregs.voidps.type.setRandom
import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Plays whole battles between commander bots and writes how they went to game/build/ma-sim/<label>.txt, for tuning the
 * mobilising_armies_bots table and the scenarios' numbers. Only runs when asked for:
 *
 * `MA_SIM=<label> ./gradlew :game:test --tests '*MobilisingArmiesBotSimulation' --rerun`
 *
 * with optionally `MA_SIM_GAMES` (battles per scenario, 20), `MA_SIM_SCENARIOS` (comma separated, all four),
 * `MA_SIM_LEVELS` (difficulties handed to the bots in turn, e.g. "hard,easy"; the setting's when not given),
 * `MA_SIM_SEED` (1) and `MA_SIM_DIAG` (any value: a line per army per battle and totals by team colour of where each
 * army's time and squads went, for telling whether a seat is favoured and why).
 *
 * `MA_SIM_PAIRS` (any value) adds how often each difficulty finished ahead of each other one, for the ratings in
 * mobilising_armies_bot_ratings.
 *
 * `MA_SIM_PLAYERS` plays stand-ins for players against adaptive bots instead, one after another for `MA_SIM_GAMES`
 * battles each, and writes how often each won over the last half of them and where its rating settled. A stand-in plays at
 * a difficulty, "idle" (gives no orders) or "hard*150" (its squads have 150% life points, a player better than any bot);
 * "easy+normal" plays each battle at one of them by chance. "conflict+siege" in `MA_SIM_SCENARIOS` plays them in turn.
 *
 * A seed plays out the same way every time.
 */
@EnabledIfEnvironmentVariable(named = "MA_SIM", matches = ".+")
class MobilisingArmiesBotSimulation : WorldTest() {

    /**
     * What a squad was doing at the end of the last tick
     */
    private class Seen(val team: String, val slot: Int, var order: String = "idle", var tile: Tile = Tile.EMPTY, var still: Int = 0, var carrying: Boolean = false, var since: Int = 0)

    /**
     * Where one army's battle went, or every battle of a colour added together
     */
    private class Diary {
        var games = 0
        var wins = 0
        var firstGold = 0
        var gold = IntArray(3)
        var idle = 0
        var commute = 0
        var working = 0
        var stuck = 0
        var collectorsLost = 0
        var route = 0
        val worked = StringBuilder()

        // Tallies by name: seat, first cave, squad ticks collecting by cave, squads lost by army, squad ticks striking by army
        val seats = sortedMapOf<String, Int>()
        val firstCave = sortedMapOf<String, Int>()
        val caves = sortedMapOf<String, Int>()
        val lostTo = sortedMapOf<String, Int>()
        val struck = sortedMapOf<String, Int>()

        // Tiles its ten squads start from each cave, added together
        val start = sortedMapOf<String, Int>()

        // Rescue: TzHaar picked up by fissure and stolen by army, TzHaar handed over and the ticks each took, squad
        // ticks rescuing or stealing, squad ticks stuck by tile
        val fissures = sortedMapOf<String, Int>()
        val stolen = sortedMapOf<String, Int>()
        val stuckAt = sortedMapOf<String, Int>()

        // Squads lost by what they were doing, whose tent was nearest and who to
        val lostAs = sortedMapOf<String, Int>()

        // Squad ticks striking by what swayed the damage, and the damage percentages added together under "modifier"
        val strikes = sortedMapOf<String, Int>()
        var trips = 0
        var tripTicks = 0
        var carrying = 0

        // Games and wins by formation and by army
        val formations = sortedMapOf<String, IntArray>()
        val armies = sortedMapOf<String, IntArray>()

        fun add(other: Diary) {
            games++
            wins += other.wins
            firstGold += other.firstGold
            for (index in gold.indices) {
                gold[index] += other.gold[index]
            }
            idle += other.idle
            commute += other.commute
            working += other.working
            stuck += other.stuck
            collectorsLost += other.collectorsLost
            route += other.route
            trips += other.trips
            tripTicks += other.tripTicks
            carrying += other.carrying
            for ((from, to) in listOf(other.seats to seats, other.firstCave to firstCave, other.caves to caves, other.lostTo to lostTo, other.struck to struck, other.start to start, other.fissures to fissures, other.stolen to stolen, other.stuckAt to stuckAt, other.lostAs to lostAs, other.strikes to strikes)) {
                for ((key, value) in from) {
                    to[key] = (to[key] ?: 0) + value
                }
            }
            for ((from, to) in listOf(other.formations to formations, other.armies to armies)) {
                for ((key, value) in from) {
                    val total = to.getOrPut(key) { IntArray(2) }
                    total[0] += value[0]
                    total[1] += value[1]
                }
            }
        }
    }

    private val finder by lazy { PathFinder(flags = Collisions.map, useRouteBlockerFlags = false) }

    @Test
    @DisabledIfEnvironmentVariable(named = "MA_SIM_PLAYERS", matches = ".+")
    fun `Bots play whole battles against each other`() {
        val label = System.getenv("MA_SIM")
        val games = System.getenv("MA_SIM_GAMES")?.toInt() ?: 20
        val scenarios = System.getenv("MA_SIM_SCENARIOS")?.split(",") ?: listOf("conflict", "siege", "hoard", "rescue")
        val levels = System.getenv("MA_SIM_LEVELS")?.split(",") ?: emptyList()
        val seed = System.getenv("MA_SIM_SEED")?.toInt() ?: 1
        val diagnose = System.getenv("MA_SIM_DIAG") != null
        val pairs = sortedMapOf<String, MutableList<Double>>()
        // World events draw from the same random numbers at moments of their own
        World.timers.clear("evil_tree_spawn")
        val lines = mutableListOf<String>()
        for (scenario in scenarios) {
            val minutes = mutableListOf<Double>()
            val wins = sortedMapOf<String, Int>()
            val ends = sortedMapOf<String, Int>()
            val totals = sortedMapOf<String, Diary>()
            for (number in 0 until games) {
                // Seeds next to each other start generators off alike, so they are spread out first
                setRandom(Random((seed * 1000L + number) * SPREAD))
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
                val diaries = teams.associateWith { Diary() }
                val seen = mutableMapOf<Int, Seen>()
                if (diagnose) {
                    begin(game, bots, diaries)
                    if (scenario == "rescue") {
                        lines.addAll(rescueStart(game, number == 0))
                    } else {
                        for (colour in teams) {
                            lines.add("    $colour deployed ${Squads.squads(game, colour).sortedBy { it["mobilising_armies_slot", 0] }.joinToString(" ") { place(game, it.tile) }}")
                        }
                    }
                }
                var given = emptyMap<String, Int>()
                while (!game["mobilising_armies_over", false]) {
                    given = orders.mapValues { (colour, bot) -> maxOf(given[colour] ?: 0, bot["mobilising_armies_orders", 0]) }
                    tick()
                    if (diagnose) {
                        watch(game, orders, diaries, seen)
                    }
                }
                val ticks = game["mobilising_armies_ticks", 0]
                val winner = teams.firstOrNull { game["mobilising_armies_status_$it", ""] == "won" }
                val standing = teams.count { Squads.squads(game, it).isNotEmpty() }
                val end = when {
                    winner == null -> "timeout"
                    standing > 1 -> "objective"
                    else -> "wipe-out"
                }
                if (System.getenv("MA_SIM_PAIRS") != null) {
                    for (colour in teams) {
                        for ((other, result) in (teams - colour).zip(MobilisingArmiesRating.results(game, colour))) {
                            if (level[colour] != level[other]) {
                                pairs.getOrPut("$scenario ${level[colour]} over ${level[other]}") { mutableListOf() }.add(result.second)
                            }
                        }
                    }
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
                lines.add("$scenario #$number: ${"%.1f".format(ticks / 100.0)} min, $end, winner ${winner ?: "nobody"} | $detail$walls${if (diagnose) " | island ${game.tile.x},${game.tile.y} caves ${game["mobilising_armies_caves", emptyList<GameObject>()].size}" else ""}")
                for ((colour, diary) in diaries) {
                    if (!diagnose) {
                        break
                    }
                    val won = if (colour == winner) 1 else 0
                    diary.wins = won
                    for (tally in diary.formations.values + diary.armies.values) {
                        tally[1] = won
                    }
                    lines.add("    $colour seat ${diary.seats.keys.first()} ${diary.formations.keys.first()} ${diary.armies.keys.first()}: first cave ${diary.firstCave.keys.firstOrNull()} route ${diary.route / SQUADS}, first gold tick ${diary.firstGold}, gold at 3/6/9 min ${diary.gold.joinToString("/")}, caves by minute ${diary.worked}, collectors lost ${diary.collectorsLost}, squads lost to ${diary.lostTo}, squad ticks striking ${diary.struck}, squad ticks idle ${diary.idle} walking to a cave ${diary.commute} collecting ${diary.working} stuck ${diary.stuck}")
                    if (scenario == "rescue") {
                        lines.add("    $colour rescue: fissures ${diary.fissures}, stolen from ${diary.stolen}, trips ${diary.trips}, stuck at ${diary.stuckAt.filterValues { it >= 50 }}")
                    }
                    totals.getOrPut(colour) { Diary() }.add(diary)
                }
                tick(12)
                assertTrue(Players.size == 0, "bots left after the battle: ${Players.map { it.accountName }}")
                assertTrue(!NPCs.contains(game))
            }
            minutes.sort()
            lines.add("== $scenario: median ${minutes[minutes.size / 2]} min (min ${minutes.first()}, max ${minutes.last()}), ends $ends, wins $wins")
            for ((colour, total) in totals) {
                val each = total.games.toDouble()
                lines.add("== $scenario $colour: ${total.wins} wins of ${total.games}, seats ${total.seats}, squads start from caves ${total.start.mapValues { "%.1f".format(it.value / each / SQUADS) }} tiles, first cave ${total.firstCave} route ${"%.1f".format(total.route / each / SQUADS)}, first gold tick ${"%.0f".format(total.firstGold / each)}, gold at 3/6/9 min ${total.gold.joinToString("/") { "%.0f".format(it / each) }}, squad ticks collecting at ${total.caves}, collectors lost ${"%.2f".format(total.collectorsLost / each)}, squads lost to ${total.lostTo}, squad ticks striking ${total.struck}, squad ticks idle ${"%.0f".format(total.idle / each)} walking to a cave ${"%.0f".format(total.commute / each)} collecting ${"%.0f".format(total.working / each)} stuck ${"%.0f".format(total.stuck / each)}")
                if (scenario == "rescue") {
                    lines.add("== rescue $colour: TzHaar by fissure ${total.fissures.mapValues { "%.1f".format(it.value / each) }}, stolen from ${total.stolen.mapValues { "%.1f".format(it.value / each) }}, handed over ${"%.1f".format(total.trips / each)} a game in ${"%.0f".format(total.tripTicks.toDouble() / maxOf(1, total.trips))} ticks each, squad ticks rescuing or stealing ${"%.0f".format(total.carrying / each)}, stuck most at ${total.stuckAt.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key}:${"%.0f".format(it.value / each)}" }}, squads lost ${total.lostAs.entries.sortedByDescending { it.value }.take(12).joinToString { "${it.key}:${"%.2f".format(it.value / each)}" }}")
                }
                lines.add("== $scenario $colour strikes a game: ${total.strikes.mapValues { "%.0f".format(it.value / each) }}")
                lines.add("== $scenario $colour wins/games: by formation ${total.formations.mapValues { "${it.value[1]}/${it.value[0]}" }}, by army ${total.armies.mapValues { "${it.value[1]}/${it.value[0]}" }}")
            }
            lines.add("")
        }
        for ((pair, results) in pairs) {
            lines.add("== $pair ${"%.1f".format(results.average() * 100)}% of ${results.size}")
        }
        write(label, lines)
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MA_SIM_PLAYERS", matches = ".+")
    fun `Bots adapt to stand-ins for players`() {
        val games = System.getenv("MA_SIM_GAMES")?.toInt() ?: 200
        val seed = System.getenv("MA_SIM_SEED")?.toInt() ?: 1
        World.timers.clear("evil_tree_spawn")
        val lines = mutableListOf<String>()
        for (scenarios in System.getenv("MA_SIM_SCENARIOS")?.split(",") ?: listOf("conflict", "siege", "hoard", "rescue")) {
            for (strength in System.getenv("MA_SIM_PLAYERS").split(",")) {
                val ratings = mutableListOf<Int>()
                val wins = sortedMapOf<String, MutableList<Int>>()
                val faced = sortedMapOf<String, Int>()
                for (number in 0 until games) {
                    setRandom(Random((seed * 1000L + number) * SPREAD))
                    val scenario = scenarios.split("+").let { it[number % it.size] }
                    val level = strength.split("+").random(random)
                    val player = MobilisingArmiesBot.fill(scenario, emptyList(), seats = 1).single()
                    player.clear("bot")
                    player["mobilising_armies_bot_difficulty"] = level.substringBefore("*")
                    if (number > 0) {
                        player["mobilising_armies_rating"] = ratings.last()
                        player["mobilising_armies_rated_games"] = number
                    }
                    val bots = MobilisingArmiesBot.fill(scenario, listOf(player))
                    val game = MobilisingArmiesGame.start(scenario, listOf(player) + bots)
                    val colour: String = player["mobilising_armies_team", "none"]
                    for (squad in Squads.squads(game, colour)) {
                        squad["mobilising_armies_life_points"] = squad["mobilising_armies_life_points", 0] * level.substringAfter("*", "100").toInt() / 100
                    }
                    if (level == "idle") {
                        player.softTimers.stop("mobilising_armies_bot")
                    }
                    val levels = bots.map { it["mobilising_armies_bot_difficulty", "none"] }
                    while (!game["mobilising_armies_over", false]) {
                        player.closeDialogue()
                        tick()
                    }
                    ratings.add(player["mobilising_armies_rating", 0])
                    if (number >= games / 2) {
                        wins.getOrPut(scenario) { mutableListOf() }.add(if (game["mobilising_armies_status_$colour", ""] == "won") 1 else 0)
                        for (faces in levels) {
                            faced.merge(faces, 1, Int::plus)
                        }
                    }
                    lines.add("$scenario $level #$number: ${game["mobilising_armies_status_$colour", ""]} against $levels, rating ${ratings.last()}")
                    if (level == "idle") {
                        player.softTimers.start("mobilising_armies_bot")
                    }
                    tick(12)
                    assertTrue(Players.size == 0, "players left after the battle: ${Players.map { it.accountName }}")
                }
                val settled = ratings.drop(games / 2)
                val spread = sqrt(settled.sumOf { (it - settled.average()).pow(2) } / settled.size)
                lines.add("== $scenarios $strength: won ${wins.mapValues { "%.1f%%".format(it.value.average() * 100) }}, rating ${"%.0f".format(settled.average())} +-${"%.0f".format(spread)} (${settled.min()} to ${settled.max()}), after 10 battles ${ratings[9]}, faced $faced")
            }
        }
        write(System.getenv("MA_SIM"), lines)
    }

    private fun write(label: String, lines: List<String>) {
        val file = File("build/ma-sim/$label.txt")
        file.parentFile.mkdirs()
        file.writeText(lines.joinToString("\n"))
        println(lines.filter { it.startsWith("==") }.joinToString("\n"))
    }

    /**
     * Notes how each army starts out: its seat, formation, squads and how far they stand from each cave by the way
     * squads walk
     */
    private fun begin(game: NPC, bots: List<Player>, diaries: Map<String, Diary>) {
        val caves: List<GameObject> = game["mobilising_armies_caves", emptyList()]
        for ((seat, bot) in bots.withIndex()) {
            val colour: String = bot["mobilising_armies_team", "none"]
            val diary = diaries[colour] ?: continue
            diary.seats["$seat"] = 1
            val formation = Tables.get("mobilising_armies_formations").rows().first { it.int("id") == bot["mobilising_armies_formation", 1] }.rowId
            diary.formations[formation] = intArrayOf(1, 0)
            val types: List<String> = bot["mobilising_armies_contract_types", emptyList()]
            val army = Tables.get("mobilising_armies_bot_armies").rows().firstOrNull { it.stringList("squads") == types }?.rowId ?: "other"
            diary.armies[army] = intArrayOf(1, 0)
            for (cave in caves) {
                diary.start[name(game, cave)] = Squads.squads(game, colour).sumOf { route(it.tile, cave) }
            }
        }
    }

    /**
     * Adds what every squad did this tick to its army's diary
     */
    private fun watch(game: NPC, bots: Map<String, Player>, diaries: Map<String, Diary>, seen: MutableMap<Int, Seen>) {
        val ticks = game["mobilising_armies_ticks", 0]
        val caves: List<GameObject> = game["mobilising_armies_caves", emptyList()]
        val fissures: List<GameObject> = game["mobilising_armies_fissures", emptyList()]
        val squads = Squads.squads(game)
        val reach = Tables.int("mobilising_armies_hoard.reach.amount")
        val alive = squads.map { it.index }.toSet()
        for ((index, last) in seen.filterKeys { it !in alive }) {
            seen.remove(index)
            val diary = diaries[last.team] ?: continue
            // My Squads crosses a squad out in the colour of the army that defeated it
            val by = teams.getOrNull(bots[last.team]?.get("mobilising_armies_unit_cross_${last.slot}", 0)?.minus(1) ?: -1) ?: "unknown"
            diary.lostTo[by] = (diary.lostTo[by] ?: 0) + 1
            val tents = Rows.get("mobilising_armies_scenarios.${game["mobilising_armies_scenario", "conflict"]}")
            val near = tents.stringList("teams").zip(tents.tileList("tents")).minByOrNull { (_, tent) -> game.tile.add(tent.delta(Region(tents.int("region")).tile)).distanceTo(last.tile) }?.first
            diary.lostAs.merge("${last.order} by $near's tent to $by", 1, Int::plus)
            if (last.order == "gold") {
                diary.collectorsLost++
            }
        }
        val collecting = mutableMapOf<String, MutableMap<String, Int>>()
        for (squad in squads) {
            val team: String = squad["mobilising_armies_team", ""]
            val diary = diaries[team] ?: continue
            val last = seen.getOrPut(squad.index) { Seen(team, squad["mobilising_armies_slot", 0], tile = squad.tile) }
            last.still = if (squad.tile == last.tile) last.still + 1 else 0
            last.tile = squad.tile
            last.order = squad["mobilising_armies_order", "idle"]
            if (squad.mode != EmptyMode && last.still >= STUCK_TICKS) {
                diary.stuck++
                diary.stuckAt.merge(place(game, squad.tile), 1, Int::plus)
            }
            if (last.order == "rescue" || last.order == "steal") {
                diary.carrying++
                val carrying = squad.contains("mobilising_armies_tzhaar")
                if (carrying && !last.carrying) {
                    if (last.order == "steal") {
                        diary.stolen.merge(squad["mobilising_armies_victim", ""], 1, Int::plus)
                    } else {
                        diary.fissures.merge(fissures.getOrNull(squad["mobilising_armies_fissure", -1])?.let { place(game, it.tile) } ?: "?", 1, Int::plus)
                    }
                } else if (!carrying && last.carrying) {
                    diary.trips++
                    diary.tripTicks += ticks - last.since
                    last.since = ticks
                }
                last.carrying = carrying
            } else {
                last.carrying = false
            }
            val cave = caves.getOrNull(squad["mobilising_armies_cave", -1])
            when (last.order) {
                "idle" -> diary.idle++
                "attack", "retaliate" -> {
                    val enemy = Squads.target(squad) ?: continue
                    val target = enemy["mobilising_armies_team", ""]
                    diary.struck[target] = (diary.struck[target] ?: 0) + 1
                    if (Squads.inReach(squad, enemy)) {
                        strike(diary, squad, enemy)
                    }
                }
                "gold" -> if (cave == null || Squads.gap(squad, cave) > reach) {
                    diary.commute++
                } else {
                    val name = name(game, cave)
                    diary.working++
                    diary.caves[name] = (diary.caves[name] ?: 0) + 1
                    collecting.getOrPut(team) { mutableMapOf() }.merge(name, 1, Int::plus)
                    if (diary.firstCave.isEmpty()) {
                        diary.firstCave[name] = 1
                        diary.route = diary.start[name] ?: 0
                    }
                }
            }
        }
        for ((colour, diary) in diaries) {
            val gold = game["mobilising_armies_gold_$colour", 0] + game["mobilising_armies_tzhaar_$colour", 0]
            if (gold > 0 && diary.firstGold == 0) {
                diary.firstGold = ticks
            }
            if (ticks % MINUTE == 0) {
                diary.worked.append(collecting[colour]?.maxByOrNull { it.value }?.key?.first()?.uppercase() ?: "-")
                if (ticks / MINUTE in listOf(3, 6, 9)) {
                    diary.gold[ticks / MINUTE / 3 - 1] = gold
                }
            }
        }
    }

    /**
     * Rescue: where each army's squads stand and, for the first battle, how far each has to carry a TzHaar by the way
     * squads walk: from where they start to every fissure and from every fissure to the army's stock
     */
    private fun rescueStart(game: NPC, routes: Boolean): List<String> {
        val lines = mutableListOf<String>()
        val fissures: List<GameObject> = game["mobilising_armies_fissures", emptyList()]
        val region = Region(Rows.get("mobilising_armies_scenarios.rescue").int("region")).tile
        for (colour in game["mobilising_armies_teams", emptyList<String>()]) {
            val squads = Squads.squads(game, colour)
            lines.add("    $colour deployed ${squads.sortedBy { it["mobilising_armies_slot", 0] }.joinToString(" ") { place(game, it.tile) }}")
            if (!routes) {
                continue
            }
            val stock = game.tile.add(Rows.get("mobilising_armies_rescue_stock.$colour").tileList("tiles").first().delta(region))
            val legs = fissures.map { fissure ->
                val out = squads.sumOf { route(it.tile, fissure) } / maxOf(1, squads.size)
                Triple(place(game, fissure.tile), out, route(stock, fissure))
            }.sortedBy { it.third }
            lines.add("== rescue $colour routes, stock ${place(game, stock)}: ${legs.joinToString(" ") { "${it.first} start ${it.second} home ${it.third}" }} | nearest five home ${legs.take(5).sumOf { it.third }}, all ${legs.sumOf { it.third }}")
        }
        return lines
    }

    /**
     * Notes what would sway the damage were [squad] to strike [enemy] now
     */
    private fun strike(diary: Diary, squad: NPC, enemy: NPC) {
        val facing = enemy.direction.delta
        val x = squad.tile.x - enemy.tile.x
        val y = squad.tile.y - enemy.tile.y
        val dot = facing.x * x + facing.y * y
        val cross = abs(facing.x * y - facing.y * x)
        val side = when {
            (x == 0 && y == 0) || dot > 0 && dot >= cross -> "front"
            dot < 0 && -dot >= cross -> "rear"
            else -> "flank"
        }
        val order = enemy["mobilising_armies_order", "idle"]
        val modifier = SquadCombat.modifier(squad, enemy)
        for (key in listOfNotNull("in reach", side, "target facing ${enemy.direction.name.lowercase()}", "first strike".takeIf { order != "attack" && order != "retaliate" }, "target on terrain".takeIf { SquadCombat.onTerrain(enemy) }, "on terrain".takeIf { SquadCombat.onTerrain(squad) })) {
            diary.strikes.merge(key, 1, Int::plus)
        }
        diary.strikes.merge("modifier", modifier, Int::plus)
    }

    private fun place(game: NPC, tile: Tile) = "${tile.x - game.tile.x},${tile.y - game.tile.y}"

    /**
     * The side of the volcano [cave] is on
     */
    private fun name(game: NPC, cave: GameObject): String {
        val x = cave.tile.x - game.tile.x - 32
        val y = cave.tile.y - game.tile.y - 32
        return if (abs(x) >= abs(y) + 4) {
            if (x > 0) "east" else "west"
        } else if (y > 0) {
            "north"
        } else {
            "south"
        }
    }

    /**
     * Tiles a squad at [from] walks to get to [cave]
     */
    private fun route(from: Tile, cave: GameObject): Int {
        val route = finder.findPath(level = from.level, srcX = from.x, srcZ = from.y, destX = cave.tile.x, destZ = cave.tile.y, srcSize = 2, destWidth = cave.width, destHeight = cave.height)
        var last = from
        var length = 0
        for (point in route.waypoints) {
            length += maxOf(abs(point.x - last.x), abs(point.z - last.y))
            last = Tile(point.x, point.z, from.level)
        }
        return length
    }

    companion object {
        private val teams = listOf("red", "green", "blue", "yellow")
        private const val SQUADS = 10
        private const val SPREAD = -7046029254386353131L
        private const val MINUTE = 100
        private const val STUCK_TICKS = 10
    }
}
