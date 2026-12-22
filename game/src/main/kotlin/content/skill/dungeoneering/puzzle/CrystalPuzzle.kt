package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Tile

/**
 * Power up four coloured lights and have them all reach the centre crystal at the same time.
 * Standing on the pressure pad at the start of a path holds its light in place.
 */
class CrystalPuzzle : Script {

    init {
        objectOperate("Power-up", "convergence_power_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            anim("power_up_lodestone")
            message("You reach out and find the lodestone's power source. You spark it into life.")
            target.replace(target.id.replace("_off_", "_on_"))
            if (room.objects(dungeon, "convergence_power_").count { it.id.contains("_on_") } == 1) {
                dungeon.queue(room, "crystal_lights", 1) {
                    moveLights(dungeon, room)
                }
            }
        }
    }

    private fun moveLights(dungeon: DungeonMap, room: DungeonRoom) {
        var converged = 0
        for (lodestone in room.objects(dungeon, "convergence_power_")) {
            if (lodestone.id.contains("_off_")) {
                continue
            }
            val colour = lodestone.id.removePrefix("convergence_power_").substringBefore("_")
            val path = path(dungeon, room, colour)
            val current = path.indexOfFirst { light(it, colour) }
            // Lights are lit in the centre for a tick before starting over
            val position = if (room.players(dungeon).any { it.tile == pad(dungeon, room, colour) }) current else current + 1
            if (current != -1 && current != position) {
                setLight(path[current], "off", dungeon.theme)
            }
            when (position) {
                path.size -> converged++
                -1 -> {}
                current -> {}
                else -> setLight(path[position], colour, dungeon.theme)
            }
        }
        val centre = GameObjects.getLayer(dungeon.tile(room, 7, 8), ObjectLayer.GROUND)
        val state = when (converged) {
            0 -> "off"
            4 -> "bright"
            else -> "dim"
        }
        if (centre != null && !centre.id.contains(state)) {
            centre.replace("conv_centrelight_${state}_${dungeon.theme}")
        }
        if (converged == 4) {
            room.solve(dungeon, "You hear a click. All the doors in the room are now unlocked.")
            return
        }
        dungeon.queue(room, "crystal_lights", 1) {
            moveLights(dungeon, room)
        }
    }

    private fun light(tile: Tile, colour: String) = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)?.id?.startsWith("convergence_light_$colour") ?: false

    private fun setLight(tile: Tile, colour: String, theme: String) {
        GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)?.replace("convergence_light_${colour}_$theme")
    }

    private fun path(dungeon: DungeonMap, room: DungeonRoom, colour: String) = when (colour) {
        "blue" -> (3..6).map { dungeon.tile(room, it, 8) }
        "green" -> (11 downTo 8).map { dungeon.tile(room, it, 8) }
        "red" -> (12 downTo 9).map { dungeon.tile(room, 7, it) }
        else -> (4..7).map { dungeon.tile(room, 7, it) }
    }

    private fun pad(dungeon: DungeonMap, room: DungeonRoom, colour: String) = when (colour) {
        "blue" -> dungeon.tile(room, 2, 8)
        "green" -> dungeon.tile(room, 12, 8)
        "red" -> dungeon.tile(room, 7, 13)
        else -> dungeon.tile(room, 7, 3)
    }

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            // TODO only recorded in the south-east corner of a room without a rotation
            add(dungeon, room, "blue", 10, 1, 3)
            add(dungeon, room, "white", 11, 2, 0)
            add(dungeon, room, "green", 12, 3, 1)
            add(dungeon, room, "red", 13, 4, 2)
        }

        private fun add(dungeon: DungeonMap, room: DungeonRoom, colour: String, x: Int, y: Int, rotation: Int) {
            GameObjects.add("convergence_power_${colour}_off_${dungeon.theme}", dungeon.tile(room, x, y), rotation = (rotation + 4 - room.rotation) % 4)
        }
    }
}
