package content.minigame.fishing_trawler

import content.entity.player.dialogue.type.statement
import content.quest.closeTabs
import content.quest.openTabs
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.shakeCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.PatrolDefinitions
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Patrol
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Keep Murphy's leaking trawler afloat for a share of what its net catches.
 * The Murphy on the dry ship keeps track of the voyage, of which there is only ever one at a time.
 *
 * https://runescape.wiki/w/Fishing_Trawler?oldid=3802035
 *
 * How often things happen was measured from a solo trip https://youtu.be/EiYTlFxm7Yo and a large
 * crew https://youtu.be/MumksJj1CO4, both agree with what Lost City found for 2004:
 * https://github.com/LostCityRS/Content/tree/254/scripts/minigames/game_trawler
 */
class FishingTrawler(private val patrols: PatrolDefinitions) : Script {

    init {
        npcDefaultMode("murphy_fishing_trawler,murphy_fishing_trawler_2") {
            Patrol(this, patrols.get(id).waypoints, resume = true)
        }

        entered("fishing_trawler_port") {
            forbidSummoning()
            board()
        }

        exited("fishing_trawler_port") {
            clear("no_summoning_message")
            // Anyone who got off before the ship left stays behind
            if (!atSea(this)) {
                clear("fishing_trawler_crew")
            }
        }

        entered("fishing_trawler") {
            forbidSummoning()
        }

        npcTimerStart("fishing_trawler") { 1 }

        npcTimerTick("fishing_trawler") {
            if (contains("trawler_step")) work() else countDown()
        }

        exited("fishing_trawler") {
            goAshore()
        }

        playerDespawn {
            washAshore()
        }

        // Anyone the server stopped with aboard has no trip to come back to
        playerSpawn {
            washAshore()
        }

        // https://runescape.wiki/w/Fishing_Trawler?oldid=3802035 is marked as a safe activity
        playerDeath {
            if (atSea(this)) {
                it.dropItems = false
            }
        }

        blockTeleports("You're too far from shore to teleport!") { atSea(this) }

        interfaceOption("Close", "fishing_trawler_help:close") {
            close("fishing_trawler_help")
        }

        objectOperate("Operate", "fishing_trawler_winch") {
            // https://youtu.be/MumksJj1CO4?t=312
            message("It seems the winch is jammed - I can't move it.")
        }
    }

    private fun Player.forbidSummoning() {
        set("no_summoning_message", "You can't summon a familiar on the trawler.") // TODO proper message
    }

    private fun Player.washAshore() {
        if (atSea(this)) {
            tele(Areas["fishing_trawler_shore"].let { it.random(this) ?: it.random() })
        }
    }

    /**
     * The first of the crew to board has Murphy get ready to leave
     */
    private fun Player.board() {
        val murphy = murphy() ?: return
        if (murphy.contains("trawler_step")) {
            // https://youtu.be/VwJTPJJ2DtA?t=78
            message("There is already someone on a fishing trip!")
            message("Try back in a few minutes.")
            return
        }
        if (!murphy.softTimers.contains("fishing_trawler")) {
            murphy["trawler_departure"] = DEPARTURE_TICKS
            murphy.softTimers.start("fishing_trawler")
            message("Trawler will leave in 1 minute.")
            weakQueue("fishing_trawler_departure") {
                statement("Trawler will leave in 1 minute.\nIf you have a team get them on board now!")
            }
        }
    }

    private fun NPC.countDown(): Int {
        val waiting = Players.filter { it.tile in Areas["fishing_trawler_port"] }
        if (waiting.isEmpty()) {
            clear("trawler_departure")
            return Timer.CANCEL
        }
        val remaining = dec("trawler_departure")
        // https://youtu.be/EiYTlFxm7Yo
        val seconds = when (remaining) {
            50 -> 30
            33 -> 20
            17 -> 10
            else -> 0
        }
        if (seconds > 0) {
            for (player in waiting) {
                player.message("Trawler will leave in $seconds seconds.")
            }
        }
        if (remaining > 0) {
            return 1
        }
        clear("trawler_departure")
        set("trawler_step", 0)
        for (player in waiting) {
            player["fishing_trawler_crew"] = true
            interrupt(player, "fishing_trawler_sail") {
                sailOut()
            }
        }
        return JOURNEY_TICKS + SETTLE_TICKS
    }

