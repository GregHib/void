package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction

/**
 * Repair a statue and push it onto a pressure plate to extend a bridge across the room
 */
class StatueBridge : Script {

    init {
        // TODO skill requirements
        objectOperate("Mine", "crossing_bridges_mining_rock_*") {
            anim("novite_pickaxe_swing") // TODO best pickaxe
            delay(2)
            if (!inventory.add("lump_of_stone_statue_bridge")) {
                message("You don't have enough inventory space.") // TODO proper message
                clearAnim()
                return@objectOperate
            }
            clearAnim()
            message("You mine a chunk of rock.")
        }

        objectOperate("Repair", "crossing_bridges_statue_broken_*") { (target) ->
            if (!inventory.remove("lump_of_stone_statue_bridge")) {
                message("You need some stone to repair the statue.") // TODO proper message
                return@objectOperate
            }
            anim("repair_bridge_statue")
            message("You repair the statue.")
            val direction = facing[target.rotation]
            val theme = target.id.removePrefix("crossing_bridges_statue_broken_")
            target.remove()
            val statue = NPCs.add("rand_crossing_bridges_statue_fixed_${theme}_${direction.name.lowercase().first()}", target.tile)
            statue.anim("bridge_statue_fixed")
        }

        npcOperate("Push", "rand_crossing_bridges_statue_fixed_*") { (target) ->
            val dungeon = dungeonMap ?: return@npcOperate
            val room = dungeon.room(target.tile) ?: return@npcOperate
            val plate = room.objects(dungeon, "crossing_bridges_pressure_plate_").firstOrNull() ?: return@npcOperate
            val direction = target.tile.delta(tile).toDirection()
            if (target.tile.add(direction) != plate.tile) {
                message("You can't push the statue that way.") // TODO proper message
                return@npcOperate
            }
            anim("push_start")
            delay(1)
            if (room.solved) {
                return@npcOperate
            }
            room.solved = true
            val from = target.tile
            target.walkTo(plate.tile, noCollision = true)
            anim("push_walk")
            exactMove(from, delay = 30, direction = direction)
            delay(1)
            anim("push_end")
            NPCs.remove(target)
            val rotation = facing.indexOfFirst { target.id.endsWith("_${it.name.lowercase().first()}") }
            GameObjects.add("crossing_bridges_statue_static_${dungeon.theme}", plate.tile, rotation = rotation)
            for (bridge in room.objects(dungeon, "crossing_bridges_retracted_bridge_")) {
                bridge.replace(bridge.id.replace("retracted", "extended"))
            }
            room.message(dungeon, "The bridge extends and the room is now passable.")
        }
    }

    /**
     * Direction the statue is facing for each object rotation
     */
    private val facing = listOf(Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST)
}
