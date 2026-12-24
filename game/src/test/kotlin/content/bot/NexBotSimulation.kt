package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import java.io.File
import kotlin.random.Random

/**
 * A team of bots killing Nex over and over, writing how each fight went to a file for improving how they play.
 * Only runs when asked for, e.g.
 * `NEX_SIM="label=baseline;seed=1;fights=10;size=8" ./gradlew :game:test --rerun --tests content.bot.NexBotSimulation`
 * Several can run at once with a different `label` and `seed` each.
 */
@EnabledIfEnvironmentVariable(named = "NEX_SIM", matches = ".+")
class NexBotSimulation : WorldTest() {

    @Test
    fun simulate() {
        val args = System.getenv("NEX_SIM").split(";").associate { it.substringBefore("=") to it.substringAfter("=") }
        val fights = args["fights"]?.toInt() ?: 10
        val out = File("build/nex-sim/${args["label"] ?: "run"}.txt")
        out.parentFile.mkdirs()
        out.writeText("")
        setRandom(Random(args["seed"]?.toLong() ?: 1L))
        val team = List(args["size"]?.toInt() ?: 8) { bot(it) }
        var finished = 0
        var ticks = 0
        while (finished < fights && ticks++ < fights * 4000) {
            val before = AuditLog.logs.size
            tick()
            for (i in before.coerceAtMost(AuditLog.logs.size) until AuditLog.logs.size) {
                val line = AuditLog.logs[i]
                if (line.contains("NEX_BOT_")) {
                    out.appendText(line.substringAfter("\t") + "\n")
                    if (line.contains("NEX_BOT_FIGHT")) {
                        finished++
                    }
                }
            }
            if (ticks % 1000 == 0 && NPCs.findOrNull(Tile(2924, 5202).regionLevel, "nex") == null) {
                out.appendText("NO NEX t$ticks ${team.map { "${it.tile.x},${it.tile.y} ${it.mode::class.simpleName}" }}\n")
            }
        }
        out.appendText("END fights=$finished ticks=$ticks\n")
    }

    private fun bot(index: Int): Player {
        val manager = scripts.filterIsInstance<BotCommands>().single().manager
        val allocation = BotSpawns.get("nex")
        val role = allocation.allocate(manager.bots)!!
        val player = createPlayer(Tile(2903 + index % 4, 5202 + index / 4), "nex_bot_$index")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        bot.standIn = true
        BotProvisioner(manager::activity).provision(bot, role, allocation.config.starterItems)
        manager.add(bot)
        bot.pinned = role.activity
        bot.available.clear()
        bot.available.add(role.activity)
        manager.assign(bot, role.activity)
        player.running = true
        return player
    }
}
