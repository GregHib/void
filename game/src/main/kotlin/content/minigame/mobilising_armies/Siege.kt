package content.minigame.mobilising_armies

import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * Siege: four armies around a castle, the first to break through a castle wall wins. Squads can batter a wall
 * themselves while the mages on the turrets strike at them, or fetch the four catapult parts lying by the shipwrecks to
 * their command tent and then keep the catapult that appears there loaded with rocks: it fires at the castle with every
 * fourth rock. Enemy catapults can be attacked.
 *
 * The controller holds, per side of the castle (north, east, south, west) the wall's life points; per team colour the
 * parts delivered, rocks loaded, the catapult and its life points; and the team that broke in.
 * A squad's "mobilising_armies_object" is the wall, pile or catapult it was sent to and "mobilising_armies_carrying"
 * what it is hauling back. The numbers are in the mobilising_armies_siege table.
 */
internal object Siege : Scenario {

    override val objectiveReason = "One of your units broke into the castle."

    private val sides = listOf("north", "east", "south", "west")

    override fun setup(game: NPC) {
        val walls = mutableListOf<GameObject>()
        val turrets = mutableListOf<GameObject>()
        val piles = mutableListOf<GameObject>()
        for (x in 0 until 64) {
            for (y in 0 until 64) {
                val obj = GameObjects.getLayer(game.tile.add(x, y), ObjectLayer.GROUND) ?: continue
                when {
                    obj.id.startsWith("mobilising_armies_castle_wall") -> walls.add(obj)
                    obj.id.startsWith("mobilising_armies_castle_turret") -> turrets.add(obj)
                    obj.id.startsWith("mobilising_armies_pile_of_") -> piles.add(obj)
                }
            }
        }
        game["mobilising_armies_walls"] = walls
        game["mobilising_armies_turrets"] = turrets
        game["mobilising_armies_piles"] = piles
        for (side in sides) {
            game["mobilising_armies_wall_$side"] = amount("wall_life")
        }
    }

    override fun command(player: Player, squad: NPC, target: GameObject, command: String): Boolean {
        val game = player.game() ?: return false
        val attack = command == "Attack" || command == "button4"
        val collect = command == "Collect" || command == "button5"
        return when {
            attack && target.id.startsWith("mobilising_armies_castle_wall") -> {
                attackWall(squad, target)
                squad.say(Tables.stringList("mobilising_armies_shouts.wall_order.lines").random(random))
                true
            }
            attack && target.id == "mobilising_armies_catapult" -> {
                val owner = owner(game, target) ?: return false
                if (owner == squad["mobilising_armies_team", ""]) {
                    player.battleMessage("Game: You can't attack your own catapult.")
                    return false
                }
                attackCatapult(squad, target)
                squad.say(Tables.stringList("mobilising_armies_shouts.attack.lines").random(random))
                true
            }
            collect && target.id.startsWith("mobilising_armies_pile_of_") -> {
                if (!collect(game, squad, target)) {
                    return false
                }
                squad.say(Tables.stringList("mobilising_armies_shouts.collect.lines").random(random))
                true
            }
            else -> false
        }
    }

    /**
     * Sends [squad] to batter [wall]
     */
    fun attackWall(squad: NPC, wall: GameObject) {
        squad.clear("mobilising_armies_target")
        squad.clear("mobilising_armies_carrying")
        squad["mobilising_armies_object"] = wall
        // The Squad Commands tab shows values 3 and 4 as "Attacking wall" (clientscript 2628)
        Squads.order(squad, "wall", 3)
        approach(squad, wall)
    }

    /**
     * Sends [squad] to fetch a catapult part or a rock from [pile] back to its command tent
     * @return false when the team already has that part
     */
    fun collect(game: NPC, squad: NPC, pile: GameObject): Boolean {
        val kind = pile.id.removePrefix("mobilising_armies_pile_of_")
        val colour: String = squad["mobilising_armies_team", ""]
        if (kind != "rocks" && game["mobilising_armies_part_${kind}_$colour", false]) {
            return false
        }
        squad.clear("mobilising_armies_target")
        squad.clear("mobilising_armies_carrying")
        squad["mobilising_armies_object"] = pile
        // 13-15 are "Collecting parts", 16-18 "Collecting Rocks"
        Squads.order(squad, "collect", if (kind == "rocks") 16 else 13)
        approach(squad, pile)
        return true
    }

