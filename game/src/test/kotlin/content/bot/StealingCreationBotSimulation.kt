package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.entity.combat.attackers
import content.minigame.stealing_creation.StealingCreation
import content.skill.prayer.praying
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom
import java.io.File
import kotlin.random.Random

/**
 * Plays whole Stealing Creation games between teams of bots and writes each bot's score and reward points to a file,
 * for tuning how the bots play. Only runs when asked for, e.g.
 * `SC_SIM="label=baseline;seed=1;size=16;games=hard:easy,easy:hard,hard:easy" ./gradlew :game:test --tests content.bot.StealingCreationBotSimulation`
 * Each game is `blue:red` difficulty, and they all run at the same time in their own arenas with their own bots.
 * `challenger=blue,red;challenger_killers=6` gives the named team of each game a different number of player-killers,
 * `profile=1` adds where each role spent its time and `stuck=1` lists bots left standing idle.
 */
@EnabledIfEnvironmentVariable(named = "SC_SIM", matches = ".+")
class StealingCreationBotSimulation : WorldTest() {

    private lateinit var manager: BotManager
    private lateinit var provisioner: BotProvisioner
    private var count = 0

    private class Game(val npc: NPC, val teams: Map<Player, String>, val challenger: String) {
        val last = mutableMapOf<Player, Map<String, Int>>()
        var ended = -1
    }

    @BeforeEach
    fun setup() {
        val maps = get<MapDefinitions>()
        for (x in 3112..3152 step 8) {
            for (y in 3608..3648 step 8) {
                val zone = Zone(x shr 3, y shr 3, 0)
                maps.loadZone(zone, zone, 0)
            }
        }
        createNPC("head_mystic", Tile(3134, 3633))
        // Bots ask the camp's mystic for a team
        createNPC("mystic", Tile(3126, 3635))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
        provisioner = BotProvisioner(manager::activity)
    }

