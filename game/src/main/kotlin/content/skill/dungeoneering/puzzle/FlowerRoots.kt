package content.skill.dungeoneering.puzzle

import content.entity.player.dialogue.type.statement
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.clear
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace

/**
 * Cut down the colour changing plants while they match the central flower, or uproot the central flower
 */
class FlowerRoots : Script {

    init {
        objectOperate("Chop", "overgrown_garden_small_plant_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            if (room.state < 0 || chopped(dungeon, room, target)) {
                return@objectOperate
            }
            val main = room.objects(dungeon, "overgrown_garden_main_plant_").firstOrNull() ?: return@objectOperate
            if (main.id.contains("_to_") || target.id.contains("_to_") || main.id.substringAfterLast("_") != target.id.substringAfterLast("_")) {
                statement("You should wait until the colour matches the docile central flower.")
                return@objectOperate
            }
            anim("novite_hatchet_chop") // TODO best hatchet
            delay(2)
            clearAnim()
            // The colour might've changed while chopping
            val plant = room.objects(dungeon, "overgrown_garden_small_plant_").firstOrNull { it.tile == target.tile } ?: return@objectOperate
            if (room.state < 0 || chopped(dungeon, room, plant)) {
                return@objectOperate
            }
            message("You cut down the flower.")
            plant.anim("strange_plant_chop")
            dungeon.queue(room, "chop_plant_${plant.tile.id}", 2) {
                if (GameObjects.contains(plant)) {
                    plant.clear()
                }
            }
        }

        objectOperate("Uproot", "overgrown_garden_main_plant_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            if (room.solved || room.state < 0) {
                return@objectOperate
            }
            anim("novite_hatchet_chop") // TODO best hatchet
            delay(2)
            clearAnim()
            if (room.solved || room.state < 0) {
                return@objectOperate
            }
            uproot(dungeon, room)
            message("You sever the plant's roots, killing it.")
        }
    }

    private fun uproot(dungeon: DungeonMap, room: DungeonRoom) {
        // A negative state marks the core as gone
        room.state = -1
        dungeon.clearQueue(room, "flower_roots")
        for (plant in room.objects(dungeon, "overgrown_garden_main_plant_", "overgrown_garden_small_plant_")) {
            plant.anim("strange_plant_shrivel")
        }
        dungeon.queue(room, "shrivel_plants", 2) {
            for (plant in room.objects(dungeon, "overgrown_garden_main_plant_", "overgrown_garden_small_plant_")) {
                plant.clear()
            }
        }
        dungeon.queue(room, "shrivel_solve", 4) {
            room.solve(dungeon, "All the plants in the room shrivel now the core has gone, and it is now passable.")
        }
    }

    companion object {
        /**
         * Ticks in a full small plant cycle, the main plant changes twice in that time
         */
        private const val CYCLE = 14

        private val nextColour = mapOf("blue" to "purple", "purple" to "red", "red" to "yellow", "yellow" to "blue")

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            room.state = 0
            cycle(dungeon, room)
        }

        private fun cycle(dungeon: DungeonMap, room: DungeonRoom) {
            dungeon.queue(room, "flower_roots", 1) {
                if (room.solved || room.state < 0) {
                    return@queue
                }
                room.state = (room.state + 1) % CYCLE
                when (room.state) {
                    0 -> {
                        finish(dungeon, room, "overgrown_garden_main_plant_")
                        finish(dungeon, room, "overgrown_garden_small_plant_")
                    }
                    5, 12 -> start(dungeon, room, "overgrown_garden_main_plant_")
                    7 -> finish(dungeon, room, "overgrown_garden_main_plant_")
                    10 -> start(dungeon, room, "overgrown_garden_small_plant_")
                }
                cycle(dungeon, room)
            }
        }

        /**
         * If [plant] has been cut down but not yet removed, [DungeonMap.queue] suffixes names with the room tile
         */
        private fun chopped(dungeon: DungeonMap, room: DungeonRoom, plant: GameObject): Boolean = World.containsQueue("chop_plant_${plant.tile.id}_${dungeon.tile(room).id}")

        private fun start(dungeon: DungeonMap, room: DungeonRoom, prefix: String) {
            for (plant in room.objects(dungeon, prefix)) {
                if (plant.id.contains("_to_") || chopped(dungeon, room, plant)) {
                    continue
                }
                val next = nextColour[plant.id.substringAfterLast("_")] ?: continue
                plant.replace("${plant.id}_to_$next")
            }
        }

        private fun finish(dungeon: DungeonMap, room: DungeonRoom, prefix: String) {
            for (plant in room.objects(dungeon, prefix)) {
                if (!plant.id.contains("_to_") || chopped(dungeon, room, plant)) {
                    continue
                }
                val base = plant.id.substringBeforeLast("_to_").substringBeforeLast("_")
                plant.replace("${base}_${plant.id.substringAfterLast("_")}")
            }
        }
    }
}
