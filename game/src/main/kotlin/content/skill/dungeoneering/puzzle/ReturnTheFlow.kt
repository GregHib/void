package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Repair the pillars and clear the channels so water can flow into the fountain
 */
class ReturnTheFlow : Script {

    init {
        // TODO skill requirements and chance of failing
        objectOperate("Fix", "restore_flow_pillar_damaged_*") { (target) ->
            anim("puzzle_repair")
            delay(2)
            if (!GameObjects.contains(target)) {
                return@objectOperate
            }
            message("You successfully repair the pillar.")
            target.replace(target.id.replace("damaged", "repaired"))
            update(target)
        }

        objectOperate("Mine", "restore_flow_channel_rubble_*") { (target) ->
            anim("novite_pickaxe_swing") // TODO best pickaxe
            delay(3)
            clearAnim()
            if (GameObjects.getLayer(target.tile, ObjectLayer.GROUND)?.id?.startsWith("restore_flow_channel_rubble_cleared") != false) {
                return@objectOperate
            }
            message("You successfully remove the obstruction.")
            target.replace("restore_flow_channel_rubble_cleared_${target.id.substringAfterLast("_")}")
            update(target)
        }
    }

    private fun Player.update(target: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(target.tile) ?: return
        if (!flow(dungeon, room)) {
            return
        }
        room.solve(dungeon, "The fountain splutters to life and you hear the doors click and unlock.")
        for (pedestal in room.objects(dungeon, "restore_flow_pedestal_${dungeon.theme}")) {
            pedestal.replace("restore_flow_pedestal_flowing_${dungeon.theme}")
        }
    }

    companion object {
        private val pillars = mapOf(
            "south_west" to Tile(5, 5),
            "north_west" to Tile(5, 10),
            "south_east" to Tile(10, 5),
            "north_east" to Tile(10, 10),
        )

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            // TODO unknown how many pillars can be damaged, three out of four were when recorded
            for (corner in pillars.values.shuffled(random).take(3)) {
                val pillar = GameObjects.getLayer(dungeon.tile(room, corner.x, corner.y), ObjectLayer.GROUND) ?: continue
                pillar.replace("restore_flow_pillar_damaged_${dungeon.theme}")
            }
            flow(dungeon, room)
        }

        /**
         * Moves water from working pillars along the channels until it's blocked by rubble
         * @return true if water from every pillar is reaching the pedestal
         */
        private fun flow(dungeon: DungeonMap, room: DungeonRoom): Boolean {
            val layout = Tables.get("dungeon_puzzle_channels").rows().first { it.rowId == room.name?.substringAfterLast("_") }
            var complete = true
            for ((corner, pillar) in pillars) {
                val source = GameObjects.getLayer(dungeon.tile(room, pillar.x, pillar.y), ObjectLayer.GROUND)
                var flowing = source != null && !source.id.startsWith("restore_flow_pillar_damaged")
                val channel = layout.tileList(corner)
                for ((index, local) in channel.withIndex()) {
                    val tile = dungeon.tile(room, local.x, local.y)
                    val rubble = GameObjects.getLayer(tile, ObjectLayer.GROUND)
                    if (rubble != null && !rubble.id.startsWith("restore_flow_channel_rubble_cleared")) {
                        if (flowing) {
                            replace(rubble, "restore_flow_channel_rubble_flowing_${dungeon.theme}")
                        }
                        flowing = false
                        continue
                    }
                    if (rubble != null && flowing) {
                        replace(rubble, "restore_flow_channel_rubble_cleared_flowing_${dungeon.theme}")
                    }
                    val previous = channel.getOrNull(index - 1) ?: pillar
                    val next = channel.getOrNull(index + 1) ?: local.add(pedestal(local))
                    place(dungeon, room, tile, local.delta(previous).toDirection(), next.delta(local).toDirection(), flowing)
                }
                complete = complete && flowing
            }
            return complete
        }

        private fun pedestal(tile: Tile) = Direction.cardinal.first { tile.add(it).x in 7..8 && tile.add(it).y in 7..8 }

        private fun place(dungeon: DungeonMap, room: DungeonRoom, tile: Tile, from: Direction, to: Direction, flowing: Boolean) {
            val straight = from == to
            val rotation = if (straight) {
                when (to) {
                    Direction.SOUTH -> 0
                    Direction.WEST -> 1
                    Direction.NORTH -> 2
                    else -> 3
                }
            } else {
                // Sides of the tile which the corner connects
                when (setOf(from.inverse(), to)) {
                    setOf(Direction.WEST, Direction.NORTH) -> 0
                    setOf(Direction.NORTH, Direction.EAST) -> 1
                    setOf(Direction.EAST, Direction.SOUTH) -> 2
                    else -> 3
                }
            }
            val id = "restore_flow_channel_${if (straight) "straight" else "corner"}${if (flowing) "" else "_blocked"}_${dungeon.theme}"
            val current = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)
            if (current == null) {
                GameObjects.add(id, tile, shape = ObjectShape.GROUND_DECOR, rotation = (rotation + 4 - room.rotation) % 4)
            } else {
                replace(current, id)
            }
        }

        private fun replace(obj: GameObject, id: String) {
            if (obj.id != id) {
                obj.replace(id)
            }
        }
    }
}