    private suspend fun Player.sailOut() {
        if (!get("fishing_trawler_crew", false)) {
            return
        }
        TrawlerCatch.discard(this)
        set("fishing_trawler_sailed", true)
        journey("port_khazard_to_sea", "You sail out to Sea.")
        tele(Areas["fishing_trawler_hold"].let { it.random(this) ?: it.random() })
        set("fishing_trawler_activity", MAX_ACTIVITY)
        set("fishing_trawler_activity_warning", false)
        open("fishing_trawler_overlay")
        open("fishing_trawler_help")
        // The ship sways and rolls until reaching shore
        shakeCamera(type = 4, intensity = 0, movement = 20, speed = 4, cycle = 0)
        shakeCamera(type = 1, intensity = 0, movement = 20, speed = 5, cycle = 0)
    }

    private suspend fun Player.sailBack() {
        message("Murphy turns the boat towards shore.")
        close("fishing_trawler_overlay")
        journey("sea_to_port_khazard", "You sail back to Port Khazard.")
        tele(Areas["fishing_trawler_pier"].let { it.random(this) ?: it.random() })
    }

    /**
     * https://youtu.be/EiYTlFxm7Yo?t=10
     */
    private suspend fun Player.journey(destination: String, title: String) {
        closeTabs()
        sendScript("clear_ships")
        jingle("sailing_journey")
        open("journey_ship")
        interfaces.sendText("journey_ship", "title", title)
        set("ships_set_destination", destination)
        delay(JOURNEY_TICKS)
        close("journey_ship")
        openTabs()
    }

    private fun Player.goAshore() {
        clear("no_summoning_message")
        clear("fishing_trawler_crew")
        close("fishing_trawler_overlay")
        clearCamera()
        TrawlerWreck.rescue(this)
    }

    /**
     * Everything on the ship happens in steps [STEP_TICKS] apart
     */
    private fun NPC.work(): Int {
        val crew = Players.filter { it["fishing_trawler_crew", false] }
        if (crew.isEmpty()) {
            return dock()
        }
        val step = inc("trawler_step")
        if (step >= STEPS) {
            val share = get("trawler_catch", 0) / 2 / crew.size
            for (player in crew) {
                player.clear("fishing_trawler_crew")
                TrawlerCatch.land(player, share)
                interrupt(player, "fishing_trawler_return") {
                    sailBack()
                }
            }
            return dock()
        }
        val water = inc("trawler_water", TrawlerLeaks.open())
        TrawlerLeaks.spring(crew.size)
        // The ship doesn't shrink when some of the crew leave
        val size = getOrPut("trawler_crew_size") { crew.size }
        if (water >= capacity(size)) {
            crew.forEach(TrawlerWreck::sink)
            return dock()
        }
        if (water >= FLOOD_WATER && !flooded()) {
            swapShips(crew, FLOODED_OFFSET)
        } else if (water < 1 && flooded()) {
            swapShips(crew, -FLOODED_OFFSET)
        }
        if (!TrawlerNet.ripped() && random.nextInt(RIP_CHANCE) == 0) {
            TrawlerNet.rip()
            for (player in crew) {
                player.message("The net has ripped!")
            }
        }
        if (!TrawlerNet.ripped()) {
            inc("trawler_catch", crew.count { random.nextInt(CATCH_CHANCE) == 0 })
        }
        shout()
        for (player in crew) {
            player.refresh(this, size, step)
            player.tire()
        }
        return STEP_TICKS
    }

    /**
     * Gets the ship ready for the next trip, and leaves on it when there's already a crew waiting
     */
    private fun NPC.dock(): Int {
        clear("trawler_step")
        clear("trawler_water")
        clear("trawler_catch")
        clear("trawler_flooded")
        clear("trawler_crew_size")
        TrawlerLeaks.reset()
        TrawlerNet.reset()
        val waiting = Players.filter { it.tile in Areas["fishing_trawler_port"] }
        if (waiting.isEmpty()) {
            return Timer.CANCEL
        }
        set("trawler_departure", DEPARTURE_TICKS)
        for (player in waiting) {
            player.message("Trawler will leave in 1 minute.")
        }
        return 1
    }

    /**
     * There are two ships, one with a dry hold and one with it under water
     */
    private fun NPC.swapShips(crew: List<Player>, offset: Int) {
        set("trawler_flooded", offset > 0)
        for (player in crew) {
            player.tele(player.tile.addX(offset))
        }
    }

    private fun Player.refresh(murphy: NPC, crew: Int, step: Int) {
        set("fishing_trawler_crew_size", crew)
        set("fishing_trawler_water_level", murphy["trawler_water", 0])
        set("fishing_trawler_net_ripped", TrawlerNet.ripped())
        set("fishing_trawler_total_catch", murphy["trawler_catch", 0])
        set("fishing_trawler_minutes", (STEPS - step) * MINUTES / STEPS)
    }

