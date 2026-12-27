package content.minigame.mobilising_armies

import content.entity.gfx.areaGfx
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The single-use special units of the Special Units tab: cannon, glider, chinchompa, distractor and barricade.
 * Each use takes one of the units the commander owns, the ones left over are kept for the next battle.
 * What a unit does later (a cannon firing, a fuse running out) waits in the controller's "mobilising_armies_effects"
 * for the battle's own timer, the numbers are in the mobilising_armies_special_units table.
 */
internal object SpecialUnits {

    private data class Effect(val unit: String, val tile: Tile, val colour: String, val due: Int, val direction: Direction = Direction.NONE, val target: Int = -1)

    private val cannons = mapOf("cannon_n" to Direction.NORTH, "cannon_e" to Direction.EAST, "cannon_s" to Direction.SOUTH, "cannon_w" to Direction.WEST)

    // The arrows on the four barricade buttons, each drawn beside a barricade that runs across it
    private val barricades = mapOf("barricade1" to Direction.WEST, "barricade2" to Direction.NORTH, "barricade3" to Direction.EAST, "barricade4" to Direction.SOUTH)

    /**
     * A Special Units button used on the ground
     */
    fun place(player: Player, component: String, tile: Tile) {
        val game = player.game() ?: return
        if (game["mobilising_armies_over", false]) {
            return
        }
        if (tile.region != game.tile.region) {
            // Footage, December 2018; the lines for the other units aren't recorded
            if (component in cannons) {
                player.battleMessage("Game: You can't deploy a cannon to that location.")
            }
            return
        }
        val colour: String = player["mobilising_armies_team", "none"]
        val ticks = game["mobilising_armies_ticks", 0]
        when (component) {
            in cannons -> {
                val direction = cannons.getValue(component)
                if (Squads.squads(game).any { covers(it, tile) }) {
                    // Footage, January 2011
                    player.battleMessage("Game: You can't deploy a cannon to the same location as a squad.")
                    return
                }
                if (!player.use("cannon")) {
                    return
                }
                areaGfx("mobilising_armies_cannon_${direction.name.lowercase()}", tile)
                effects(game).add(Effect("cannon", tile, colour, ticks + delay("cannon"), direction))
            }
            "mine" -> {
                if (!player.use("chinchompa")) {
                    return
                }
                // It hops out of the ground, then sits there until it blows up
                areaGfx("mobilising_armies_chinchompa", tile)
                areaGfx("mobilising_armies_chinchompa_explode", tile, delay = CHINCHOMPA_SPAWN)
                effects(game).add(Effect("chinchompa", tile, colour, ticks + delay("chinchompa")))
            }
            "distract" -> {
                if (!player.use("distractor")) {
                    return
                }
                areaGfx("mobilising_armies_distractor", tile)
                effects(game).add(Effect("distractor", tile, colour, ticks + delay("distractor")))
            }
            in barricades -> {
                if (player.use("barricade")) {
                    barricade(game, tile, barricades.getValue(component))
                }
            }
        }
    }

    /**
     * The Glider button used on a squad
     */
    fun glider(player: Player, target: NPC) {
        val game = player.game() ?: return
        val colour: String = player["mobilising_armies_team", "none"]
        when {
            game["mobilising_armies_over", false] || target["mobilising_armies_life_points", 0] <= 0 -> return
            // Footage, 2009: the line for a special unit used on a squad of one's own
            target["mobilising_armies_team", ""] == colour -> player.battleMessage("Game: You can't target your own units.")
            player.use("glider") -> {
                target.gfx("mobilising_armies_glider")
                effects(game).add(Effect("glider", target.tile, colour, game["mobilising_armies_ticks", 0] + delay("glider"), target = target.index))
            }
        }
    }

    /**
     * Carries out whatever is due on tick [ticks] of the battle [game] controls
     */
    fun tick(game: NPC, ticks: Int) {
        val effects: MutableList<Effect> = game["mobilising_armies_effects"] ?: return
        for (effect in effects.toList()) {
            if (effect.unit == "distractor" && ticks < effect.due) {
                distract(game, effect, ticks)
                continue
            }
            if (ticks < effect.due) {
                continue
            }
            effects.remove(effect)
            when (effect.unit) {
                "cannon" -> fire(game, effect)
                "chinchompa" -> explode(game, effect)
                "glider" -> crash(game, effect)
            }
        }
    }

    /**
     * Whether [squad] is watching a distractor: it has no orders and takes none
     */
    fun distracted(squad: NPC): Boolean {
        val until = squad["mobilising_armies_distracted", 0]
        if (until == 0) {
            return false
        }
        val game = NPCs.indexed(squad["mobilising_armies_game", -1]) ?: return false
        return game["mobilising_armies_ticks", 0] < until
    }

    /**
     * Shows how many of each special unit the commander has left on the Special Units tab
     */
    fun refresh(player: Player) {
        for ((unit, component) in listOf("cannon" to "cannon_num", "barricade" to "barricade_num", "distractor" to "distract_num", "chinchompa" to "mine_num", "glider" to "glider_num")) {
            val owned = player["mobilising_armies_$unit", 0]
            // Footage, July 2009: none left is shown in red
            player.interfaces.sendText("mobilising_armies_side_special", component, if (owned == 0) "<col=ff0000>0" else owned.toString())
        }
    }

    /**
     * Takes away the barricades of a battle that is over
     */
    fun clear(game: NPC) {
        for (obj in game.remove<MutableList<GameObject>>("mobilising_armies_barricades") ?: return) {
            GameObjects.remove(obj)
        }
    }

