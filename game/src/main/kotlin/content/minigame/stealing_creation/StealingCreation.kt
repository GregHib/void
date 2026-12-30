package content.minigame.stealing_creation

import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.combat.killer
import content.entity.combat.target
import content.entity.combat.underAttack
import content.entity.world.music.playTrack
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.praying
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import content.social.trade.offer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Death
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Runs games of Stealing Creation. Each game is built in its own instance and controlled by the mystic in the blue base,
 * which holds the arena's plots, both teams and their stores of deposited items.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110
 */
class StealingCreation : Script {

    init {
        npcTimerStart("stealing_creation_game") { 1 }

        npcTimerTick("stealing_creation_game") {
            gameTick()
        }

        playerDeath { onDeath ->
            val npc = controller(this) ?: return@playerDeath
            val team = team(this) ?: return@playerDeath
            onDeath.dropItems = false
            onDeath.teleport = respawnTile(npc, team, tile)
            // Kept so a game that ends before the respawn can send them to the exit, not back into the arena
            set("stealing_creation_death", onDeath)
            dropAll(npc)
        }

        // "If the player has not been able to complete their previous game due to logging out, leaving or lag, they are not allowed
        // to start another game for five minutes". https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Entering_a_game
        playerDespawn {
            if (controller(this) != null) {
                leave(this, deserter = true)
            }
        }

        // A server that stops mid-game saves its players where they stood, cape and clay and all, with no game to go back to
        playerSpawn {
            if (controller(this) == null && equipment[EquipSlot.Cape.index].id.startsWith("cape_stealing_creation")) {
                reset(this)
                tele(Areas["stealing_creation_portal"].random())
            }
        }
    }

    private fun NPC.gameTick(): Int {
        val ticks = inc("stealing_creation_ticks")
        StealingCreationBarriers.decay(this)
        if (ticks >= this["stealing_creation_end_tick", gameTicks]) {
            endGame(this)
            return Timer.CANCEL
        }
        return Timer.CONTINUE
    }

    /**
     * Drops everything carried where the player died, owned by whoever did the most damage.
     * Protect Item keeps the single most valuable item and the team cape is never dropped.
     * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Death
     */
    private fun Player.dropAll(npc: NPC) {
        // Noted now as the death itself clears it
        val killer = killer as? Player
        // Anyone still set on them finds nobody there once they're back in their base
        for (player in players(npc, "blue") + players(npc, "red")) {
            if (player.target == this) {
                player.message("Your target seems to have disappeared.")
            }
        }
        // A lesson's items are for the lessons after it, the head mystic's pupil keeps them
        if (npc["stealing_creation_tutorial", false]) {
            creditKill(npc, killer)
            return
        }
        set("stealing_creation_falling", true)
        // The kill counts and what they carried lies where they fell once they have
        val player = this
        val protect = praying("protect_item")
        npc.queue("stealing_creation_drop_$index", DEATH_TICKS) {
            if (controller(player) == npc && player["stealing_creation_falling", false]) {
                player.creditKill(npc, killer)
                // Someone killed on the move goes on another step or two, and what they carried lies with them rather than where they were hit
                player.drop(player["death_tile", player.tile], killer, protect)
            }
        }
    }