    @Test
    fun simulate() {
        val args = System.getenv("SC_SIM").split(";").associate { it.substringBefore("=") to it.substringAfter("=") }
        val label = args["label"] ?: "run"
        val size = args["size"]?.toInt() ?: 16
        val matches = (args["games"] ?: "hard:hard").split(",")
        val challengers = (args["challenger"] ?: "").split(",")
        val killers = args["killers"]?.toInt() ?: (size * 14 / 16)
        val challengerKillers = args["challenger_killers"]?.toInt() ?: killers
        setRandom(Random(args["seed"]?.toLong() ?: 1L))
        Settings.load(mapOf("stealingCreation.botDifficulty" to "hard", "stealingCreation.gameMinutes" to (args["minutes"] ?: "20")))
        val games = matches.mapIndexed { index, match ->
            val challenger = challengers.getOrNull(index) ?: ""
            val blue = team(size, if (challenger == "blue") challengerKillers else killers, match.substringBefore(":") == "hard")
            val red = team(size, if (challenger == "red") challengerKillers else killers, match.substringAfter(":") == "hard")
            StealingCreation.start(blue, red)
            val npc = StealingCreation.controller(blue.first())!!
            npc["stealing_creation_bot_difficulty_blue"] = difficulties.indexOf(match.substringBefore(":"))
            npc["stealing_creation_bot_difficulty_red"] = difficulties.indexOf(match.substringAfter(":"))
            Game(npc, blue.associateWith { "blue" } + red.associateWith { "red" }, challenger)
        }
        val times = mutableListOf<Long>()
        val profile = mutableMapOf<String, Int>()
        val uses = mutableMapOf<String, MutableSet<Player>>()
        val stuck = mutableMapOf<Player, Pair<Tile, Int>>()
        var reported = 0
        val out = StringBuilder()
        var ticks = 0
        while (games.any { it.ended == -1 } && ticks < 3000) {
            val start = System.nanoTime()
            tick()
            times.add((System.nanoTime() - start) / 1000)
            ticks++
            for (game in games) {
                if (game.ended != -1) {
                    continue
                }
                if (game.npc.index == -1) {
                    game.ended = ticks
                    continue
                }
                for (player in game.teams.keys) {
                    val plot = StealingCreation.plot(game.npc, player.tile)
                    val where = if (plot == -1) "outside" else StealingCreation.plotType(game.npc, plot).substringBeforeLast('_')
                    val idle = if (player.mode !is EmptyMode) {
                        ""
                    } else {
                        val enemy = if (game.teams[player] == "blue") "red" else "blue"
                        val hp = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution)
                        val clay = (1..5).sumOf { player.inventory.count("sacred_clay_class_$it") }
                        val near = game.teams.filterValues { it == enemy }.keys.any { it.tile.within(player.tile, 10) && it.equipped(EquipSlot.Weapon).id.contains("_class_") }
                        " [hp${hp / 34} clay${if (clay == 0) {
                            0
                        } else if (clay < 20) {
                            1
                        } else {
                            2
                        }} items${player.inventory.items.count { it.isNotEmpty() } / 10} ${if (near) "threat" else ""} ${if (player.equipped(EquipSlot.Weapon).isEmpty()) "unarmed" else player.equipped(EquipSlot.Weapon).id.substringBefore("_class")} ${if (player.delayed) "delayed" else ""} safe=${StealingCreation.safe(player)}]"
                    }
                    val key = "${player.bot.role?.removePrefix("stealing_creation_")?.removeSuffix("_hard")} ${player.mode::class.simpleName} $where$idle"
                    if (args["stuck"] != null) {
                        val since = stuck[player]
                        if (since == null || since.first != player.tile || player.mode !is EmptyMode) {
                            stuck[player] = player.tile to ticks
                        } else if (ticks - since.second == 150 && reported++ < 8) {
                            val origin = StealingCreation.origin(game.npc)
                            out.appendLine("STUCK t=$ticks ${player.bot.role} ${game.teams[player]} local=${player.tile.x - origin.x},${player.tile.y - origin.y} plot=$where owner=${if (plot == -1) "" else StealingCreation.plotOwner(game.npc, plot)} inv=${player.inventory.items.filter { it.isNotEmpty() }.groupBy { it.id }.mapValues { e -> e.value.sumOf { it.amount } }} eq=${player.equipped(EquipSlot.Weapon).id} frames=${player.bot.frames.map { it.state }} delayed=${player.delayed} queued=${!player.queue.isEmpty()} ticks=${game.npc["stealing_creation_ticks", 0]} healing=${player["stealing_creation_bot_healing", false]} heal_tries=${player["stealing_creation_bot_heal_tries", 0]} wrath=${player["stealing_creation_bot_wrath", 0]} target=${player["target", "none"]} attackers=${player.attackers.size} dialogue=${player.dialogue} deposit_clay=${player["stealing_creation_bot_deposit_clay", false]} claim=${player["stealing_creation_bot_claim", -1]} wander=${player["stealing_creation_bot_wander", -1]} send_failed=${player.hasClock("stealing_creation_bot_send_failed")} hp=${player.levels.get(Skill.Constitution)}/${player.levels.getMax(Skill.Constitution)} lv=${listOf(Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Hunter).map { player.levels.get(it) }}$idle gates=${if (plot == -1) "" else (0..63).flatMap { i -> GameObjects.at(StealingCreation.plotTile(game.npc, plot).add(i % 8, i / 8)).filter { it.id.contains("gate") || it.id.contains("door") }.map { "(${i % 8},${i / 8})${it.def(player).stringId.takeLast(22)}:${it.def(player).options?.filterNotNull()}" } }}")
                        }
                    }
                    profile[key] = (profile[key] ?: 0) + 1
                    // How many bots ever used each of the things only some builds and difficulties can
                    for ((name, used) in listOf("deflect" to deflects.any { player.praying(it) }, "wrath" to player.praying("wrath"), "retribution" to player.praying("retribution"), "second_weapon" to player["stealing_creation_bot_switched", false])) {
                        if (used) {
                            uses.getOrPut(name) { mutableSetOf() }.add(player)
                        }
                    }
                    game.last[player] = parts.associateWith { player["stealing_creation_$it", 0] } + ("score" to StealingCreation.score(player))
                }
            }
        }
        out.appendLine("SIM $label size=$size ticks=$ticks tick_ms_mean=${"%.2f".format(times.average() / 1000)} tick_ms_max=${times.max() / 1000} wall_s=${"%.1f".format(times.sum() / 1_000_000.0)}")
        for ((index, game) in games.withIndex()) {
            val totals = listOf("blue", "red").associateWith { team -> game.teams.filterValues { it == team }.keys.sumOf { game.last[it]?.get("score") ?: 0 } }
            val winner = totals.maxBy { it.value }.key
            out.appendLine("GAME $index match=${matches[index]} challenger=${game.challenger.ifEmpty { "none" }} ended=${game.ended} blue=${totals["blue"]} red=${totals["red"]} winner=$winner")
            for (team in listOf("blue", "red")) {
                val players = game.teams.filterValues { it == team }.keys
                val points = players.map { it["stealing_creation_reward_points", 0] }
                out.appendLine("TEAM $index $team points_mean=${"%.2f".format(points.average())} points_min=${points.min()} kills=${players.sumOf { game.last[it]?.get("kills") ?: 0 }} deaths=${players.sumOf { game.last[it]?.get("deaths") ?: 0 }}")
                for ((role, members) in players.groupBy { it.bot.role?.removeSuffix("_hard") }) {
                    val mean = { key: String -> members.map { game.last[it]?.get(key) ?: 0 }.average().toInt() }
                    out.appendLine("ROLE $index $team $role n=${members.size} points=${"%.2f".format(members.map { it["stealing_creation_reward_points", 0] }.average())} score=${mean("score")} gathered=${mean("gathered")} processed=${mean("processed")} deposited=${mean("deposited") * 2} damage=${mean("damage")}")
                }
            }
        }
        out.appendLine("USED " + listOf("deflect", "wrath", "retribution", "second_weapon").joinToString(" ") { "$it=${uses[it]?.size ?: 0}" } + " of ${games.sumOf { it.teams.size }} bots")
        if (args["profile"] != null) {
            for ((role, entries) in profile.entries.groupBy { it.key.substringBefore(" ") }) {
                val total = entries.sumOf { it.value }
                out.appendLine("PROFILE $role " + entries.sortedByDescending { it.value }.take(9).joinToString(", ") { "${it.key.substringAfter(" ")} ${it.value * 100 / total}%" })
            }
        }
        File("build/sc-sim").mkdirs()
        File("build/sc-sim/$label.txt").writeText(out.toString())
        println(out)
    }

    /**
     * Skillers with [killers] player-killers split between the three styles, by default the fourteen in sixteen the role weights give
     */
    private fun team(size: Int, killers: Int, hard: Boolean): List<Player> = List(size) { index ->
        spawn((if (index >= killers) "stealing_creation_skiller" else listOf("stealing_creation_pk", "stealing_creation_pk_ranged", "stealing_creation_pk_magic")[index % 3]) + if (hard) "_hard" else "")
    }

    private fun spawn(roleId: String): Player {
        val allocation = BotSpawns.get(if (roleId.endsWith("_hard")) "stealing_creation_hard" else "stealing_creation")
        val role = allocation.role(roleId)!!
        val player = createPlayer(Areas["stealing_creation_exit"].random(), name = "sc_sim_${count++}")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        bot.role = role.id
        provisioner.provision(bot, role, allocation.config.starterItems)
        manager.add(bot)
        bot.pinned = role.activity
        bot.available.clear()
        bot.available.add(role.activity)
        manager.assign(bot, role.activity)
        return player
    }

    private companion object {
        private val difficulties = listOf("easy", "normal", "hard")
        private val deflects = listOf("deflect_melee", "deflect_missiles", "deflect_magic")
        private val parts = listOf("gathered", "processed", "deposited", "damage", "kills", "deaths")
    }
}
