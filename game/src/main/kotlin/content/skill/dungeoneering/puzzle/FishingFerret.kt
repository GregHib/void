package content.skill.dungeoneering.puzzle

import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Lure a ferret over to a pressure plate with cooked vile fish
 */
class FishingFerret : Script {

    init {
        npcDefaultMode("rand_bait_the_plate_critter,rand_bait_the_plate_bait") {
            PauseMode
        }

        // TODO fishing requirement and experience
        objectOperate("Fish", "bait_the_plate_fishing_spot_*") { (target) ->
            while (true) {
                if (!inventory.contains("feather_dungeoneering")) {
                    message("You will need feathers to lure any fish here.")
                    break
                }
                face(target)
                anim("fish_fishing_rod")
                delay(3)
                val success = inventory.transaction {
                    remove("feather_dungeoneering")
                    add("raw_vile_fish")
                }
                if (!success) {
                    message("You don't have enough inventory space.") // TODO proper message
                    break
                }
                message("You catch a fish. By Jove, it smells bad!")
            }
            clearAnim()
        }

        itemOnObjectApproach("vile_fish", "bait_the_plate_floortile_*,bait_the_plate_end_*") { (target) ->
            approachRange(10)
            throwFish(target)
        }

        itemOnObjectOperate("vile_fish", "bait_the_plate_floortile_*,bait_the_plate_end_*") { (target) ->
            throwFish(target)
        }
    }

    private suspend fun Player.throwFish(target: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(target.tile) ?: return
        if (room.solved || room.state == LURED) {
            message("The ferret is already busy.") // TODO proper message
            return
        }
        if (!inventory.remove("vile_fish")) {
            return
        }
        room.state = LURED
        message("You throw the fish!")
        face(target.tile)
        delay(1)
        anim("throw_vile_fish")
        gfx("throw_vile_fish")
        shoot("vile_fish_travel", target.tile, delay = 20, flightTime = 40, height = 120, endHeight = 0)
        areaGfx("vile_fish_land", target.tile, delay = 60)
        dungeon.queue(room, "ferret", 3) {
            lure(dungeon, room, target.tile)
        }
    }

    private fun lure(dungeon: DungeonMap, room: DungeonRoom, tile: Tile) {
        val bait = NPCs.add("rand_bait_the_plate_bait", tile)
        val ferret = room.npcs(dungeon, "rand_bait_the_plate_critter").firstOrNull() ?: return
        val path = path(ferret.tile, tile)
        val end = path.lastOrNull() ?: ferret.tile
        ferret.walkTo(end, noCollision = true)
        dungeon.queue(room, "ferret", path.size + 1) {
            room.state = IDLE
            val plate = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)
            if (end != tile || plate == null || !plate.id.startsWith("bait_the_plate_end")) {
                NPCs.remove(bait)
                return@queue
            }
            plate.replace(plate.id.replace("end", "end_2"))
            room.solve(dungeon, "You hear a click as the ferret steps on the pressure plate. All the doors in the room are now unlocked.")
            bait.despawn(9)
        }
    }

    /**
     * Tiles directly towards the bait, up to the first hole
     */
    private fun path(from: Tile, to: Tile): List<Tile> = generateSequence(from) { if (it == to) null else it.add(to.delta(it).toDirection()) }
        .drop(1)
        .takeWhile { tile ->
            // TODO unknown what the ferret does when there's a hole in the way
            val ground = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)
            ground == null || !ground.id.startsWith("bait_the_plate_hole") && !ground.id.startsWith("bait_the_plate_spawn")
        }
        .toList()

    companion object {
        private const val IDLE = 0
        private const val LURED = 1

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val corners = room.objects(dungeon, "bait_the_plate_spawn_").shuffled(random)
            val start = corners.getOrNull(0) ?: return
            val end = corners.getOrNull(1) ?: return
            NPCs.add("rand_bait_the_plate_critter", start.tile)
            end.replace(end.id.replace("spawn", "end"))
        }
    }
}
