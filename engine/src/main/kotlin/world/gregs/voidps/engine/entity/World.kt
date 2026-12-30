package world.gregs.voidps.engine.entity

import com.github.michaelbull.logging.InlineLogger
import org.koin.core.component.KoinComponent
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.variable.VariableStore
import world.gregs.voidps.engine.client.variable.Variables
import world.gregs.voidps.engine.data.ConfigFiles
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.npc.loadNpcSpawns
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.loadItemSpawns
import world.gregs.voidps.engine.entity.obj.loadObjectSpawns
import world.gregs.voidps.engine.timer.TimerQueue
import world.gregs.voidps.engine.timer.Timers
import world.gregs.voidps.type.Tile
import java.util.concurrent.ConcurrentHashMap

const val MAX_PLAYERS = 0x800 // 2048
const val MAX_NPCS = 0x8000 // 32768

object World : Entity, VariableStore, Runnable, KoinComponent {
    override var tile = Tile.EMPTY

    override val variables = Variables(this)
    private val logger = InlineLogger()

    val members by Settings.bool("world.members", false)

    fun start(files: ConfigFiles) {
        loadItemSpawns(files.list(Settings["spawns.items"]))
        loadObjectSpawns(files.list(Settings["spawns.objects"]))
        Spawn.world(files)
        loadNpcSpawns()
    }

    val timers: Timers = TimerQueue(this)

    private val actions = ConcurrentHashMap<String, Pair<Int, () -> Unit>>()

    fun queue(name: String, initialDelay: Int = 0, block: () -> Unit) {
        actions[name] = (GameLoop.tick + initialDelay) to block
    }

    fun containsQueue(name: String) = actions.containsKey(name)

    override fun run() {
        timers.run()
        val iterator = actions.iterator()
        while (iterator.hasNext()) {
            val (_, pair) = iterator.next()
            val (tick, block) = pair
            if (GameLoop.tick <= tick) {
                continue
            }
            iterator.remove()
            try {
                block.invoke()
            } catch (e: Exception) {
                logger.error(e) { "Error in world action!" }
            }
        }
    }

    fun clearQueue(name: String) {
        actions.remove(name)
    }

    fun clear() {
        timers.clearAll()
        for ((_, block) in actions.values) {
            block.invoke()
        }
        actions.clear()
    }

    /**
     * Whether players are being despawned because the server is closing rather than by logging out
     */
    var shuttingDown = false
        private set

    fun shutdown() {
        shuttingDown = true
        try {
            // Don't want to do Players.clear() otherwise don't know who to save.
            for (player in Players) {
                player["logged_out"] = true
                Despawn.player(player)
            }
            Despawn.world()
        } finally {
            shuttingDown = false
        }
    }
}
