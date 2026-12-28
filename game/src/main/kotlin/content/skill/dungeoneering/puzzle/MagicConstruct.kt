package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.type.choice
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Repair a broken construct with parts carved from magic stone, then charge it to open the rune doors
 */
class MagicConstruct : Script {

    init {
        objectOperate("Take", "bc_crate_*") {
            if (!inventory.add("lump_of_stone_magical_construct")) {
                message("You don't have enough inventory space.") // TODO proper message
                return@objectOperate
            }
            anim("take")
            message("You take a lump of magic stone from the crate.")
        }

        itemOption("Carve", "lump_of_stone_magical_construct") { (_, slot) ->
            carve(slot)
        }

        itemOption("Imbue", "spare_construct_*_u") { (item, slot) ->
            if (inventory.replace(slot, item.id, item.id.removeSuffix("_u"))) {
                anim("enchant_ring")
                message("You imbue the construct part with rune energy.")
            }
        }

        npcOperate("Repair", "rand_bc_golem_broken_*") { (target) ->
            val needed = target.id.removePrefix("rand_bc_golem_broken_")
            val held = parts.filter { inventory.contains("spare_construct_$it") }
            val part = if (needed in held) needed else held.firstOrNull()
            if (part == null) {
                message("You need some construct parts to attempt a repair.")
                return@npcOperate
            }
            repair(target, part)
        }

        itemOnNPCOperate("spare_construct_arm,spare_construct_leg,spare_construct_head", "rand_bc_golem_broken_*") { (target, item) ->
            repair(target, item.id.removePrefix("spare_construct_"))
        }

        npcOperate("Charge", "rand_bc_golem_dormant") { (target) ->
            charge(target)
        }
    }

    private suspend fun Player.carve(slot: Int) {
        val index = choice(listOf("Arm", "Leg", "Head"), "What would you like to carve?") // TODO proper message
        val part = parts.getOrNull(index - 1) ?: return
        if (!inventory.replace(slot, "lump_of_stone_magical_construct", "spare_construct_${part}_u")) {
            return
        }
        anim("puzzle_carve")
        message("You carve the block into a part of the stone construct.")
    }

    private fun Player.repair(golem: NPC, part: String) {
        if (golem.transform.isNotBlank()) {
            return
        }
        if (part != golem.id.removePrefix("rand_bc_golem_broken_")) {
            message("You try to force the part in, but it doesn't fit!")
            anim("puzzle_shock_front")
            puzzleDamage(30..35)
            return
        }
        if (!inventory.remove("spare_construct_$part")) {
            return
        }
        anim("take")
        message("You attach the missing part to the construct.")
        golem.transform("rand_bc_golem_dormant")
    }

    private fun Player.charge(golem: NPC) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(golem.tile) ?: return
        if (room.solved || room.state != DORMANT || golem.transform != "rand_bc_golem_dormant") {
            return
        }
        room.state = CHARGING
        anim("magic_construct_charge")
        message("You charge the construct with magical energy and it springs to life.")
        dungeon.queue(room, "magic_construct", 4) {
            activate(dungeon, room, golem)
        }
    }

    private fun activate(dungeon: DungeonMap, room: DungeonRoom, golem: NPC) {
        golem.transform("magic_construct_dungeoneering")
        dungeon.queue(room, "magic_construct_cast", 1) {
            golem.anim("magic_construct_cast")
        }
        dungeon.queue(room, "magic_construct_walk", 7) {
            golem.walkTo(dungeon.tile(room, 12, 3, size = 2), noCollision = true)
        }
        val doors = room.objects(dungeon, "bc_runedoor_").distinct()
        val groups = order.map { (_, positions) ->
            val tiles = positions.map { (x, y) -> dungeon.tile(room, x, y) }
            doors.filter { door -> covered(door).any { it in tiles } }
        }
        // Never leave a door closed even if it isn't where expected
        val unmatched = doors - groups.flatten().toSet()
        for ((index, group) in groups.withIndex()) {
            val last = index == groups.lastIndex
            dungeon.queue(room, "magic_construct_open_$index", order[index].first) {
                open(dungeon, room, index, if (last) group + unmatched else group, last)
            }
        }
    }

    private fun open(dungeon: DungeonMap, room: DungeonRoom, index: Int, doors: List<GameObject>, last: Boolean) {
        for (door in doors) {
            for (tile in covered(door)) {
                areaGfx("magic_construct_cast", tile)
            }
            door.anim("rune_door_open")
        }
        dungeon.queue(room, "magic_construct_remove_$index", 7) {
            for (door in doors) {
                door.remove()
            }
            if (last) {
                room.solve(dungeon)
            }
        }
    }

    private fun covered(door: GameObject): List<Tile> = (0 until door.width).flatMap { x -> (0 until door.height).map { y -> door.tile.add(x, y) } }

    private val parts = listOf("arm", "leg", "head")

    /**
     * Ticks after the construct becomes active that the doors at each position open
     */
    private val order = listOf(
        2 to listOf(9 to 3, 3 to 6),
        3 to listOf(11 to 6, 3 to 9),
        5 to listOf(11 to 9, 6 to 11),
        7 to listOf(9 to 11),
    )

    companion object {
        private const val DORMANT = 0
        private const val CHARGING = 1

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val broken = listOf("arm", "leg", "head").random(random)
            NPCs.add("rand_bc_golem_broken_$broken", dungeon.tile(room, 3, 3, size = 2))
        }
    }
}
