package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.obj.replace

/**
 * All of the switches have to be pulled before the first one resets
 */
class Levers : Script {

    init {
        objectOperate("Pull", "synch_switch_switch_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            if (room.objects(dungeon, "synch_switch_inactive_switch").isEmpty()) {
                dungeon.queue(room, "levers", 30) {
                    reset(dungeon, room)
                }
            }
            target.replace(target.id.replace("synch_switch_switch", "synch_switch_inactive_switch"))
            if (room.objects(dungeon, "synch_switch_switch").isEmpty()) {
                dungeon.clearQueue(room, "levers")
                room.solve(dungeon, "As the last lever is pulled, you hear a click. All doors in the room are now unlocked.")
            }
        }
    }

    private fun reset(dungeon: DungeonMap, room: DungeonRoom) {
        for (switch in room.objects(dungeon, "synch_switch_inactive_switch")) {
            switch.replace(switch.id.replace("synch_switch_inactive_switch", "synch_switch_switch"))
        }
        for (player in room.players(dungeon)) {
            player.message("You hear a loud noise and all the switches toggle back off.")
            player.anim("puzzle_shock")
            player.gfx("puzzle_shock")
            player.puzzleDamage(45..55)
        }
    }
}