    override fun tick(game: NPC, ticks: Int) {
        for (squad in Squads.squads(game)) {
            val order = squad["mobilising_armies_order", "idle"]
            if (order != "wall" && order != "collect" && order != "catapult") {
                continue
            }
            val target: GameObject? = squad["mobilising_armies_object"]
            when {
                target == null -> Squads.stop(squad)
                order == "catapult" && owner(game, target) == null -> Squads.stop(squad)
                squad.contains("mobilising_armies_carrying") -> haul(game, squad)
                gap(squad, target) == 0 || ((squad.mode == EmptyMode || squad.steps.blocked) && gap(squad, target) <= REACH) -> when (order) {
                    "collect" -> pickUp(game, squad, target)
                    else -> {
                        if (squad.mode != EmptyMode) {
                            squad.steps.clear()
                            squad.mode = EmptyMode
                        }
                        val mode = if (order == "wall") 4 else 20
                        if (squad["mobilising_armies_mode", 0] != mode) {
                            Squads.order(squad, order, mode)
                        }
                    }
                }
                squad.mode == EmptyMode -> approach(squad, target)
            }
        }
    }

    override fun round(game: NPC) {
        val ticks = game["mobilising_armies_ticks", 0]
        for (squad in Squads.squads(game)) {
            val target: GameObject = squad["mobilising_armies_object"] ?: continue
            val colour: String = squad["mobilising_armies_team", ""]
            when (squad["mobilising_armies_mode", 0]) {
                4 -> {
                    squad.say(Tables.stringList("mobilising_armies_shouts.wall.lines").random(random))
                    squad.anim("mobilising_armies_squad_attack_${race(squad)}")
                    damageWall(game, side(game, target.tile), strength(squad), colour)
                }
                20 -> {
                    squad.anim("mobilising_armies_squad_attack_${race(squad)}")
                    damageCatapult(game, owner(game, target) ?: continue, strength(squad))
                }
            }
        }
        for (colour in MobilisingArmiesGame.playing(game)) {
            val due = game["mobilising_armies_catapult_due_$colour", 0]
            if (due in 1..ticks) {
                game.clear("mobilising_armies_catapult_due_$colour")
                build(game, colour)
            } else if (game["mobilising_armies_rocks_$colour", 0] >= amount("rocks")) {
                fire(game, colour)
            }
        }
        mages(game)
    }

    override fun objective(game: NPC): String? = game["mobilising_armies_breach"]

    override fun hud(player: Player, game: NPC) {
        val colour: String = player["mobilising_armies_team", "none"]
        // The overlay draws the four part icons, then the four rock icons, from these (clientscript 2610)
        player["mobilising_armies_siege_wheels"] = game["mobilising_armies_part_wheels_$colour", false]
        player["mobilising_armies_siege_metal_limbs"] = game["mobilising_armies_part_metal_$colour", false]
        player["mobilising_armies_siege_logs"] = game["mobilising_armies_part_wood_$colour", false]
        player["mobilising_armies_siege_rope"] = game["mobilising_armies_part_ropes_$colour", false]
        // The row starts hidden and is only drawn when one of its values changes; the rocks aren't shown while parts
        // are missing, so until then their count marks the row as shown
        val built = parts().all { game["mobilising_armies_part_${it}_$colour", false] }
        if (!built && player["mobilising_armies_siege_rocks", 0] != 1) {
            player.interfaces.sendVisibility("mobilising_armies_status_overlay", "component_21", true)
        }
        player["mobilising_armies_siege_rocks"] = if (built) game["mobilising_armies_rocks_$colour", 0] else 1
    }

    /**
     * Orders for a squad of a team nobody commands: the first two build and load the catapult, the next four batter
     * the wall nearest their tent and the rest are left to fight
     */
    override fun opponent(game: NPC, colour: String, squad: NPC): Boolean {
        val slot = squad["mobilising_armies_slot", 0]
        val piles: List<GameObject> = game["mobilising_armies_piles", emptyList()]
        if (slot <= HAULERS) {
            val missing = parts().filter { !game["mobilising_armies_part_${it}_$colour", false] }
            val kind = when {
                missing.isEmpty() -> "rocks"
                slot == 1 -> missing.first()
                else -> missing.last()
            }
            val pile = piles.filter { it.id == "mobilising_armies_pile_of_$kind" }.minByOrNull { it.tile.distanceTo(squad.tile) } ?: return false
            return collect(game, squad, pile)
        }
        if (slot <= HAULERS + BATTERERS) {
            val side = side(game, tent(game, colour))
            val walls: List<GameObject> = game["mobilising_armies_walls", emptyList()]
            val wall = walls.filter { side(game, it.tile) == side }.minByOrNull { it.tile.distanceTo(squad.tile) } ?: return false
            attackWall(squad, wall)
            return true
        }
        return false
    }