    /**
     * Spends one of the commander's [unit]s, which counts as an order towards gaining rank
     */
    private fun Player.use(unit: String): Boolean {
        if (get("mobilising_armies_$unit", 0) <= 0) {
            battleMessage("Game: You don't have any special units of that type.")
            return false
        }
        val game = game() ?: return false
        if (MobilisingArmiesGame.scenarios[game["mobilising_armies_scenario", ""]]?.order(this, game, unit) == false) {
            return false
        }
        dec("mobilising_armies_$unit")
        inc("mobilising_armies_orders")
        // The contract lists the units owned, with none left there is nothing for it to list
        if (Tables.get("mobilising_armies_special_units").rows().none { get("mobilising_armies_${it.rowId}", 0) > 0 }) {
            inventory.remove("special_unit_contract")
        }
        refresh(this)
        return true
    }

    private fun effects(game: NPC): MutableList<Effect> = game.getOrPut("mobilising_armies_effects") { mutableListOf() }

    private fun delay(unit: String) = Rows.get("mobilising_armies_special_units.$unit").int("delay")

    /**
     * Footage, 2010-2012: every squad in the line the cannon faces is struck, the commander's own included
     */
    private fun fire(game: NPC, effect: Effect) {
        val reach = Rows.get("mobilising_armies_special_units.cannon").int("reach")
        val line = (0..reach).map { effect.tile.add(effect.direction.delta.x * it, effect.direction.delta.y * it) }
        for (squad in Squads.squads(game)) {
            if (line.any { covers(squad, it) }) {
                strike(game, squad, effect)
            }
        }
    }

    /**
     * Footage, August 2010: every squad within a couple of tiles is struck, the commander's own included
     */
    private fun explode(game: NPC, effect: Effect) {
        val reach = Rows.get("mobilising_armies_special_units.chinchompa").int("reach")
        for (squad in Squads.squads(game)) {
            if (distance(squad, effect.tile) <= reach) {
                strike(game, squad, effect)
            }
        }
    }

    private fun crash(game: NPC, effect: Effect) {
        val squad = NPCs.indexed(effect.target) ?: return
        if (squad["mobilising_armies_game", -1] != game.index || squad["mobilising_armies_life_points", 0] <= 0) {
            return
        }
        squad.gfx("mobilising_armies_glider_explosion")
        strike(game, squad, effect)
    }

    private fun strike(game: NPC, squad: NPC, effect: Effect) {
        val unit = Rows.get("mobilising_armies_special_units.${effect.unit}")
        val weight = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("class")
        val amount = random.nextInt(unit.int("${weight}_min"), unit.int("${weight}_max") + 1)
        if (!SquadCombat.hit(game, squad, amount, effect.colour, effect.unit)) {
            squad.say(Tables.stringList("mobilising_armies_shouts.defeat.lines").random(random))
        }
    }

    /**
     * Squads near a distractor drop what they were doing to stare at it for as long as it lasts
     */
    private fun distract(game: NPC, effect: Effect, ticks: Int) {
        val reach = Rows.get("mobilising_armies_special_units.distractor").int("reach")
        val round = ticks % Tables.int("mobilising_armies_battle.round_ticks.amount") == 0
        for (squad in Squads.squads(game)) {
            if (distance(squad, effect.tile) > reach) {
                continue
            }
            if (squad["mobilising_armies_distracted", 0] < effect.due) {
                squad["mobilising_armies_distracted"] = effect.due
                Squads.stop(squad)
            }
            if (round) {
                squad.anim("mobilising_armies_squad_distracted")
                squad.say(Tables.stringList("mobilising_armies_shouts.distracted.lines").random(random))
            }
        }
    }

    /**
     * A wall of fire centred on [tile] that no squad can cross, running across the way the button's arrow points
     */
    private fun barricade(game: NPC, tile: Tile, facing: Direction) {
        val length = Rows.get("mobilising_armies_special_units.barricade").int("reach")
        val objects: MutableList<GameObject> = game.getOrPut("mobilising_armies_barricades") { mutableListOf() }
        val upright = facing == Direction.EAST || facing == Direction.WEST
        for (index in 0 until length) {
            val offset = index - length / 2
            val spot = if (upright) tile.addY(offset) else tile.addX(offset)
            if (spot.region != game.tile.region || GameObjects.getLayer(spot, ObjectLayer.GROUND) != null) {
                continue
            }
            // Unturned the pieces run west to east and the end piece is the western one
            val (id, rotation) = when (index) {
                0 -> "mobilising_armies_barricade_end" to if (upright) 3 else 0
                length - 1 -> "mobilising_armies_barricade_end" to if (upright) 1 else 2
                else -> "mobilising_armies_barricade" to if (upright) 1 else 0
            }
            objects.add(GameObjects.add(id, spot, ObjectShape.CENTRE_PIECE_STRAIGHT, rotation))
        }
    }

    // Client cycles the chinchompa takes to appear
    private const val CHINCHOMPA_SPAWN = 62

    private fun covers(squad: NPC, tile: Tile) = tile.x in squad.tile.x until squad.tile.x + squad.size && tile.y in squad.tile.y until squad.tile.y + squad.size

    /**
     * Tiles between [tile] and the nearest tile [squad] stands on
     */
    private fun distance(squad: NPC, tile: Tile): Int {
        val x = (squad.tile.x - tile.x).coerceAtLeast(tile.x - (squad.tile.x + squad.size - 1)).coerceAtLeast(0)
        val y = (squad.tile.y - tile.y).coerceAtLeast(tile.y - (squad.tile.y + squad.size - 1)).coerceAtLeast(0)
        return maxOf(x, y)
    }
}
