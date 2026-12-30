package content.minigame.mobilising_armies

import com.github.michaelbull.logging.InlineLogger
import content.bot.isBot
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import world.gregs.config.Config
import world.gregs.config.writeKey
import world.gregs.config.writeValue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.timer.epochSeconds
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The Mobilising Armies Scoreboards in the command centre and the briefing rooms: "Rank scoreboard of top 10 players
 * who have played recently." Everyone who finished a battle lately is kept in a file beside the player saves so the
 * boards survive a restart.
 */
class MobilisingArmiesScoreboard : Script {

    init {
        worldSpawn {
            load()
        }

        worldDespawn {
            runBlocking {
                saving?.join()
            }
        }

        objectOperate("View", "mobilising_armies_scoreboard,mobilising_armies_briefing_room_scoreboard") {
            open("mobilising_armies_scoreboard")
        }

        // Rows nobody has taken keep the board's own "Nobody yet" and "--"
        interfaceOpened("mobilising_armies_scoreboard") { id ->
            for ((index, entry) in top().withIndex()) {
                interfaces.sendText(id, "mob_name${index + 1}", entry.first)
                interfaces.sendText(id, "mob_score${index + 1}", entry.second.toDigitGroupString())
            }
        }
    }

    /**
     * A player's display [name] and [rank] when they last finished a battle, at [played] in seconds since 1970
     */
    internal data class Entry(val name: String, val rank: Int, val played: Int)

    companion object {
        private const val ROWS = 10
        private val logger = InlineLogger()

        // One write at a time and in the order they were asked for, on the threads player saves are written from
        private val scope = CoroutineScope(Dispatchers.IO.limitedParallelism(1) + SupervisorJob())
        private val handler = CoroutineExceptionHandler { _, exception ->
            logger.error(exception) { "Error saving the Mobilising Armies scoreboard!" }
        }

        // Everyone who has played recently, highest rank first
        internal val entries = mutableListOf<Entry>()

        // The last write of the file asked for
        internal var saving: Job? = null

        /**
         * Display name and rank of the ten highest ranked players who have played recently, highest first
         */
        internal fun top(): List<Pair<String, Int>> {
            val oldest = oldest()
            return entries.filter { it.played >= oldest }.take(ROWS).map { it.name to it.rank }
        }

        /**
         * Puts [player] on the board or renews their place on it, called whenever they finish a battle
         */
        fun record(player: Player) {
            val rank = player["mobilising_armies_rank", 0]
            if (player.isBot || rank <= 0) {
                return
            }
            val oldest = oldest()
            entries.removeAll { it.name == player.name || it.played < oldest }
            entries.add(Entry(player.name, rank, epochSeconds()))
            // Players level on rank stay in the order they got there
            entries.sortByDescending { it.rank }
            if (Settings["storage.disabled", false]) {
                return
            }
            val file = file()
            val lines = entries.toList()
            saving = scope.launch(handler) {
                withContext(NonCancellable) {
                    file.parentFile.mkdirs()
                    Config.atomicFileWriter(file) {
                        for (entry in lines) {
                            writeKey(entry.name, escapeKey = true)
                            writeValue(listOf(entry.rank, entry.played))
                            write("\n")
                        }
                    }
                }
            }
        }

        internal fun load() {
            entries.clear()
            val file = file()
            if (Settings["storage.disabled", false] || !file.exists()) {
                return
            }
            val oldest = oldest()
            Config.fileReader(file) {
                while (nextPair()) {
                    val name = key()
                    var index = 0
                    var rank = 0
                    var played = 0
                    while (nextElement()) {
                        when (index++) {
                            0 -> rank = int()
                            else -> played = int()
                        }
                    }
                    if (played >= oldest) {
                        entries.add(Entry(name, rank, played))
                    }
                }
            }
            entries.sortByDescending { it.rank }
        }

        /**
         * The time since which a player has to have finished a battle to be listed
         */
        private fun oldest() = epochSeconds() - TimeUnit.DAYS.toSeconds(Tables.int("mobilising_armies_battle.scoreboard_days.amount").toLong()).toInt()

        private fun file() = File(Settings["storage.players.path"]).resolve(Settings["storage.mobilisingArmies.scoreboard.path", "mobilising_armies/scoreboard.toml"])
    }
}
