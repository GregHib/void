package content.skill.dungeoneering.puzzle

import content.entity.combat.inCombat
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.proj.shoot
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonNPCs
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random
import world.gregs.voidps.engine.map.collision.random as randomTile

/**
 * Charge a monolith while defending it from shades
 */
class Monolith : Script {

    init {
        npcOperate("Activate", "rand_inactive_monolith_*") { (target) ->
            val dungeon = dungeonMap ?: return@npcOperate
            val room = dungeon.room(target.tile) ?: return@npcOperate
            if (room.solved || target.contains("monolith_charge")) {
                return@npcOperate
            }
            room.message(dungeon, "The monolith begins generating energy. It is highly unstable, so you must keep it safe until it is fully charged.")
            target.transform(target.id.replace("inactive", "active"))
            target.softTimers.start("monolith_charge")
        }

        npcOperate("Count-charges", "rand_active_monolith_*") { (target) ->
            message("The monolith is ${target["monolith_charge", MAX_CHARGE] * 100 / MAX_CHARGE}% charged.")
        }

        npcTimerStart("monolith_charge") {
            set("monolith_charge", 1)
            set("monolith_ticks", 0)
            1
        }

        npcTimerTick("monolith_charge", ::charge)

        npcTimerStart("mysterious_shade_drain") { 3 }

        npcTimerTick("mysterious_shade_drain", ::drain)
    }

    private fun charge(monolith: NPC): Int {
        val dungeon = monolith.dungeonMap ?: return Timer.CANCEL
        val room = dungeon.room(monolith.tile) ?: return Timer.CANCEL
        val charge = monolith.inc("monolith_charge")
        if (charge >= MAX_CHARGE) {
            monolith.clear("monolith_charge")
            monolith.anim("monolith_charge_complete")
            room.solve(dungeon, "As the monolith reaches full charge, you hear a click. All the doors in the room are now unlocked.")
            removeShades(dungeon, room)
            return Timer.CANCEL
        }
        monolith.anim(
            when {
                charge == MAX_CHARGE - 1 -> "monolith_charge_almost_full"
                charge >= MAX_CHARGE / 2 -> "monolith_charge_high"
                else -> "monolith_charge_low"
            },
        )
        if (monolith.inc("monolith_ticks") % 15 == 1) {
            spawnShade(dungeon, room, monolith)
        }
        return Timer.CONTINUE
    }

    private fun spawnShade(dungeon: DungeonMap, room: DungeonRoom, monolith: NPC) {
        // TODO how shade levels are picked, recorded tiers are a third to a tenth the level of regular monsters
        val level = (monolith["spawn_level", 1] / 4).coerceAtLeast(1)
        val id = (0..11).map { "rand_mysterious_shade_$it" }
            .filter { NPCDefinitions.get(it).combat <= level }
            .takeLast(3)
            .random(random)
        val tile = DungeonRoom.dungeonRoomBounds(monolith.tile).randomTile() ?: return
        val shade = DungeonNPCs.add(dungeon, room, id, tile)
        shade.softTimers.start("mysterious_shade_drain")
    }

    private fun drain(shade: NPC): Int {
        val dungeon = shade.dungeonMap ?: return Timer.CANCEL
        val room = dungeon.room(shade.tile) ?: return Timer.CANCEL
        val monolith = room.npcs(dungeon, "rand_inactive_monolith").firstOrNull() ?: return Timer.CANCEL
        if (shade.inCombat || !monolith.contains("monolith_charge")) {
            return DRAIN_INTERVAL
        }
        shade.face(monolith)
        shade.anim("mysterious_shade_magic")
        shade.shoot("monolith_drain", monolith, delay = 21, height = 190, endHeight = 124)
        if (monolith.dec("monolith_charge", 3) > 0) {
            return DRAIN_INTERVAL
        }
        monolith.clear("monolith_charge")
        monolith.softTimers.stop("monolith_charge")
        monolith.clearAnim()
        monolith.clearTransform()
        removeShades(dungeon, room)
        return Timer.CANCEL
    }

    private fun removeShades(dungeon: DungeonMap, room: DungeonRoom) {
        for (shade in room.npcs(dungeon, "rand_mysterious_shade_")) {
            if (shade.contains("dead")) {
                continue
            }
            shade.softTimers.stop("mysterious_shade_drain")
            shade.anim("mysterious_shade_death")
            shade.despawn(2)
            room.monsters--
        }
    }

    companion object {
        private const val MAX_CHARGE = 45
        private const val DRAIN_INTERVAL = 4

        fun spawn(dungeon: DungeonMap, room: DungeonRoom, level: Int) {
            val monolith = NPCs.add("rand_inactive_monolith_${dungeon.theme}", dungeon.tile(room, 7, 7, size = 2))
            monolith["dungeon"] = dungeon
            monolith["spawn_level"] = level
        }
    }
}
