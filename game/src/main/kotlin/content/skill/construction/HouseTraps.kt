package content.skill.construction

import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseOubliette.Companion.fallIntoOubliette
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Interpolation.interpolate
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Dungeon traps are hidden until somebody steps on them while challenge mode is on. Agile players can dodge the traps in corridors and junctions,
 * traps in dungeon pits always go off.
 * https://runescape.wiki/w/Dungeon_(player-owned_house)?oldid=3926141
 */
class HouseTraps : Script {
    // 12% chance at level 1, 82% at level 99 - https://oldschool.runescape.wiki/w/Spike_trap
    private val dodgeChance = 30..209

    init {
        moved { from ->
            if (!contains("house_owner") || hasClock("house_trapped") || houseOwner()?.get("house_challenge_mode", false) != true) {
                return@moved
            }
            val pit = pitTrap(tile)
            if (pit != null) {
                if (pitTrap(from) != pit) {
                    springPit(pit)
                }
                return@moved
            }
            val trap = GameObjects.at(tile).firstOrNull { isTrap(it.id.removeSuffix("_hidden")) } ?: return@moved
            start("house_trapped", 15)
            steps.clear()
            strongQueue("house_trap") {
                spring(trap, from)
                stop("house_trapped")
            }
        }
    }

    private fun isTrap(id: String) = id == "spike_trap" || id == "man_trap" || id == "tangle_vine" || id == "marble_trap" || id == "teleport_trap"

    private suspend fun Player.spring(trap: GameObject, from: Tile) {
        val id = trap.id.removeSuffix("_hidden")
        if (trap.id != id) {
            trap.replace(id, collision = false)
        }
        if (Level.success(levels.get(Skill.Agility), dodgeChance)) {
            dodge(id)
            return
        }
        when (id) {
            "spike_trap" -> {
                areaGfx("poh_spike_trap", tile)
                anim("human_spike_trap_hit")
                directHit(random.nextInt(30, 51))
                if (from.distanceTo(tile) == 1) {
                    exactMoveDelay(from)
                }
            }
            "man_trap" -> {
                areaGfx("poh_man_trap", tile)
                areaSound("poh_man_trap", tile)
                anim("human_man_trap_hit")
                directHit(random.nextInt(90, 121))
                delay(2)
            }
            "tangle_vine" -> {
                areaGfx("poh_plant_trap_start", tile)
                areaSound("poh_tanglevine", tile)
                anim("human_plant_trap_hit_start")
                delay(1)
                // About five seconds, less with a higher Agility level. The exact times are guessed
                repeat(interpolate(levels.get(Skill.Agility).coerceIn(1, 99), 8, 3, 1, 99)) {
                    areaGfx("poh_plant_trap_loop", tile)
                    anim("human_plant_trap_hit_loop")
                    delay(1)
                }
                areaGfx("poh_plant_trap_end", tile)
                areaSound("poh_tanglevine_dissappear", tile)
                anim("human_plant_trap_hit_end")
            }
            "marble_trap" -> {
                areaGfx("poh_marble_trap_start", tile)
                areaSound("poh_marbles", tile)
                anim("human_marble_trap_hit")
                levels.drain(Skill.Agility, 3)
                delay(2)
                areaGfx("poh_marble_trap_end", tile)
            }
            "teleport_trap" -> {
                areaSound("poh_teleport", tile)
                teleportAway()
            }
        }
    }

    private fun Player.dodge(trap: String) {
        when (trap) {
            "marble_trap" -> {
                areaSound("poh_marbles_avoid", tile)
                exp(Skill.Agility, 15.0)
            }
            "teleport_trap" -> exp(Skill.Agility, 20.0)
            "man_trap" -> areaSound("poh_man_trap_avoid", tile)
        }
        anim("human_spike_trap_miss")
        message("You manage to avoid the trap.", ChatType.Filter) // TODO proper message
    }

    /**
     * Teleports to the first oubliette built, or back to the start of the dungeon without one
     */
    private fun Player.teleportAway() {
        val owner = houseOwner() ?: return
        val base = houseBase() ?: return
        val ids = owner.houseRoomIds
        val oubliette = ids.indexOf("oubliette")
        if (oubliette != -1) {
            fallIntoOubliette(owner, base, owner.houseRoomPositions[oubliette])
            return
        }
        val stairs = ids.indexOf("dungeon_stairs")
        if (stairs != -1) {
            with(House) { changeFloor(roomZone(base, owner.houseRoomPositions[stairs]).tile.add(2, 2)) }
        }
    }

    /**
     * The trap covering [tile] in a dungeon pit, each is two tiles wide
     */
    private fun pitTrap(tile: Tile): GameObject? {
        for (x in 0..1) {
            for (y in 0..1) {
                return GameObjects.at(tile.add(-x, -y)).firstOrNull { it.id.endsWith("_pit_trap") } ?: continue
            }
        }
        return null
    }

    private fun Player.springPit(trap: GameObject) {
        val row = Rows.getOrNull("house_pit_traps.${trap.id}") ?: return
        trap.anim("dungeon_pit_trap_trigger")
        val range = row.intRange("damage")
        directHit(range.random(random))
        if (random.nextInt(100) < row.int("twice")) {
            directHit(range.random(random))
        }
    }
}