    /**
     * The activity bar empties unless the player keeps helping out
     */
    private fun Player.tire() {
        val activity = get("fishing_trawler_activity", MAX_ACTIVITY) - ACTIVITY_DRAIN
        if (activity <= 0) {
            message("You haven't been helping out, so Murphy throws you overboard!") // TODO proper message
            TrawlerWreck.sink(this)
            return
        }
        set("fishing_trawler_activity", activity)
        if (activity >= ACTIVITY_WARNING) {
            set("fishing_trawler_activity_warning", false)
        } else if (!get("fishing_trawler_activity_warning", false)) {
            set("fishing_trawler_activity_warning", true)
            message("<red>Warning:</col> Your activity bar is getting low! Help out in the trawler to refill it!") // TODO proper message
        }
    }

    /**
     * Murphy's lines depend on how the ship is doing
     * https://oldschool.runescape.wiki/w/Transcript:Murphy?oldid=15281409#When_at_sea
     */
    private fun NPC.shout() {
        if (random.nextInt(SHOUT_CHANCE) != 0) {
            return
        }
        val water = get("trawler_water", 0)
        val lines = when {
            TrawlerNet.ripped() -> listOf("Arrh! Check that net!")
            water == 0 -> listOf("Let's get this net full with fishies!")
            water < 20 -> listOf("Let's get this net full with fishies!", "Blistering barnacles!", "That's the stuff, fill those holes!")
            water < FLOOD_WATER -> listOf("The water is coming in matey!", "You'll need to start bailing soon!")
            water < 80 -> listOf("It's a fierce sea today traveller.", "Land lubbers!", "My mother could bail better than that!", "We'll all end up in a watery grave!")
            else -> listOf("Noooooo!", "We're all doomed!", "We're going under!", "Mummy!")
        }
        murphyAboard()?.say(lines.random(random))
    }

    companion object {
        const val FLOODED_OFFSET = 128
        private const val MAX_ACTIVITY = 1000

        private const val STEP_TICKS = 5

        // A real 12 minutes as the overlay says, though in footage each minute shown lasts only 50 seconds
        private const val STEPS = 240
        private const val MINUTES = 12

        private const val DEPARTURE_TICKS = 100
        private const val JOURNEY_TICKS = 20
        private const val SETTLE_TICKS = 13

        // https://youtu.be/EiYTlFxm7Yo?t=96 at 30%, https://youtu.be/MumksJj1CO4?t=67 at 17%
        private const val FLOOD_WATER = 30
        private const val RIP_CHANCE = 16

        // For half a fish
        private const val CATCH_CHANCE = 5
        private const val SHOUT_CHANCE = 5

        // Measured from https://youtu.be/MumksJj1CO4?t=300
        private const val ACTIVITY_DRAIN = 25

        // The bar turns orange below this
        private const val ACTIVITY_WARNING = 250

        /**
         * How much water sinks the ship, the water bar is filled by the same amounts
         */
        private fun capacity(crew: Int) = 75 + 25 * crew.coerceAtMost(4)

        /**
         * The Murphy who keeps track of the voyage
         */
        fun murphy(): NPC? = NPCs.findBySpawnOrNull(Tile(1885, 4825), "murphy_fishing_trawler")

        private fun murphyAboard(): NPC? = if (flooded()) NPCs.findBySpawnOrNull(Tile(2013, 4825), "murphy_fishing_trawler_2") else murphy()

        fun flooded(): Boolean = murphy()?.get("trawler_flooded", false) ?: false

        fun atSea(player: Player): Boolean = player.tile in Areas["fishing_trawler"]

        /**
         * The ship doesn't wait for anyone to finish what they're doing, or reading
         */
        fun interrupt(player: Player, name: String, block: suspend Player.() -> Unit) {
            player.closeDialogue()
            player.strongQueue(name, block = block)
        }

        /**
         * Refills the activity bar of a [player] who has made themselves useful
         */
        fun helped(player: Player, amount: Int) {
            if (player["fishing_trawler_crew", false]) {
                player["fishing_trawler_activity"] = (player["fishing_trawler_activity", 0] + amount).coerceAtMost(MAX_ACTIVITY)
            }
        }

        /**
         * Only fishing can be trained at sea
         * https://runescape.wiki/w/Update:Stealing_Creation 11 November 2008
         */
        fun skillBlocked(player: Player): Boolean {
            if (!atSea(player)) {
                return false
            }
            player.message("You can't do that on the trawler.") // TODO proper message
            return true
        }

        /**
         * Murphy stops on the spot to cheer or cry about how things are going
         */
        fun emote(anim: String) {
            val murphy = murphyAboard() ?: return
            murphy.queue("fishing_trawler_emote") {
                val patrol = murphy.mode as? Patrol ?: return@queue
                murphy.mode = EmptyMode
                animDelay(anim)
                murphy.mode = patrol
            }
        }
    }
}
