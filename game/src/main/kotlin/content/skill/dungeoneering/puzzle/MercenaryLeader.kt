package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonNPCs
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random
import kotlin.random.nextInt
import world.gregs.voidps.engine.map.collision.random as randomTile

/**
 * A mercenary leader who calls for reinforcements while being fought
 */
class MercenaryLeader : Script {

    init {
        npcCombatDamage("rand_kill_leader_leader_*") {
            startCalling(this)
        }

        npcTimerStart("mercenary_call") { FIRST_CALL }

        npcTimerTick("mercenary_call", ::call)
    }

    private fun startCalling(leader: NPC) {
        if (leader.dead || leader["mercenary_calls", 0] >= MAX_CALLS || leader.softTimers.contains("mercenary_call")) {
            return
        }
        leader.softTimers.start("mercenary_call")
    }

    private fun call(leader: NPC): Int {
        if (leader.dead) {
            return Timer.CANCEL
        }
        val dungeon = leader.dungeonMap ?: return Timer.CANCEL
        val room = dungeon.room(leader.tile) ?: return Timer.CANCEL
        if (room.players(dungeon).isEmpty()) {
            return Timer.CANCEL
        }
        leader.say(listOf("There they are!", "Kill them!", "Attack!").random(random))
        summon(dungeon, room, leader["mercenary_level", 1])
        // TODO unknown limit
        if (leader.inc("mercenary_calls") >= MAX_CALLS) {
            return Timer.CANCEL
        }
        return random.nextInt(3..10)
    }

    private fun summon(dungeon: DungeonMap, room: DungeonRoom, level: Int) {
        // TODO how mercenaries are picked
        val max = (level / 2).coerceAtLeast(1)
        val ids = Tables.npcList("dungeon_monsters.base.npcs") + (Tables.npcListOrNull("dungeon_monsters.${dungeon.theme}.npcs") ?: emptyList())
        val id = ids.filter { NPCDefinitions.get(it).combat <= max }.randomOrNull(random) ?: return
        val tile = DungeonRoom.dungeonRoomBounds(dungeon.tile(room)).randomTile(size = NPCDefinitions.get(id).size) ?: return
        val mercenary = DungeonNPCs.add(dungeon, room, id, tile)
        mercenary.anim("teleport_land_dungeoneering")
        mercenary.gfx("teleport_land_dungeoneering")
    }

    companion object {
        private const val FIRST_CALL = 5
        private const val MAX_CALLS = 5

        fun spawn(dungeon: DungeonMap, room: DungeonRoom, level: Int) {
            val id = (1..11).map { "rand_kill_leader_leader_${it.toString().padStart(2, '0')}" }
                .lastOrNull { NPCDefinitions.get(it).combat <= level }
                ?: "rand_kill_leader_leader_01"
            val leader = DungeonNPCs.add(dungeon, room, id, dungeon.tile(room, 7, 7))
            leader["mercenary_level"] = level
        }
    }
}
