package content.minigame.mobilising_armies

import content.bot.isBot
import world.gregs.config.Config
import world.gregs.config.writeKey
import world.gregs.config.writeValue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import java.io.File

/**
 * The Mobilising Armies Scoreboards in the command centre and the briefing rooms: "Rank scoreboard of top 10 players
 * who have played recently." The ten are kept in a file beside the player saves so the boards survive a restart.
 */
class MobilisingArmiesScoreboard : Script {

    init {
        worldSpawn {
            load()
        }

        objectOperate("View", "mobilising_armies_scoreboard,mobilising_armies_briefing_room_scoreboard") {
            open("mobilising_armies_scoreboard")
        }

        // Rows nobody has taken keep the board's own "Nobody yet" and "--"
        interfaceOpened("mobilising_armies_scoreboard") { id ->
            for ((index, entry) in top.withIndex()) {
                interfaces.sendText(id, "mob_name${index + 1}", entry.first)
                interfaces.sendText(id, "mob_score${index + 1}", entry.second.toDigitGroupString())
            }
        }
    }

    companion object {
        private const val ROWS = 10

        // Display name and rank, highest first
        internal val top = mutableListOf<Pair<String, Int>>()

        /**
         * Puts [player] on the board if their rank is among the ten highest, called whenever they finish a battle
         * TODO estimate: how long ago "recently" was, a player stays until ten others outrank them
         */
        fun record(player: Player) {
            val rank = player["mobilising_armies_rank", 0]
            if (player.isBot || rank <= 0) {
                return
            }
            val before = top.toList()
            top.removeAll { it.first == player.name }
            top.add(player.name to rank)
            // Players level on rank stay in the order they got there
            top.sortByDescending { it.second }
            while (top.size > ROWS) {
                top.removeAt(top.lastIndex)
            }
            if (top == before || Settings["storage.disabled", false]) {
                return
            }
            // shortcut: written on the game thread, ten lines at most a few times a battle; queue it should that ever show in tick times
            val file = file()
            file.parentFile.mkdirs()
            Config.atomicFileWriter(file) {
                for ((name, score) in top) {
                    writeKey(name, escapeKey = true)
                    writeValue(score)
                    write("\n")
                }
            }
        }

        internal fun load() {
            top.clear()
            val file = file()
            if (Settings["storage.disabled", false] || !file.exists()) {
                return
            }
            Config.fileReader(file) {
                while (nextPair()) {
                    val name = key()
                    top.add(name to int())
                }
            }
            top.sortByDescending { it.second }
        }

        private fun file() = File(Settings["storage.players.path"]).resolve(Settings["storage.mobilisingArmies.scoreboard.path", "mobilising_armies/scoreboard.toml"])
    }
}
