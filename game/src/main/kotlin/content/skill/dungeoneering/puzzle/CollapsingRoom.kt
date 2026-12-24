package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.clear
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Dig a path through a cave-in, rocks keep on falling until the struts have been repaired
 */
class CollapsingRoom : Script {

    init {
        objectOperate("Destroy", "collapsed_tunnel_rocks_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            // TODO unknown how the level required is picked, it was the same as the floor when recorded
            val level = this["dungeoneering_party_floor", 1].coerceAtMost(dungeon.skills[Skill.Mining] ?: 1)
            if (levels.get(Skill.Mining) < level) {
                message("You need a Mining level of at least $level to mine this rock.")
                return@objectOperate
            }
            anim("novite_pickaxe_swing") // TODO best pickaxe
            delay(3)
            clearAnim()
            if (!GameObjects.contains(target)) {
                return@objectOperate
            }
            // TODO unknown success rate
            if (!Level.success(levels.get(Skill.Mining), 128..256)) {
                message("You dislodge some debris while attempting to clear the obstacle and it falls on your head.")
                anim("puzzle_defend")
                puzzleDamage(14..16)
                return@objectOperate
            }
            message("You mine away the obstruction.")
            target.clear()
            when {
                target.id.contains("_1x1_") -> collapse(dungeon, room, target.tile)
                target.id.contains("_2x1") -> collapse(dungeon, room, target.tile.add(random.nextInt(target.width), random.nextInt(target.height)))
            }
        }

        objectOperate("Repair", "collapsed_tunnel_strut_broken_*") { (target) ->
            anim("puzzle_repair")
            delay(2)
            if (!GameObjects.contains(target)) {
                return@objectOperate
            }
            message("You successfully repair the support strut.")
            target.replace(target.id.replace("broken", "fixed"))
        }
    }

    /**
     * Rocks fall from areas of the roof which aren't being supported
     */
    private fun collapse(dungeon: DungeonMap, room: DungeonRoom, tile: Tile) {
        dungeon.queue(room, "collapse_${tile.id}", 10) {
            if (room.objects(dungeon, "collapsed_tunnel_strut_fixed_").any { it.tile.within(tile, 1) }) {
                return@queue
            }
            for (player in dungeon.members) {
                if (player.tile != tile) {
                    continue
                }
                val centre = dungeon.tile(room, 7, 7, size = 2)
                val inwards = tile.nearest(centre)
                val direction = if (player.blocked(inwards)) inwards.inverse() else inwards
                if (player.blocked(direction)) {
                    continue
                }
                player.anim("puzzle_thrown_back")
                player.exactMove(tile.add(direction), delay = 40, direction = direction.inverse())
                player.puzzleDamage(30..35)
            }
            GameObjects.add("collapsed_tunnel_rocks_1x1_${random.nextInt(1, 5)}", tile, rotation = random.nextInt(4))
        }
    }

    /**
     * Cardinal direction towards the 2x2 [centre] of the room
     */
    private fun Tile.nearest(centre: Tile) = when {
        x < centre.x - 1 -> Direction.EAST
        x > centre.x + 2 -> Direction.WEST
        y < centre.y -> Direction.NORTH
        else -> Direction.SOUTH
    }
}
