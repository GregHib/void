package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * Repair a barrel, fill it from the running tap and push it onto a pressure plate
 */
class BarrelPuzzle : Script {

    init {
        npcOperate("Fix", "rand_fill_barrel_barrel_unfixed") { (target) ->
            if (!inventory.remove("broken_barrel_bits")) {
                message("You need some barrel parts to fix that.")
                return@npcOperate
            }
            anim("puzzle_repair")
            delay(2)
            val tile = target.tile
            if (target !in NPCs.at(tile)) {
                return@npcOperate
            }
            message("You successfully fix the barrel.")
            NPCs.remove(target)
            NPCs.add("rand_fill_barrel_barrel_main", tile)
        }

        // TODO RS3 also has a "Pull" option which the 634 npcs don't have
        npcOperate("Push", "rand_fill_barrel_barrel,rand_fill_barrel_barrel_main") { (target) ->
            push(target)
        }

        // TODO fill_barrel_chest_<theme> "Open" contents weren't recorded
    }

    private suspend fun Player.push(barrel: NPC) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(barrel.tile) ?: return
        if (room.solved) {
            return
        }
        val from = barrel.tile
        val delta = from.delta(tile)
        if (abs(delta.x) + abs(delta.y) != 1) {
            return
        }
        val direction = delta.toDirection()
        val target = from.add(direction)
        if (NPCs.at(target).any { it.id.startsWith("rand_fill_barrel_barrel") } || Players.at(target).isNotEmpty()) {
            message("There's something stopping you from pushing it that way.")
            return
        }
        if (barrel.blocked(direction)) {
            message("You can't push that there.")
            return
        }
        anim("push_start")
        delay(1)
        if (room.solved || barrel.tile != from || NPCs.at(target).any { it.id.startsWith("rand_fill_barrel_barrel") }) {
            clearAnim()
            return
        }
        barrel.walkTo(target, noCollision = true)
        anim("push_walk")
        exactMove(from, delay = 30, direction = direction)
        message("You successfully push the barrel.")
        delay(1)
        anim("push_end")
    }

    companion object {
        // TODO unknown how long the barrel takes to fill
        private const val FILL_TICKS = 10

        private const val TAP_TICKS = 15

        private val barrels = listOf(
            2 to 10, 2 to 11, 13 to 10, 13 to 11, 5 to 5, 6 to 4, 6 to 6,
            7 to 4, 7 to 6, 8 to 5, 8 to 6, 9 to 4, 9 to 5,
        )

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            for ((x, y) in barrels) {
                NPCs.add("rand_fill_barrel_barrel", dungeon.tile(room, x, y))
            }
            NPCs.add("rand_fill_barrel_barrel_unfixed", dungeon.tile(room, 5, 9))
            FloorItems.add(dungeon.tile(room, 8, 12), "broken_barrel_bits")
            if (room.objects(dungeon, "fill_barrel_tap_good_").isEmpty()) {
                moveTap(dungeon, room)
            }
            room.state = 0
            tick(dungeon, room)
        }

        private fun tick(dungeon: DungeonMap, room: DungeonRoom) {
            dungeon.queue(room, "fill_barrel", 1) {
                if (room.solved) {
                    return@queue
                }
                room.state++
                if (room.state % TAP_TICKS == 0) {
                    moveTap(dungeon, room)
                }
                fill(dungeon, room)
                if (!room.solved) {
                    tick(dungeon, room)
                }
            }
        }

        private fun moveTap(dungeon: DungeonMap, room: DungeonRoom) {
            val taps = room.objects(dungeon, "fill_barrel_tap_")
            val next = taps.filter { it.id.contains("_bad_") }.randomOrNull(random) ?: return
            for (tap in taps) {
                if (tap.id.contains("_good_")) {
                    tap.replace(tap.id.replace("_good_", "_bad_"))
                }
            }
            next.replace(next.id.replace("_bad_", "_good_"))
        }

        private fun fill(dungeon: DungeonMap, room: DungeonRoom) {
            val barrel = room.npcs(dungeon, "rand_fill_barrel_barrel_main").firstOrNull() ?: return
            val tap = room.objects(dungeon, "fill_barrel_tap_good_").firstOrNull() ?: return
            var amount = barrel["barrel_fill", 0]
            if (amount < FILL_TICKS && barrel.tile == tap.tile.add(dungeon.direction(room, Direction.SOUTH))) {
                amount++
                barrel["barrel_fill"] = amount
            }
            if (amount < FILL_TICKS || barrel.tile != dungeon.tile(room, 10, 9)) {
                return
            }
            barrel.transform("rand_fill_barrel_barrel_main_complete")
            for (other in room.npcs(dungeon, "rand_fill_barrel_barrel")) {
                if (other != barrel) {
                    NPCs.remove(other)
                }
            }
            room.solve(dungeon, "The weight of the full barrel is enough to depress the pressure plate. All the doors in the room are now unlocked.")
        }
    }
}