    private fun attackCatapult(squad: NPC, catapult: GameObject) {
        squad.clear("mobilising_armies_target")
        squad.clear("mobilising_armies_carrying")
        squad["mobilising_armies_object"] = catapult
        // 19 and 20 are "Attacking catapult"
        Squads.order(squad, "catapult", 19)
        approach(squad, catapult)
    }

    /**
     * Footage, 2009: picking up takes no time, the squad turns straight back for its tent
     */
    private fun pickUp(game: NPC, squad: NPC, pile: GameObject) {
        val kind = pile.id.removePrefix("mobilising_armies_pile_of_")
        squad["mobilising_armies_carrying"] = kind
        Squads.order(squad, "collect", if (kind == "rocks") 18 else 15)
        squad.walkTo(delivery(game, squad["mobilising_armies_team", ""]))
        squad.say(Tables.stringList("mobilising_armies_shouts.haul.lines").random(random))
        MobilisingArmiesGame.commander(game, squad["mobilising_armies_team", ""])?.battleMessage("${Squads.name(squad)} picked up some ${Rows.get("mobilising_armies_siege_parts.$kind").string("name")}.")
    }

    private fun haul(game: NPC, squad: NPC) {
        val colour: String = squad["mobilising_armies_team", ""]
        val delivery = delivery(game, colour)
        if (squad.tile.distanceTo(delivery) > amount("deliver_range")) {
            if (squad.mode == EmptyMode) {
                squad.walkTo(delivery)
            }
            return
        }
        val kind: String = squad.remove("mobilising_armies_carrying") ?: return
        val pile: GameObject? = squad["mobilising_armies_object"]
        val commander = MobilisingArmiesGame.commander(game, colour)
        if (kind != "rocks") {
            Squads.stop(squad)
            if (game["mobilising_armies_part_${kind}_$colour", false]) {
                return
            }
            game["mobilising_armies_part_${kind}_$colour"] = true
            if (parts().all { game["mobilising_armies_part_${it}_$colour", false] }) {
                game["mobilising_armies_catapult_due_$colour"] = game["mobilising_armies_ticks", 0] + amount("build_ticks")
                commander?.battleMessage("The last catapult piece was delivered. Load the catapult with ${amount("rocks")} rocks for it to fire.")
            } else {
                commander?.battleMessage(Rows.get("mobilising_armies_siege_parts.$kind").string("delivered"))
            }
        } else if (!game.contains("mobilising_armies_catapult_$colour")) {
            Squads.stop(squad)
            commander?.battleMessage("${Squads.name(squad)} delivered rocks but the catapult is not complete.")
        } else {
            val rocks = (game["mobilising_armies_rocks_$colour", 0] + 1).coerceAtMost(amount("rocks"))
            game["mobilising_armies_rocks_$colour"] = rocks
            if (rocks < amount("rocks")) {
                // Footage, 2009: "1 more rocks"
                commander?.battleMessage("You need to load ${amount("rocks") - rocks} more rocks before the catapult will fire.")
            }
            // TODO estimate: a squad keeps fetching rocks until it is told otherwise, footage shows ten squads keeping a catapult firing for five minutes
            if (pile == null || !collect(game, squad, pile)) {
                Squads.stop(squad)
            }
        }
        if (commander != null) {
            hud(commander, game)
        }
    }

    /**
     * Footage, 2009: the catapult appears by the command tent about 3 seconds after its last part arrives
     */
    private fun build(game: NPC, colour: String) {
        val tent = tent(game, colour)
        val facing = facing(game, tent)
        val right = right(facing)
        // TODO estimate: where by the tent the catapult stands
        val tile = tent.add(facing.delta.x * 3 + right.delta.x * 4 - 1, facing.delta.y * 3 + right.delta.y * 4 - 1)
        // TODO estimate: which way the model faces unrotated
        val rotation = sides.indexOf(side(game, tent))
        game["mobilising_armies_catapult_$colour"] = GameObjects.add("mobilising_armies_catapult", tile, ObjectShape.CENTRE_PIECE_STRAIGHT, rotation)
        game["mobilising_armies_catapult_life_$colour"] = amount("catapult_life")
    }

