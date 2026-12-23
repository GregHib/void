package content.area.asgarnia.falador.party_room

import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.social.trade.exchange.history.ExchangeHistory
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.config.RowDefinition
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

    private var waves = 0

    init {
        npcTimerStart("party_room_drop") {
            start()
            1
        }

        npcTimerTick("party_room_drop") {
            if (countdown > 0) {
                count()
                Timer.CONTINUE
            } else if (waves++ < WAVES) {
                drop()
                WAVE_TICKS
            } else {
                Timer.CANCEL
            }
        }
    }

    private fun start() {
        PartyRoomChest.chest.transaction {
            moveAllToLimit(PartyRoomChest.dropping)
        }
        PartyRoomChest.refresh()
        value = PartyRoomChest.dropping.items.sumOf { item ->
            if (item.isEmpty()) 0L else history.marketPrice((if (item.isNote) item.noted else null)?.id ?: item.id).toLong() * item.amount
        }
        advert = Tables.get("party_room_drop").rows().last { value >= it.int("value") }
        countdown = advert!!.int("ticks")
        waves = 0
    }

    private fun NPC.count() {
        say(countdown.toString())
        if (countdown % ADVERT_TICKS == 0) {
            advertise()
        }
        countdown--
        for (player in Players) {
            if (player.hasOpen("party_room_dropping")) {
                player.interfaces.sendText("party_room_dropping", "time", countdown.toString())
            }
        }
    }

    /**
     * The wording is from https://runescape.wiki/w/File:Party_room_bank_advertise.png
     * and the value and ticks to a minute from https://runescape.wiki/w/Party_Pete
     */
    private fun advertise() {
        val advert = advert ?: return
        val message = "${worth()} drop at the Falador party room in ${(countdown + 99) / 100} minutes!"
        val announcers = advert.npcList("announcers")
        val bankers = advert.bool("all_bankers")
        for (npc in NPCs) {
            if (npc.id in announcers || (bankers && npc.id.startsWith("banker") && npc.id != "banker_tutorial_island")) {
                npc.say(message)
            }
        }
    }

    private fun worth() = if (value >= 1_000_000) "${value / 1_000_000} million" else "${value / 1000}k" // Guessed below a million

    private fun drop() {
        for (tile in Areas["falador_party_room"].filter(::free).shuffled(random).take(BALLOONS_PER_WAVE)) {
            GameObjects.add("party_balloon_${BALLOONS.random(random)}", tile, ticks = random.nextInt(200, 300), collision = false) // Lifetime is guessed
        }
    }

    private fun free(tile: Tile) = GameObjects.getLayer(tile, ObjectLayer.GROUND) == null && !Collisions.check(tile, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

    companion object {
        // 200 balloons are dropped according to Party Pete, the spread of them is guessed
        private const val WAVES = 10
        private const val WAVE_TICKS = 2
        private const val BALLOONS_PER_WAVE = 20

        // Guessed
        private const val ADVERT_TICKS = 25

        private val ROOM = Tile(3046, 3378).regionLevel

        private val BALLOONS = listOf("yellow", "red", "blue", "green", "purple", "white", "pair", "trio")

        private var value = 0L
        private var advert: RowDefinition? = null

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
            get() = countdown > 0 && advert?.bool("all_bankers") == true
    }
}
