package world.gregs.voidps.engine.entity.character.player

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.channels.Channel
import org.rsmod.game.pathfinder.collision.CollisionStrategy
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.client.instruction.InstructionTask
import world.gregs.voidps.engine.client.ui.InterfaceOptions
import world.gregs.voidps.engine.client.ui.Interfaces
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.update.view.Viewport
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.client.variable.Variables
import world.gregs.voidps.engine.data.RecentEvent
import world.gregs.voidps.engine.data.exchange.ExchangeHistory
import world.gregs.voidps.engine.data.exchange.ExchangeOffer
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Mode
import world.gregs.voidps.engine.entity.character.mode.move.Steps
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.equip.BodyParts
import world.gregs.voidps.engine.entity.character.player.skill.exp.Experience
import world.gregs.voidps.engine.entity.character.player.skill.level.Levels
import world.gregs.voidps.engine.inv.Inventories
import world.gregs.voidps.engine.queue.ActionQueue
import world.gregs.voidps.engine.suspend.Suspension
import world.gregs.voidps.engine.timer.TimerQueue
import world.gregs.voidps.engine.timer.Timers
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.login.protocol.visual.PlayerVisuals
import world.gregs.voidps.type.Tile

/**
 * A player controlled by client or bot
 */
class Player(
    override var index: Int = -1,
    override var tile: Tile = Tile.EMPTY,
    val inventories: Inventories = Inventories(),
    variables: MutableMap<String, Any> = mutableMapOf(),
    val experience: Experience = Experience(),
    override val levels: Levels = Levels(),
    val friends: MutableMap<String, ClanRank> = mutableMapOf(),
    val ignores: MutableList<String> = mutableListOf(),
    var client: Client? = null,
    var viewport: Viewport? = null,
    var accountName: String = "",
    var passwordHash: String = "",
    val body: BodyParts = BodyParts(),
    val offers: Array<ExchangeOffer> = Array(6) { ExchangeOffer() },
    val history: MutableList<ExchangeHistory> = mutableListOf(),
    val kills: MutableMap<String, Int> = mutableMapOf(),
    val records: MutableMap<String, Int> = mutableMapOf(),
    val recentEvents: MutableList<RecentEvent> = mutableListOf(),
) : Character {

    override val visuals: PlayerVisuals = PlayerVisuals(body)
    override val blockMove = 0
    override val collisionFlag = CollisionFlag.BLOCK_PLAYERS

    init {
        if (index != -1) {
            visuals.hits.self = -index
        }
    }

    fun closeModal() {
        closeMenu()
        queue.clearWeak()
    }

    override val size: Int
        get() = appearance.size

    override var mode: Mode = EmptyMode
        set(value) {
            field.stop(value)
            if (value !is EmptyMode && get("debug", false)) {
                logger.debug { "$value" }
            }
            field = value
            value.start()
        }

    val instructions = Channel<Instruction>(capacity = InstructionTask.MAX_INSTRUCTIONS)
    val options = PlayerOptions(this)
    lateinit var interfaces: Interfaces
    lateinit var interfaceOptions: InterfaceOptions
    override lateinit var collision: CollisionStrategy
//    val area: AreaQueue = AreaQueue(this)

    val networked: Boolean
        get() = client != null && viewport != null

    override var suspension: Suspension? = null
    override var delay: Int = 0
    override var dead: Boolean = false

    /**
     * Hidden from every other player, while still seeing themselves
     */
    var unseen: Boolean = false

    override var queue: ActionQueue<*> = ActionQueue(this)

    /**
     * Always ticks
     */
    override var softTimers: Timers = TimerQueue(this)

    /**
     * Ticks while not delayed or has interface open
     */
    var timers = TimerQueue(this)

    override var variables: Variables = PlayerVariables(this, variables)

    override val steps = Steps(this)
    override var walkTrigger: (() -> Unit)? = null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as Player
        return index == other.index
    }

    override fun hashCode(): Int = index

    override fun toString(): String = "Player($accountName, tile=$tile)"

    companion object {
        private val logger = InlineLogger("Player")
    }
}