    /**
     * Footage, 2009: the arm swings with every fourth rock, nothing is said
     */
    private fun fire(game: NPC, colour: String) {
        val catapult: GameObject = game["mobilising_armies_catapult_$colour"] ?: return
        game["mobilising_armies_rocks_$colour"] = 0
        val side = side(game, tent(game, colour))
        val walls: List<GameObject> = game["mobilising_armies_walls", emptyList()]
        val wall = walls.filter { side(game, it.tile) == side }.minByOrNull { it.tile.distanceTo(catapult.tile) }
        catapult.anim("mobilising_armies_catapult_fire")
        if (wall != null) {
            catapult.tile.add(1, 1).shoot("mobilising_armies_catapult_rock", wall.tile, flightTime = IMPACT_DELAY)
            areaGfx("mobilising_armies_catapult_impact_$side", wall.tile, delay = IMPACT_DELAY)
        }
        damageWall(game, side, amount("catapult_damage"), colour)
        val commander = MobilisingArmiesGame.commander(game, colour) ?: return
        hud(commander, game)
    }

    /**
     * Takes [damage] off the castle wall on [side], crumbling it bit by bit until [colour]'s army breaks in.
     * Footage, 2009-2010: a wall under attack shows no life bar and no hits.
     */
    private fun damageWall(game: NPC, side: String, damage: Int, colour: String) {
        if (game.contains("mobilising_armies_breach")) {
            return
        }
        val max = amount("wall_life")
        val before = game["mobilising_armies_wall_$side", max]
        val life = (before - damage).coerceAtLeast(0)
        game["mobilising_armies_wall_$side"] = life
        val stage = stage(life, max)
        if (stage != stage(before, max)) {
            val walls: MutableList<GameObject> = game["mobilising_armies_walls"] ?: return
            for ((index, wall) in walls.withIndex()) {
                val id = "${base(wall.id)}_stage_$stage"
                if (side(game, wall.tile) == side && ObjectDefinitions.contains(id)) {
                    walls[index] = wall.replace(id)
                }
            }
        }
        if (life == 0) {
            game["mobilising_armies_breach"] = colour
        }
    }

    private fun damageCatapult(game: NPC, colour: String, damage: Int) {
        val catapult: GameObject = game["mobilising_armies_catapult_$colour"] ?: return
        val life = game["mobilising_armies_catapult_life_$colour", 0] - damage
        game["mobilising_armies_catapult_life_$colour"] = life
        if (life > 0) {
            return
        }
        // Destroyed: it has to be built again from all four parts
        GameObjects.remove(catapult)
        game.clear("mobilising_armies_catapult_$colour")
        game.clear("mobilising_armies_rocks_$colour")
        for (part in parts()) {
            game.clear("mobilising_armies_part_${part}_$colour")
        }
        val commander = MobilisingArmiesGame.commander(game, colour) ?: return
        commander.battleMessage("Your catapult has been destroyed.") // TODO proper message
        hud(commander, game)
    }

    /**
     * Footage, 2010: every round each stack of squads near the castle is struck once from a turret
     */
    private fun mages(game: NPC) {
        val turrets: List<GameObject> = game["mobilising_armies_turrets", emptyList()]
        val region = Region(Rows.get("mobilising_armies_scenarios.siege").int("region")).tile
        val castle = game.tile.add(amount("castle_x") - region.x, amount("castle_y") - region.y)
        val range = amount("mage_range")
        for ((tile, stack) in Squads.squads(game).groupBy { it.tile }) {
            // Tiles between the squad's two-by-two and the castle
            val x = maxOf(castle.x - (tile.x + 1), tile.x - (castle.x + amount("castle_width") - 1), 0)
            val y = maxOf(castle.y - (tile.y + 1), tile.y - (castle.y + amount("castle_height") - 1), 0)
            if (maxOf(x, y) > range) {
                continue
            }
            val squad = stack.random(random)
            val turret = turrets.minByOrNull { it.tile.distanceTo(tile) }
            if (turret != null) {
                turret.anim("mobilising_armies_turret_fire")
                turret.tile.shoot("mobilising_armies_turret_bolt", squad, flightTime = BOLT_TIME)
            }
            SquadCombat.hit(game, squad, random.nextInt(amount("mage_min"), amount("mage_max") + 1), "castle", "mage")
        }
    }

