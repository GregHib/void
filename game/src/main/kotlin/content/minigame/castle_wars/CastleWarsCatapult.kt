package content.minigame.castle_wars

import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.quest.questCompleted
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class CastleWarsCatapult : Script {

    /**
     * A flare [team] have lit in a [square] of the map to signal to their catapult operators
     */
    private data class Flare(val team: String, val square: Square, val expires: Int)

    /**
     * A square on the catapult's map, [x] 1-8 from west to east and [y] 1-8 from north to south
     */
    private data class Square(val x: Int, val y: Int) {
        /**
         * South west tile of the 8x8 area covered by the square
         */
        val tile: Tile
            get() = Tile(ARENA_X + (x - 1) * SQUARE_SIZE, ARENA_Y + (GRID_SIZE - y) * SQUARE_SIZE)

        val centre: Tile
            get() = tile.add(SQUARE_SIZE / 2, SQUARE_SIZE / 2)
    }

    private val flares = mutableListOf<Flare>()

    init {
        for (team in listOf("saradomin", "zamorak")) {
            objectOperate("Operate", "castle_wars_catapult_$team") { (target) ->
                if (!inventory.contains("rock_castle_wars")) {
                    message("You need a rock to launch from the catapult!")
                    return@objectOperate
                }
                if (capeTeam() != team) {
                    message("You can't use the other team's catapult!")
                    return@objectOperate
                }
                set("castle_wars_catapult", target)
                open("castle_wars_catapult_controls")
            }
        }

        for (team in listOf("saradomin", "zamorak")) {
            objectOperate("Repair", "castle_wars_catapult_${team}_broken") { (target) ->
                if (!inventory.contains("toolkit_castle_wars")) {
                    message("You need a toolkit to repair the catapult.")
                    return@objectOperate
                }
                repair(target, team)
            }

            itemOnObjectOperate("toolkit_castle_wars", "castle_wars_catapult_${team}_broken") { (target) ->
                repair(target, team)
            }
        }

        interfaceOpened("castle_wars_catapult_controls") {
            // TODO anim?
            setupControls()
            walkTrigger {
                close("castle_wars_catapult_controls")
            }
        }

        combatDamage {
            if (hasOpen("castle_wars_catapult_controls")) {
                close("castle_wars_catapult_controls")
            }
        }

        interfaceClosed("castle_wars_catapult_controls") {
            clearCamera()
            clear("castle_wars_catapult")
        }

        interfaceOption("Close", "castle_wars_catapult_controls:close") {
            close("castle_wars_catapult_controls")
        }

        interfaceOption(id = "castle_wars_catapult_controls:view_*") {
            changeView(it.component.substringAfterLast("_").toInt())
        }

        interfaceOption("Select", "castle_wars_catapult_controls:target_*") {
            val (x, y) = it.component.removePrefix("target_").split("_").map(String::toInt)
            val team = capeTeam() ?: return@interfaceOption
            if (!reachable(team, Square(x, y))) {
                return@interfaceOption
            }
            set("catapult_x", x)
            set("catapult_y", y)
        }

        interfaceOption("Fire", "castle_wars_catapult_controls:fire") {
            fire()
        }

        itemOption("Ignite", "flare") {
            val team = capeTeam() ?: return@itemOption
            if (inventory.remove("flare")) {
                anim("castle_wars_player_place_flare")
                areaGfx("${team}_flare", tile, delay = 30)
                signal(team, tile)
            }
        }

        for (team in listOf("saradomin", "zamorak")) {
            itemOnObjectOperate("tinderbox", "castle_wars_catapult_$team") { (target) ->
                val playerTeam = capeTeam()
                if (playerTeam == null) {
                    message("You can only burn a catapult during a game of Castle Wars.")
                    return@itemOnObjectOperate
                }
                if (playerTeam == team) {
                    message("You don't want to damage your own catapult!") // TODO proper message
                    return@itemOnObjectOperate
                }
                val burning = target.replace("castle_wars_catapult_${team}_burning")
                World.queue("castle_wars_catapult_burn_${target.tile.id}", BURN_TICKS) {
                    // Skipped if the game ended and the catapult was reset in the meantime
                    if (GameObjects.contains(burning)) {
                        burning.replace("castle_wars_catapult_${team}_broken")
                        CastleWars.updateStatus("castle_wars_${team}_catapult_destroyed", true)
                    }
                }
            }

            for (id in listOf("castle_wars_catapult_$team", "castle_wars_catapult_${team}_burning")) {
                itemOnObjectOperate("explosive_potion", id) { (target) ->
                    val playerTeam = capeTeam()
                    if (playerTeam == null) {
                        message("You can only destroy a catapult during a game of Castle Wars.")
                        return@itemOnObjectOperate
                    }
                    if (playerTeam == team) {
                        message("You don't want to damage your own catapult!")
                        return@itemOnObjectOperate
                    }
                    if (inventory.remove("explosive_potion")) {
                        areaGfx("fire_wave_impact", target.tile, height = 90)
                        target.replace("castle_wars_catapult_${team}_broken")
                        CastleWars.updateStatus("castle_wars_${team}_catapult_destroyed", true)
                    }
                }
            }

            itemOnObjectOperate("bucket_of_water", "castle_wars_catapult_${team}_burning") { (target) ->
                if (inventory.replace("bucket_of_water", "bucket")) {
                    target.replace("castle_wars_catapult_$team")
                    message("You put out the fire!")
                }
            }
        }
    }

    private fun Player.repair(target: GameObject, team: String) {
        if (capeTeam() != team) {
            message("You don't want to repair your opponents' catapult.")
            return
        }
        // TODO anim
        target.replace("castle_wars_catapult_$team")
        CastleWars.updateStatus("castle_wars_${team}_catapult_destroyed", false)
        message("You repair the catapult.") // TODO proper message
    }

    private fun Player.setupControls() {
        val team = capeTeam() ?: return
        interfaces.sendVisibility("castle_wars_catapult_controls", "here_saradomin", team == "saradomin")
        interfaces.sendVisibility("castle_wars_catapult_controls", "here_zamorak", team == "zamorak")
        for (square in squares) {
            interfaces.sendVisibility("castle_wars_catapult_controls", "square_${square.x}_${square.y}", reachable(team, square))
        }
        if (!reachable(team, Square(get("catapult_x", 0), get("catapult_y", 0)))) {
            clear("catapult_x")
            clear("catapult_y")
        }
        // Unchanged values don't trigger the client to redraw the selection
        sendScript("castle_wars_catapult_grid_refresh")
        showFlares(team)
        updateAmmo()
        // The client changes these itself so they have to be sent even if unchanged
        set("castle_wars_catapult_view", 1)
        variables.send("castle_wars_catapult_view")
        set("castle_wars_catapult_firing", reloading())
        variables.send("castle_wars_catapult_firing")
    }

    private fun Player.updateAmmo() {
        interfaces.sendText("castle_wars_catapult_controls", "ammo", "Ammo: ${inventory.count("rock_castle_wars")}")
    }

    private fun Player.changeView(view: Int) {
        val team = capeTeam() ?: return
        if (reloading()) {
            return
        }
        set("castle_wars_catapult_view", view)
        // TODO the camera positions are guesses
        when (view) {
            1 -> clearCamera()
            2 -> {
                moveCamera(mirror(team, Tile(2422, 3078)), 1200)
                turnCamera(mirror(team, Tile(2404, 3100)), 200)
            }
            3 -> {
                moveCamera(mirror(team, Tile(2414, 3086)), 2400)
                turnCamera(mirror(team, Tile(2400, 3104)), 0)
            }
        }
    }

    private fun Player.reloading() = GameLoop.tick < get("castle_wars_catapult_landing", 0)

    private fun Player.fire() {
        val catapult: GameObject = get("castle_wars_catapult") ?: return
        val team = capeTeam() ?: return
        if (reloading()) {
            message("You need to wait for your last rock to land.") // TODO proper message
            return
        }
        val square = Square(get("catapult_x", 0), get("catapult_y", 0))
        if (!reachable(team, square)) {
            message("You need to pick where to aim first.") // TODO proper message
            resetFireButton()
            return
        }
        if (!inventory.remove("rock_castle_wars")) {
            message("You need a rock to launch from the catapult!")
            resetFireButton()
            return
        }
        updateAmmo()
        val flight = (catapult.tile.distanceTo(square.centre) / TILES_PER_TICK).coerceAtLeast(MINIMUM_FLIGHT_TICKS)
        set("castle_wars_catapult_landing", GameLoop.tick + flight)
        set("castle_wars_catapult_firing", true)
        message("The catapult fires and...")
        if (questCompleted("catapult_construction")) {
            set("artillery_strike_task", true)
        }
        catapult.anim("castle_wars_catapult_release")
        World.queue("castle_wars_catapult_ready_${catapult.tile.id}", RELEASE_TICKS) {
            catapult.anim("castle_wars_catapult_ready")
        }
        catapult.tile.shoot(
            id = "castle_wars_catapult_projectile",
            tile = square.centre,
            delay = LAUNCH_DELAY,
            flightTime = flight * CLIENT_CYCLES_PER_TICK - LAUNCH_DELAY,
            height = 100,
            endHeight = 0,
            curve = 50,
        )
        World.queue("castle_wars_catapult_rock_$index", flight) {
            land(team, square)
        }
    }

    /**
     * The client locks the view once fire is clicked, even if nothing was fired
     */
    private fun Player.resetFireButton() {
        set("castle_wars_catapult_firing", true)
        clear("castle_wars_catapult_firing")
    }

    private fun Player.land(team: String, square: Square) {
        clear("castle_wars_catapult_firing")
        areaGfx("castle_wars_catapult_impact", square.centre)
        val enemy = if (team == "saradomin") "zamorak" else "saradomin"
        // Rocks land slightly beyond the borders of the square
        val area = (-IMPACT_OVERLAP until SQUARE_SIZE + IMPACT_OVERLAP).flatMap { x ->
            (-IMPACT_OVERLAP until SQUARE_SIZE + IMPACT_OVERLAP).map { y -> square.tile.add(x, y) }
        }
        val barricades = area.flatMap { NPCs.at(it) }.filter { it.id.startsWith("castle_wars_barricade_$enemy") }
        for (barricade in barricades) {
            NPCs.remove(barricade)
        }
        val targets = area.flatMap { Players.at(it) }.filter {
            val side = CastleWars.playingTeam(it)
            side != null && !it.dead && !(side == team && (!friendlyFire || it.questCompleted("catapult_construction")))
        }
        val source = takeUnless { dead }
        val (protected, unprotected) = targets.partition { CastleWars.catapultImmune(it) }
        val hits = unprotected.map { target ->
            val maximum = target.levels.getMax(Skill.Constitution)
            val permille = if (questCompleted("catapult_construction")) BONUS_DAMAGE_PERMILLE else DAMAGE_PERMILLE
            val damage = (maximum * permille / 1000).coerceAtMost(target.levels.get(Skill.Constitution))
            val name = target.name
            target.directHit(damage, source = source ?: target)
            name to damage
        }
        // https://youtu.be/gvDzJzAOnH8?t=270
        if (barricades.isNotEmpty()) {
            message("It hit some enemy defences!")
        }
        for (target in protected) {
            message("It missed ${target.name} - their decorative armour protected them.")
        }
        if (barricades.isEmpty() && targets.isEmpty()) {
            message("It didn't hit anyone.")
        }
        val named = if (hits.size > NAMED_HITS) NAMED_HITS else hits.size
        for ((name, damage) in hits.take(named)) {
            message("It hit $name for $damage damage!")
        }
        val others = hits.drop(named)
        if (others.isNotEmpty()) {
            message("It hit ${others.size} ${"other".plural(others.size)}, totalling ${others.sumOf { it.second }} damage!")
        }
    }

    private fun Player.capeTeam(): String? = when (equipped(EquipSlot.Cape).id) {
        "saradomin_cloak_castle_wars" -> "saradomin"
        "zamorak_cloak_castle_wars" -> "zamorak"
        else -> null
    }

    private fun signal(team: String, tile: Tile) {
        if (tile.level != 0) {
            return
        }
        val x = Math.floorDiv(tile.x - ARENA_X, SQUARE_SIZE) + 1
        val y = GRID_SIZE - Math.floorDiv(tile.y - ARENA_Y, SQUARE_SIZE)
        if (x !in 1..GRID_SIZE || y !in 1..GRID_SIZE) {
            return
        }
        val flare = Flare(team, Square(x, y), GameLoop.tick + FLARE_TICKS)
        flares.add(flare)
        showOperators(team)
        World.queue("castle_wars_flare_${tile.id}_$team", FLARE_TICKS) {
            showOperators(team)
        }
    }

    private fun showOperators(team: String) {
        for (player in Players) {
            if (player.hasOpen("castle_wars_catapult_controls") && player.capeTeam() == team) {
                player.showFlares(team)
            }
        }
    }

    private fun Player.showFlares(team: String) {
        flares.removeIf { it.expires <= GameLoop.tick }
        val lit = flares.filter { it.team == team }.map { it.square }.toSet()
        for (square in squares) {
            if (reachable(team, square)) {
                sendScript("castle_wars_catapult_grid_set_colour", square.x, square.y, if (square in lit) FLARE_COLOUR else SQUARE_COLOUR)
            }
        }
    }

    private companion object {
        private val friendlyFire by Settings.bool("castleWars.catapultFriendlyFire", true)

        private const val ARENA_X = 2368
        private const val ARENA_Y = 3072
        private const val GRID_SIZE = 8
        private const val SQUARE_SIZE = 8
        private const val IMPACT_OVERLAP = 1

        private const val CLIENT_CYCLES_PER_TICK = 30
        private const val LAUNCH_DELAY = 60
        private const val RELEASE_TICKS = 4
        private const val TILES_PER_TICK = 3
        private const val MINIMUM_FLIGHT_TICKS = 4
        private const val FLARE_TICKS = 15
        private const val BURN_TICKS = 15

        private const val DAMAGE_PERMILLE = 125
        private const val BONUS_DAMAGE_PERMILLE = 225
        private const val NAMED_HITS = 2

        private const val SQUARE_COLOUR = 0xff3333
        private const val FLARE_COLOUR = 0xffff00

        private val squares = (1..GRID_SIZE).flatMap { y -> (1..GRID_SIZE).map { x -> Square(x, y) } }
            .filterNot { castle(it) }

        // The castles cover the north west and south east corners of the map
        private fun castle(square: Square) = (square.x <= 2 && square.y <= 2) || (square.x >= 7 && square.y >= 7)

        /**
         * A catapult can reach the 33 squares on its side of the river, which runs from the south-west to the
         * north-east, plus the middle island
         * https://runescape.wiki/w/Catapult_(Castle_Wars)
         */
        private fun reachable(team: String, square: Square): Boolean {
            if (square.x !in 1..GRID_SIZE || square.y !in 1..GRID_SIZE || castle(square)) {
                return false
            }
            val sum = square.x + square.y
            return if (team == "saradomin") {
                sum >= 9 || square == Square(4, 4)
            } else {
                sum <= 9 || square == Square(5, 5)
            }
        }

        /**
         * Rotates a tile on the saradomin side of the arena round to the zamorak side
         */
        private fun mirror(team: String, tile: Tile) = if (team == "saradomin") tile else Tile(4799 - tile.x, 6207 - tile.y)
    }
}
