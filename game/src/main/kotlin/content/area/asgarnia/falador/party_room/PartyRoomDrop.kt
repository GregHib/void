package content.area.asgarnia.falador.party_room

import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.social.trade.exchange.history.ExchangeHistory
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveAllToLimit
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Party Pete counts down to the balloons dropping. The more the items are worth the longer it takes
 * and the more npcs advertise it, as was the case from November 2007 until February 2011.
 * https://runescape.wiki/w/Update:Party_Room_Changes
 */
class PartyRoomDrop(private val history: ExchangeHistory) : Script {

    private var elapsed = 0
    private var announcers: List<NPC> = emptyList()

    init {
        npcTimerStart("party_room_drop") {
            start()
            1
        }

        npcTimerTick("party_room_drop") { tick() }
    }

    private fun start() {
        PartyRoomChest.chest.transaction {
            moveAllToLimit(PartyRoomChest.dropping)
        }
        PartyRoomChest.refresh()
        value = value()
        val advert = Tables.get("party_room_drop").rows().last { value >= it.int("value") }
        val ids = advert.npcList("announcers")
        highValue = advert.bool("all_bankers")
        announcers = NPCs.filter { it.id in ids || (highValue && it.id.startsWith("banker") && it.id != "banker_tutorial_island") }
        countdown = advert.int("ticks")
        elapsed = 0
    }

    private fun value(): Long = PartyRoomChest.dropping.items.filter { it.isNotEmpty() }.sumOf { item ->
        history.marketPrice((if (item.isNote) item.noted else null)?.id ?: item.id).toLong() * item.amount
    }

    private fun NPC.tick(): Int {
        if (countdown > 0) {
            say(countdown.toString())
            advertise()
            countdown--
            for (player in Players) {
                if (player.hasOpen("party_room_dropping")) {
                    player.interfaces.sendText("party_room_dropping", "time", countdown.toString())
                }
            }
            return Timer.CONTINUE
        }
        if (elapsed == 0) {
            // https://youtu.be/giofl1mTP_M?t=135
            say("Dropping now!")
        }
        if (elapsed < DROP_TICKS && elapsed % 2 == 0) {
            drop()
        }
        value = value()
        advertise()
        return if (elapsed++ < DROP_TICKS + BALLOON_TICKS) Timer.CONTINUE else Timer.CANCEL
    }

    /**
     * Everyone shouts in their own time, how often is measured from https://youtu.be/daVaGFTakDM?t=84
     * The wording was the same in January 2011 https://youtu.be/t7SQiFYcwxI?t=33
     */
    private fun advertise() {
        if (value == 0L) {
            return
        }
        // Footage only shows values under 1M as "658K", showing 1M and over as "5M" is a guess
        val worth = if (value >= 1_000_000) "${value / 1_000_000}M" else "${value / 1000}K"
        val time = if (countdown > 0) "in ${time()}" else "happening now"
        val chance = when (countdown) {
            0 -> 20
            in 1..FINAL_TICKS -> 3
            else -> 8
        }
        for (npc in announcers) {
            if (random.nextInt(chance) == 0) {
                npc.say("$worth drop in the party room $time!")
            }
        }
    }

    private fun drop() {
        for (tile in Areas["falador_party_room"].filter(::free).shuffled(random).take(BALLOONS_PER_WAVE)) {
            GameObjects.add("party_balloon_${BALLOONS.random(random)}", tile, ticks = BALLOON_TICKS, collision = false)
        }
    }

    private fun free(tile: Tile) = GameObjects.getLayer(tile, ObjectLayer.GROUND) == null && !Collisions.check(tile, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

    companion object {
        // Party Pete says 200 balloons are dropped, they take about 25 seconds to fill the room https://youtu.be/giofl1mTP_M?t=134
        private const val DROP_TICKS = 40
        private const val BALLOONS_PER_WAVE = 10

        // Two minutes https://oldschool.runescape.wiki/w/Party_Balloon
        private const val BALLOON_TICKS = 200

        // Minutes are no longer rounded near the end https://youtu.be/daVaGFTakDM?t=224
        private const val FINAL_TICKS = 50

        private val ROOM = Tile(3046, 3378).regionLevel

        private val BALLOONS = listOf("yellow", "red", "blue", "green", "purple", "white", "pair", "trio")

        private var highValue = false

        /**
         * Total worth of the items in the drop
         */
        var value = 0L
            private set

        /**
         * Ticks until the balloons drop, stops with Party Pete's timer if he's removed
         */
        var countdown = 0
            get() = if (NPCs.findOrNull(ROOM, "party_pete")?.softTimers?.contains("party_room_drop") == true) field else 0
            private set

        /**
         * Whether bankers are offering teleports to an upcoming drop
         */
        val teleports: Boolean
            get() = countdown > 0 && highValue

        /**
         * Time left until the drop, where 100 ticks are called a minute
         */
        fun time(): String = when {
            countdown <= FINAL_TICKS -> countdown.toString()
            countdown < 200 -> "1 minute"
            else -> "${countdown / 100} minutes"
        }
    }
}
