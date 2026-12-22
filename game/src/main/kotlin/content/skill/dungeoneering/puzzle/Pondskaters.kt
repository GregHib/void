package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.npc.NPCs

/**
 * Find which pondskater is holding the key to the room
 */
class Pondskaters : Script {

    init {
        npcOperate("Catch", "pondskater_dungeoneering*") { (target) ->
            val room = dungeonMap?.room(target.tile) ?: return@npcOperate
            anim("net_catch") // TODO proper anim, recordings used one which doesn't exist in 634
            delay(1)
            if (target.id != "pondskater_dungeoneering" || room.solved) {
                target.say("Yum!")
                target.anim("pondskater_bite")
                message("This skater doesn't have the key. It bites you in annoyance.")
                puzzleDamage(4..6)
                return@npcOperate
            }
            target.softTimers.stop("pondskater_key")
            target.transform("pondskater_dungeoneering_nokey")
            message("You skilfully snatch the key from the jaws of the skater.")
            message("Now useless, the key vanishes from your hands.")
            room.solve(dungeonMap ?: return@npcOperate, "The act of simply retrieving the key is enough to deactivate the magical seals on the doors.")
        }

        npcTimerStart("pondskater_key") { 28 }

        npcTimerTick("pondskater_key") {
            anim("pondskater_open_mouth")
            28
        }

        npcDefaultMode("pondskater_dungeoneering*") {
            Wander(this)
        }
    }

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val key = NPCs.add("pondskater_dungeoneering", dungeon.tile(room, 8, 8))
            key.softTimers.start("pondskater_key")
            NPCs.add("pondskater_dungeoneering_2", dungeon.tile(room, 8, 7))
            NPCs.add("pondskater_dungeoneering_3", dungeon.tile(room, 7, 8))
            NPCs.add("pondskater_dungeoneering_4", dungeon.tile(room, 7, 7))
        }
    }
}