    companion object {
        const val PLOTS = 64

        // Until the player has fallen and is moved, the kill was scored and their items appeared on that same tick in a recorded game
        private const val DEATH_TICKS = 6

        // A minute before anyone but the killer can see what was dropped
        private const val REVEAL_TICKS = 100

        // Counted from when it's revealed, two minutes on the ground in all
        private const val DISAPPEAR_TICKS = 100
        const val PLOT_SIZE = 8
        const val GRID = 8

        // Whatever its class, a source gave up one for every clay taken and the fragments ran out after 248 in a recorded game
        const val START_CLAY = 248
        private const val SMALLEST_GRID = 5
        private const val PLAYERS_PER_GRID_STEP = 10

        /**
         * Resources of each class 1-5 in a game (2010 guide statistics), which fill the full size arena along with 12 obstacles
         * https://www.youtube.com/watch?v=1mlpFOF2Fqk&t=3104
         */
        private val classCounts = listOf(8, 10, 8, 5, 2)
        private const val FULL_OBSTACLES = 12
        private const val FIXED_PLOTS = 12
        private const val DESERTER_MINUTES = 5L
        private const val TUTORIAL_FRAGMENTS = 5

        // Estimated, enough time left to make something of the game
        private const val LATE_MINUTES = 5

        /**
         * Where each plot of the training arena is, counted in plots from the base
         */
        private val tutorialPlots = listOf(
            "base" to (0 to 0),
            "reserved_0" to (0 to 1),
            "reserved_1" to (1 to 0),
            "reserved_2" to (1 to 1),
            "tree_1" to (1 to 2),
            "tree_2" to (2 to 1),
            "kiln" to (2 to 2),
            "rift" to (1 to 3),
            "altar" to (2 to 3),
            "fog" to (3 to 2),
        )
        private const val WIN_BONUS = 1.1
        private val gameTicks: Int
            get() = TimeUnit.MINUTES.toTicks(Settings["stealingCreation.gameMinutes", 20])

        private val resources = listOf("rock", "tree", "pool", "swarm")
        private val obstacles = listOf("rift", "wall", "fog", "large_rock", "altar")
        private val mystics = listOf("stealing_creation_mystic", "stealing_creation_mystic_2", "stealing_creation_mystic_3", "stealing_creation_mystic_5")

        /**
         * Tiles a player can respawn on inside a barrier, local to its plot
         */
        // The ring between the barrier and the source, which fills the four tiles in the middle
        internal val entrances = (2..5).flatMap { x -> (2..5).map { y -> x to y } }.filter { (x, y) -> x !in 3..4 || y !in 3..4 }

        /**
         * Reward points per game by personal score, 1 per 1,000 points up to 20,000 then by bracket
         * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Rewards
         */
        private val rewardBrackets = listOf(20_000, 22_000, 26_000, 34_000, 50_000, 82_000, 146_000)

        fun controller(player: Player): NPC? = player.get<NPC>("stealing_creation_controller")?.takeIf { it.index != -1 }

        /**
         * The team [player] is playing for, null when not in a game
         */
        fun team(player: Player): String? {
            if (controller(player) == null) {
                return null
            }
            return player["stealing_creation_team", "none"].takeIf { it != "none" }
        }

        fun players(npc: NPC, team: String): MutableList<Player> = npc.getOrPut("stealing_creation_$team") { mutableListOf() }

        /**
         * Plots along each side of the arena, smaller games play in the corner of the full 8x8 grid
         */
        fun size(npc: NPC): Int = npc["stealing_creation_size", GRID]

        /**
         * The arena "can be very large or very small, dependant on the amount of people in the game"; the sizes themselves are a guess.
         * https://runescape.wiki/w/Stealing_Creation?oldid=2142766
         */
        private fun sizeFor(players: Int) = (SMALLEST_GRID - 1 + (players + PLAYERS_PER_GRID_STEP - 1) / PLAYERS_PER_GRID_STEP).coerceIn(SMALLEST_GRID, GRID)

        fun origin(npc: NPC): Tile = Tile(npc["stealing_creation_arena_x", 0], npc["stealing_creation_arena_y", 0])

        /**
         * Index of the 8x8 plot [tile] is in, or -1 when outside the arena
         */
        fun plot(npc: NPC, tile: Tile): Int {
            val origin = origin(npc)
            if (tile.x < origin.x || tile.y < origin.y || tile.level != origin.level) {
                return -1
            }
            val x = (tile.x - origin.x) / PLOT_SIZE
            val y = (tile.y - origin.y) / PLOT_SIZE
            val size = size(npc)
            if (x >= size || y >= size) {
                return -1
            }
            return x + y * GRID
        }

        fun plotTile(npc: NPC, index: Int): Tile = origin(npc).add((index % GRID) * PLOT_SIZE, (index / GRID) * PLOT_SIZE)

        /**
         * What was placed on a plot: outside (not part of this game's arena), base, empty, kiln, altar, fog, rift, wall, large_rock, reserved_* or a resource and its class such as rock_3
         */
        fun plotType(npc: NPC, index: Int): String = npc.get<List<String>>("stealing_creation_plots")!![index]

        /**
         * The team which owns a plot, either their base or a barrier they've built, or "none"
         */
        fun plotOwner(npc: NPC, index: Int): String = npc.get<MutableList<String>>("stealing_creation_owners")!![index]

        fun setPlotOwner(npc: NPC, index: Int, team: String) {
            npc.get<MutableList<String>>("stealing_creation_owners")!![index] = team
        }

        /**
         * Players can't be attacked or pickpocketed on a plot their team owns, either their base or inside a barrier they've built
         * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Barriers
         */
        fun safe(player: Player): Boolean {
            val npc = controller(player) ?: return false
            val team = team(player) ?: return false
            val index = plot(npc, player.tile)
            if (index == -1 || plotOwner(npc, index) != team) {
                return false
            }
            if (plotType(npc, index) == "base") {
                return true
            }
            val origin = plotTile(npc, index)
            return player.tile.x - origin.x in 2..5 && player.tile.y - origin.y in 2..5
        }

        /**
         * Respawn at whichever is nearer to where they died at [from]: the team's base or inside a barrier the team has built
         */
        fun respawnTile(npc: NPC, team: String, from: Tile): Tile {
            val base = baseIndex(npc, team)
            val nearest = (0 until PLOTS)
                .filter { it == base || plotOwner(npc, it) == team }
                .minByOrNull { plotTile(npc, it).add(PLOT_SIZE / 2, PLOT_SIZE / 2).distanceTo(from) }
            if (nearest == null || nearest == base) {
                return spawnTile(plotTile(npc, base), team)
            }
            val (x, y) = entrances.random(random)
            return plotTile(npc, nearest).add(x, y)
        }

        /**
         * A team's score is the worth of the clay and items stored in its base and of everything its players
         * and their familiars are carrying, counted the same way as a deposit is for the player making it
         */
        fun teamScore(npc: NPC, team: String): Int {
            val carried = players(npc, team).sumOf { player ->
                (player.inventory.items + player.equipment.items + player.beastOfBurden.items)
                    .filter { it.isNotEmpty() && !it.id.startsWith("cape_stealing_creation") }
                    .sumOf { BaseTables.value(it.id) * it.amount }
            }
            return (BaseTables.stored(npc, team) + carried) * 2
        }

        fun baseIndex(npc: NPC, team: String) = if (team == "blue") 0 else corner(size(npc))

        private fun corner(size: Int) = index(size - 1, size - 1)

        /**
         * Builds a new arena and moves both teams into it
         */
        fun start(blue: List<Player>, red: List<Player>): NPC {
            val size = sizeFor(blue.size + red.size)
            val plots = MutableList(PLOTS) { if (it % GRID < size && it / GRID < size) "empty" else "outside" }
            val rotations = IntArray(PLOTS)
            layout(plots, rotations, size)
            val npc = build(plots, rotations, size, mystics.random(random), 4, 2)
            val redBase = plotTile(npc, corner(size))
            val redMystic = NPCs.add(mystics.random(random), redBase.add(3, 5))
            setPlotOwner(npc, corner(size), "red")
            npc["stealing_creation_mystic"] = true
            redMystic["stealing_creation_mystic"] = true
            redMystic["stealing_creation_game"] = npc
            npc["stealing_creation_red_mystic"] = redMystic
            placeDoors(redBase, "red")
            for (player in blue) {
                join(npc, player, "blue")
            }
            for (player in red) {
                join(npc, player, "red")
            }
            for (player in blue + red) {
                player.open("stealing_creation_overlay")
            }
            npc.softTimers.start("stealing_creation_game")
            return npc
        }

        /**
         * Whether there's enough of the game held by [npc] left to be worth joining
         */
        fun joinable(npc: NPC): Boolean = npc.index != -1 &&
            !npc["stealing_creation_ended", false] &&
            npc["stealing_creation_end_tick", gameTicks] - npc["stealing_creation_ticks", 0] > TimeUnit.MINUTES.toTicks(LATE_MINUTES)

        /**
         * Adds [player] to [team] in a game already being played
         */
        fun joinLate(npc: NPC, player: Player, team: String) {
            join(npc, player, team)
            player.open("stealing_creation_overlay")
        }

        /**
         * Builds the head mystic's training arena for [player] alone: a base with one source of fragments, a class 2 tree,
         * a kiln, an altar, a rift and fog around it. There's no other team and no time limit.
         */
        fun tutorial(player: Player): NPC {
            val plots = MutableList(PLOTS) { if (it % GRID < SMALLEST_GRID && it / GRID < SMALLEST_GRID) "empty" else "outside" }
            val rotations = IntArray(PLOTS)
            for ((type, at) in tutorialPlots) {
                plots[index(at.first, at.second)] = type
            }
            rotations[plots.indexOf("fog")] = 3
            // He faces the player, who starts on the tile north of him
            val npc = build(plots, rotations, SMALLEST_GRID, "head_mystic_tutorial", 2, 2, Direction.NORTH)
            npc["stealing_creation_tutorial"] = true
            // Just enough fragments for the lesson, so the source is seen to run out
            npc.get<IntArray>("stealing_creation_clay")!![plots.indexOf("tree_1")] = TUTORIAL_FRAGMENTS
            join(npc, player, "blue")
            player.tele(plotTile(npc, 0).add(2, 3))
            npc.softTimers.start("stealing_creation_tutorial")
            return npc
        }

        /**
         * Fills the score screen with [player]'s own figures as the only player, for the head mystic's example
         */
        fun exampleScores(player: Player) {
            val total = total(player, true)
            showScores(player, "blue", "blue", total, score(player), 0)
            showAwards(player, mapOf(player to "blue"), mapOf(player to total))
        }

        /**
         * Copies each plot's template into a new instance and puts the npc [id] in the blue base to hold the game
         */
        private fun build(plots: List<String>, rotations: IntArray, size: Int, id: String, x: Int, y: Int, direction: Direction = Direction.SOUTH): NPC {
            val origin = Instances.small().tile
            val entries = mutableListOf<Triple<Zone, Zone, Int>>()
            for (index in 0 until PLOTS) {
                val template = plots[index]
                if (template == "outside") {
                    continue
                }
                val from = Zone(Tables.int("stealing_creation_plots.$template.zone_x"), Tables.int("stealing_creation_plots.$template.zone_y"), 0)
                val to = origin.add((index % GRID) * PLOT_SIZE, (index / GRID) * PLOT_SIZE).zone
                entries.add(Triple(from, to, rotations[index]))
            }
            get<DynamicZones>().copy(entries)
            val npc = NPCs.add(id, origin.add(x, y), direction)
            npc["stealing_creation_arena_x"] = origin.x
            npc["stealing_creation_arena_y"] = origin.y
            npc["stealing_creation_size"] = size
            npc["stealing_creation_plots"] = plots.toList()
            npc["stealing_creation_rotations"] = rotations
            npc["stealing_creation_owners"] = MutableList(PLOTS) { "none" }.also {
                it[0] = "blue"
            }
            npc["stealing_creation_clay"] = IntArray(PLOTS) { if (resourceClass(plots[it]) > 0) START_CLAY else 0 }
            npc["stealing_creation_barrier_class"] = IntArray(PLOTS)
            npc["stealing_creation_barrier_hp"] = IntArray(PLOTS)
            npc["stealing_creation_barrier_built"] = IntArray(PLOTS)
            npc["stealing_creation_game"] = npc
            placeDoors(origin, "blue")
            return npc
        }

        /**
         * Shows [player] how many sources of each kind and class still have clay
         */
        fun showClay(player: Player) {
            val npc = controller(player) ?: return
            val clay = npc.get<IntArray>("stealing_creation_clay") ?: return
            val left = (0 until PLOTS).filter { clay[it] > 0 }.map { plotType(npc, it) }.groupingBy { it }.eachCount()
            player["stealing_creation_fragments_left"] = left.filterKeys { resourceClass(it) == 1 }.values.sum()
            for (kind in listOf("pool", "rock", "tree", "swarm")) {
                for (tier in 2..5) {
                    player["stealing_creation_${kind}_class_${tier}_left"] = left.getOrDefault("${kind}_$tier", 0)
                }
            }
            player.open("stealing_creation_clay_status")
        }

        /**
         * Class of clay a resource plot type gives, 0 for anything else
         */
        fun resourceClass(type: String): Int {
            val name = type.substringBeforeLast('_')
            if (name !in resources) {
                return 0
            }
            return type.substringAfterLast('_').toInt()
        }

        /**
         * Places both bases in opposite corners with reserved plots in front of them and one or two kilns in each half,
         * then fills the same share of what's left as the full size arena with resources and obstacles.
         */
        private fun layout(plots: MutableList<String>, rotations: IntArray, size: Int) {
            plots[0] = "base"
            plots[index(0, 1)] = "reserved_0"
            plots[index(1, 0)] = "reserved_1"
            plots[index(1, 1)] = "reserved_2"
            val red = corner(size)
            val reserved = listOf(index(size - 1, size - 2), index(size - 2, size - 1), index(size - 2, size - 2))
            plots[red] = "base"
            for ((tier, index) in reserved.withIndex()) {
                plots[index] = "reserved_$tier"
            }
            for (index in reserved + red) {
                rotations[index] = 2
            }
            repeat(random.nextInt(1, 3)) {
                place(plots, rotations, "kiln", 0 until size, 0 until size / 2)
            }
            repeat(random.nextInt(1, 3)) {
                place(plots, rotations, "kiln", 0 until size, (size + 1) / 2 until size)
            }
            val scale = (size * size - FIXED_PLOTS).toDouble() / (PLOTS - FIXED_PLOTS)
            val sources = (classCounts.sum() * scale).toInt()
            for (i in 0 until sources) {
                // One resource of every game is the highest class
                val tier = if (i == 0) 5 else weightedClass()
                place(plots, rotations, "${resources.random(random)}_$tier", 0 until size, 0 until size)
            }
            for (i in 0 until (FULL_OBSTACLES * scale).toInt()) {
                val type = obstacles.random(random)
                val index = place(plots, rotations, type, 0 until size, 0 until size)
                if (type == "fog" && index != -1) {
                    rotations[index] = 3
                }
            }
        }

        private fun weightedClass(): Int {
            var roll = random.nextInt(classCounts.sum())
            return classCounts.indexOfFirst { count -> (roll < count).also { roll -= count } } + 1
        }

        private fun index(x: Int, y: Int) = x + y * GRID

        /**
         * Puts [type] on a random empty plot within [xRange] and [yRange], returns the plot or -1 if they're all taken
         */
        private fun place(plots: MutableList<String>, rotations: IntArray, type: String, xRange: IntRange, yRange: IntRange): Int {
            val free = xRange.flatMap { x -> yRange.map { y -> index(x, y) } }.filter { plots[it] == "empty" }
            if (free.isEmpty()) {
                return -1
            }
            val index = free.random(random)
            plots[index] = type
            rotations[index] = random.nextInt(4)
            return index
        }

        /**
         * Swaps the base template's force fields for ones that only let [team] through
         */
        private fun placeDoors(base: Tile, team: String) {
            for (x in 0 until PLOT_SIZE) {
                for (y in 0 until PLOT_SIZE) {
                    val tile = base.add(x, y)
                    for (obj in GameObjects.at(tile)) {
                        when (obj.id) {
                            "force_field_stealing_creation" -> GameObjects.replace(obj, "stealing_creation_base_door_$team")
                            "force_field_stealing_creation_2" -> GameObjects.replace(obj, "stealing_creation_base_door_${team}_2")
                        }
                    }
                }
            }
        }

        private fun spawnTile(base: Tile, team: String): Tile = if (team == "blue") base.add(4, 5) else base.add(3, 2)

        private fun join(npc: NPC, player: Player, team: String) {
            players(npc, team).add(player)
            player["stealing_creation_controller"] = npc
            player["stealing_creation_team"] = team
            player["minigame_format"] = "stealing_creation"
            player["in_pvp"] = true
            for (key in scoreKeys) {
                player.clear(key)
            }
            player.clear("stealing_creation_kills")
            player.clear("stealing_creation_deaths")
            // Everyone starts level: no prayers left on from the pen and no stats drained or boosted
            player.clear(player.getActivePrayerVarKey())
            player.levels.clear()
            player.equipment.transaction { set(EquipSlot.Cape.index, Item("cape_stealing_creation_$team")) }
            player.tele(spawnTile(plotTile(npc, baseIndex(npc, team)), team))
            // Set once out of the pen, leaving an area takes it away
            player["in_multi_combat"] = true
            player.options.set(1, "Attack")
            player.options.remove("Trade with")
            player.options.set(4, "Give-to")
            player.options.set(5, "Pickpocket")
            player["stealing_creation_ticks_left"] = npc["stealing_creation_end_tick", gameTicks] - npc["stealing_creation_ticks", 0]
            player.playTrack("stealing_creation")
        }

        private val scoreKeys = listOf(
            "stealing_creation_gathered",
            "stealing_creation_processed",
            "stealing_creation_deposited",
            "stealing_creation_withdrawn",
            "stealing_creation_damage",
        )

        /**
         * Personal score as shown on the game overlay, before any winning bonus
         */
        fun score(player: Player): Int = player["stealing_creation_gathered", 0] +
            player["stealing_creation_processed", 0] +
            player["stealing_creation_damage", 0] +
            depositScore(player)

        private fun depositScore(player: Player) = (player["stealing_creation_deposited", 0] - player["stealing_creation_withdrawn", 0]) * 2

        /**
         * Ends the game early once every resource has been used up
         * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#End_of_the_game
         */
        fun clayExhausted(npc: NPC) {
            val ticks = npc["stealing_creation_ticks", 0]
            val end = npc["stealing_creation_end_tick", gameTicks]
            val minute = TimeUnit.MINUTES.toTicks(1)
            if (end - ticks <= minute) {
                return
            }
            npc["stealing_creation_end_tick"] = ticks + minute
            for (player in players(npc, "blue") + players(npc, "red")) {
                player.message("The last clay has been exhausted. The game will end in one minute.")
                player["stealing_creation_ticks_left"] = minute
                player.close("stealing_creation_overlay")
                player.open("stealing_creation_overlay")
            }
        }

        /**
         * Removes [player] from their game, [deserter]s can't join another for five minutes.
         * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Leaving_the_game
         */
        fun leave(player: Player, deserter: Boolean) {
            val npc = controller(player) ?: return
            val team = team(player)
            val tutorial = npc["stealing_creation_tutorial", false]
            if (team != null) {
                players(npc, team).remove(player)
            }
            // Items offered on the give screen go back to the inventory first so they are stored with the rest
            player.closeInterfaces()
            // Nobody escapes a fight by quitting: it's lost, and what they carried with it. That's an assumption, only the five minute ban is known
            if (team != null && !tutorial && (player.dead || (player.underAttack && !safe(player)))) {
                val killer = player.killer as? Player
                if (!player.dead || player["stealing_creation_falling", false]) {
                    player.creditKill(npc, killer)
                }
                player.drop(player.tile, killer, player.praying("protect_item"))
            }
            // Whatever the player carried appears in their team's base
            if (team != null && !tutorial && !npc["stealing_creation_ended", false]) {
                val items = player.inventory.items + player.equipment.items + player.beastOfBurden.items
                for (item in items) {
                    if (item.isNotEmpty() && !item.id.startsWith("cape_stealing_creation")) {
                        BaseTables.store(player, item.id, item.amount)
                    }
                }
                player.beastOfBurden.clear()
            }
            reset(player)
            player.tele(Areas["stealing_creation_portal"].random())
            if (tutorial) {
                // Nobody is scored or rewarded for the training game, it's only cleared away
                npc["stealing_creation_ended"] = true
                BaseTables.clear(npc)
                NPCs.remove(npc.get<NPC>("stealing_creation_tutorial_enemy"))
                NPCs.remove(npc)
                return
            }
            if (deserter) {
                player.start("stealing_creation_deserter", TimeUnit.MINUTES.toSeconds(DESERTER_MINUTES).toInt(), epochSeconds())
                player.message("You have quit this game of Stealing Creation.")
                player.message("You left the game before it ended. You lose all of your points.")
                player.message("YOUR TOTAL SCORE: 0 points.")
                player.message("You earn: 0 reward points.")
            }
            if (npc["stealing_creation_ended", false]) {
                return
            }
            if (players(npc, "blue").isEmpty() || players(npc, "red").isEmpty()) {
                endGame(npc)
            }
        }

        /**
         * Scores the death for the [killer], whoever did the most damage
         */
        private fun Player.creditKill(npc: NPC, killer: Player?) {
            clear("stealing_creation_falling")
            inc("stealing_creation_deaths")
            if (killer != null && controller(killer) == npc) {
                val kills = killer.inc("stealing_creation_kills")
                killer.message("You killed $name!")
                killer.message("Kills: $kills")
                message("${killer.name} killed you!")
            }
        }

        private fun Player.drop(tile: Tile, killer: Player?, protect: Boolean) {
            val items = (inventory.items + equipment.items).filter { it.isNotEmpty() && !it.id.startsWith("cape_stealing_creation") }
            val kept = if (protect) items.maxByOrNull { it.def.cost } else null
            val keptIndex = items.indexOf(kept)
            for ((index, item) in items.withIndex()) {
                // Admins can spawn items, so nothing they carry is ever dropped for others
                if (isAdmin()) {
                    continue
                }
                // Only one of a stack is protected
                val amount = if (index == keptIndex) item.amount - 1 else item.amount
                if (amount > 0) {
                    FloorItems.add(tile, item.id, amount, revealTicks = REVEAL_TICKS, disappearTicks = DISAPPEAR_TICKS, owner = killer ?: this)
                }
            }
            val cape = equipment[EquipSlot.Cape.index]
            inventory.clear()
            equipment.clear()
            if (cape.isNotEmpty()) {
                equipment.transaction { set(EquipSlot.Cape.index, cape) }
            }
            if (kept != null) {
                inventory.add(kept.id)
            }
        }

        private fun reset(player: Player) {
            // Closing the give screen returns its items, so it has to happen before the inventory is emptied
            player.closeInterfaces()
            // Anything which didn't fit back into a full inventory mustn't turn up in a trade outside the game
            player.offer.clear()
            if (player.follower != null) {
                player.dismissFamiliar()
            }
            // Dismissing only forgets these a tick later, too late for somebody logging out, who'd have it back when they return
            player["familiar_details_minutes_remaining"] = 0
            player["familiar_details_seconds_remaining"] = 0
            player.get<Death.OnDeath>("stealing_creation_death")?.teleport = Areas["stealing_creation_portal"].random()
            player.clear("stealing_creation_death")
            player.clear("stealing_creation_falling")
            player.appearance.hidden = false
            player.flagAppearance()
            player.attackers.clear()
            player.damageDealers.clear()
            player.visuals.hits.clear()
            player.clearHinted()
            player.inventory.clear()
            player.equipment.clear()
            player.levels.clear()
            player.clear("stealing_creation_controller")
            player.clear("stealing_creation_team")
            player.clear("minigame_format")
            player.clear("in_multi_combat")
            player.clear("in_pvp")
            player.clear("stealing_creation_fog")
            player.stop("walk_only")
            player.clear("no_summoning_message")
            player.options.remove("Attack")
            player.options.remove("Give-to")
            player.options.remove("Pickpocket")
            player.options.set(4, "Trade with")
            // Taken away in the clan area
            player.options.set(7, "Req Assist")
            player.close("stealing_creation_overlay")
            player.close("stealing_creation_tutorial")
            player.close("stealing_creation_kiln")
            player.clear("stealing_creation_tutorial")
        }

        /**
         * Scores both teams, rewards everyone still playing and sends them back to the camp
         * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Scoring
         */
        fun endGame(npc: NPC) {
            if (npc["stealing_creation_ended", false]) {
                return
            }
            npc["stealing_creation_ended"] = true
            npc.softTimers.stop("stealing_creation_game")
            val blue = players(npc, "blue").toList()
            val red = players(npc, "red").toList()
            val blueTotal = teamScore(npc, "blue")
            val redTotal = teamScore(npc, "red")
            val winner = when {
                blueTotal > redTotal -> "blue"
                redTotal > blueTotal -> "red"
                else -> "none"
            }
            val everyone = blue + red
            val teams = everyone.associateWith { if (it in blue) "blue" else "red" }
            val totals = everyone.associateWith { total(it, teams[it] == winner) }
            for (player in everyone) {
                val team = teams.getValue(player)
                val total = totals.getValue(player)
                showScores(player, team, winner, total, blueTotal, redTotal)
                showAwards(player, teams, totals)
                reset(player)
                player.tele(Areas["stealing_creation_portal"].random())
                val points = rewardPoints(total)
                player.inc("stealing_creation_reward_points", points)
                player.message("Team 1's score (blue team): $blueTotal - Team 2's score (red team): $redTotal")
                when (winner) {
                    team -> player.message("Your team, Team ${if (team == "blue") 1 else 2}, is victorious! You gain a 10% bonus to your score!")
                    "none" -> player.message("The game was a draw.") // TODO proper message
                    else -> player.message("Your team, Team ${if (team == "blue") 1 else 2}, is defeated! Team ${if (team == "blue") 2 else 1} is victorious!")
                }
                player.message("YOUR TOTAL SCORE: $total points.")
                player.message("You earn: $points reward points.")
                player.open("stealing_creation_victory")
            }
            players(npc, "blue").clear()
            players(npc, "red").clear()
            val redMystic: NPC? = npc["stealing_creation_red_mystic"]
            NPCs.remove(redMystic)
            BaseTables.clear(npc)
            NPCs.remove(npc)
        }

        private fun total(player: Player, won: Boolean): Int {
            val score = score(player)
            return if (won) (score * WIN_BONUS).toInt() else score
        }

        fun rewardPoints(total: Int): Int {
            if (total < rewardBrackets.first()) {
                // Taking more from the base than was handed in can't cost points already earned
                return total.coerceAtLeast(0) / 1000
            }
            return 19 + rewardBrackets.count { total >= it }
        }

        private fun showScores(player: Player, team: String, winner: String, total: Int, blueTotal: Int, redTotal: Int) {
            player["stealing_creation_score_team"] = if (team == "blue") 1 else 2
            player["stealing_creation_score_winner"] = when (winner) {
                "blue" -> 1
                "red" -> 2
                else -> 0
            }
            player["stealing_creation_score_gathered"] = player["stealing_creation_gathered", 0]
            player["stealing_creation_score_processed"] = player["stealing_creation_processed", 0]
            player["stealing_creation_score_deposited"] = depositScore(player)
            player["stealing_creation_score_damage"] = player["stealing_creation_damage", 0]
            player["stealing_creation_score_kills"] = player["stealing_creation_kills", 0]
            player["stealing_creation_score_deaths"] = player["stealing_creation_deaths", 0]
            player["stealing_creation_score_total"] = total
            player["stealing_creation_score_blue_total"] = blueTotal
            player["stealing_creation_score_red_total"] = redTotal
        }

        /**
         * Shows who did the most of each activity across both teams
         */
        private fun showAwards(player: Player, teams: Map<Player, String>, totals: Map<Player, Int>) {
            val everyone = teams.keys
            val awards = listOf<Pair<String, (Player) -> Int>>(
                "processed" to { it["stealing_creation_processed", 0] },
                "gathered" to { it["stealing_creation_gathered", 0] },
                "kills" to { it["stealing_creation_kills", 0] },
                "deaths" to { it["stealing_creation_deaths", 0] },
                "damage" to { it["stealing_creation_damage", 0] },
                "deposited" to { depositScore(it) },
                "best" to { totals.getValue(it) },
            )
            for ((award, value) in awards) {
                val best = everyone.maxByOrNull(value) ?: continue
                setAward(player, award, best, teams.getValue(best), value(best))
            }
            val worst = everyone.minByOrNull { totals.getValue(it) } ?: return
            setAward(player, "worst", worst, teams.getValue(worst), totals.getValue(worst))
        }

        private fun setAward(player: Player, award: String, winner: Player, team: String, value: Int) {
            player["stealing_creation_award_${award}_name"] = winner.name
            player["stealing_creation_award_${award}_team"] = if (team == "blue") 1 else 2
            player["stealing_creation_award_${award}_score"] = value
        }
    }
}