    /**
     * Squads walk straight at what they are sent to and stop where it, or something else, is in their way
     */
    private fun approach(squad: NPC, target: GameObject) {
        squad.walkTo(target.nearestTo(squad.tile))
    }

    /**
     * Tiles between [squad] and [target], none when they touch
     */
    private fun gap(squad: NPC, target: GameObject): Int {
        val x = maxOf(target.tile.x - (squad.tile.x + squad.size - 1), squad.tile.x - (target.tile.x + target.width - 1)) - 1
        val y = maxOf(target.tile.y - (squad.tile.y + squad.size - 1), squad.tile.y - (target.tile.y + target.height - 1)) - 1
        return maxOf(x, y, 0)
    }

    /**
     * How far gone a wall with [life] left is: 0 whole, 4 broken through
     */
    private fun stage(life: Int, max: Int) = STAGES - (life * STAGES + max - 1) / max

    private fun base(id: String) = id.substringBefore("_stage_")

    /**
     * The side of the castle [tile] is on or faces
     */
    private fun side(game: NPC, tile: Tile): String {
        val region = Region(Rows.get("mobilising_armies_scenarios.siege").int("region")).tile
        // Doubled to measure from the castle's middle, which lies between tiles
        val x = (tile.x - game.tile.x + region.x) * 2 - (amount("castle_x") * 2 + amount("castle_width") - 1)
        val y = (tile.y - game.tile.y + region.y) * 2 - (amount("castle_y") * 2 + amount("castle_height") - 1)
        return when {
            abs(x) > abs(y) -> if (x > 0) "east" else "west"
            else -> if (y > 0) "north" else "south"
        }
    }

    private fun tent(game: NPC, colour: String): Tile {
        val row = Rows.get("mobilising_armies_scenarios.siege")
        return game.tile.add(row.tileList("tents")[row.stringList("teams").indexOf(colour)].delta(Region(row.int("region")).tile))
    }

    private fun facing(game: NPC, tent: Tile): Direction = when (side(game, tent)) {
        "north" -> Direction.SOUTH
        "east" -> Direction.WEST
        "south" -> Direction.NORTH
        else -> Direction.EAST
    }

    private fun right(facing: Direction) = when (facing) {
        Direction.NORTH -> Direction.EAST
        Direction.EAST -> Direction.SOUTH
        Direction.SOUTH -> Direction.WEST
        else -> Direction.NORTH
    }

    /**
     * Where squads bring what they collect
     * TODO estimate: footage only shows parts being delivered "at the starting area"
     */
    private fun delivery(game: NPC, colour: String): Tile {
        val tent = tent(game, colour)
        val facing = facing(game, tent)
        return tent.add(facing.delta.x * DELIVERY, facing.delta.y * DELIVERY)
    }

    /**
     * Colour of the team [catapult] belongs to
     */
    private fun owner(game: NPC, catapult: GameObject): String? = game["mobilising_armies_teams", emptyList<String>()].firstOrNull { game.get<GameObject>("mobilising_armies_catapult_$it") == catapult }

    private fun parts() = Tables.get("mobilising_armies_siege_parts").rows().map { it.rowId }.filter { it != "rocks" }

    /**
     * TODO estimate: a squad batters walls and catapults as hard as it strikes other squads, without the bonuses
     */
    private fun strength(squad: NPC): Int {
        val combat = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("combat") + squad["mobilising_armies_combat_change", 0]
        return (combat * random.nextInt(Tables.int("mobilising_armies_battle.damage_min.amount"), Tables.int("mobilising_armies_battle.damage_max.amount") + 1) / 100).coerceAtLeast(0)
    }

    private fun race(squad: NPC) = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")

    private fun amount(row: String) = Tables.int("mobilising_armies_siege.$row.amount")

    private const val STAGES = 4
    private const val HAULERS = 2
    private const val BATTERERS = 4
    private const val DELIVERY = 4

    // A squad that can't get nearer than a tile short of a wall, pile or catapult is close enough
    private const val REACH = 1

    // Client cycles the rock is in the air
    private const val IMPACT_DELAY = 90
    private const val BOLT_TIME = 40
}
