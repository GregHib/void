package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.type.Direction

/**
 * Make a climbing hook to secure a tightrope across a chasm
 */
class GrappleTightrope : Script {

    init {
        // TODO skill requirements
        objectOperate("Plunder", "tightrope_plant_fibre_crate_*") {
            take("meatcorn", "You take a meatcorn plant.")
        }

        objectOperate("Retrieve", "tightrope_broken_grapple_crate_*") {
            take("broken_climbing_hook_head", "You retrieve a broken climbing hook head from the crate.")
        }

        objectOperate("Smith", "tightrope_anvil_*") {
            repair()
        }

        itemOnObjectOperate("broken_climbing_hook_head", "tightrope_anvil_*") {
            repair()
        }

        itemOnItem("broken_climbing_hook_head", "meatcorn,meatcorn_rope") { _, _ ->
            message("You need an anvil to repair the broken climbing hook head.")
        }

        objectOperate("Spin", "dungeoneering_spinning_wheel_*") {
            spin()
        }

        itemOnObjectOperate("meatcorn", "dungeoneering_spinning_wheel_*") {
            spin()
        }

        objectOperate("Grapple", "tightrope_chasm_edges_*") { (target) ->
            grapple(target)
        }

        itemOnObjectOperate("climbing_hook", "tightrope_chasm_edges_*") { (target) ->
            grapple(target)
        }

        objectOperate("Walk-the", "tightrope_chasm_edges_grappled_*") { (target) ->
            cross(target)
        }

        objectOperate("Cross-the", "tightrope_chasm_edges_bridged_*") { (target) ->
            cross(target)
        }
    }

    private fun Player.take(item: String, message: String) {
        if (!inventory.add(item)) {
            message("You don't have enough inventory space.") // TODO proper message
            return
        }
        anim("take")
        message(message)
    }

    private suspend fun Player.repair() {
        if (!inventory.contains("broken_climbing_hook_head")) {
            message("You don't have anything to repair.") // TODO proper message
            return
        }
        anim("smith_item")
        delay(4)
        if (inventory.replace("broken_climbing_hook_head", "climbing_hook_head")) {
            message("You repair the climbing hook head.")
        }
    }

    private suspend fun Player.spin() {
        if (!inventory.contains("meatcorn")) {
            message("You don't have anything to spin.") // TODO proper message
            return
        }
        anim("spin_meatcorn")
        delay(2)
        if (inventory.replace("meatcorn", "meatcorn_rope")) {
            message("You spin the plant fibres into rope.")
        }
    }

    private suspend fun Player.grapple(target: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(target.tile) ?: return
        if (room.state != UNSECURED) {
            return
        }
        if (!inventory.remove("climbing_hook")) {
            message("You need something to grapple the chasm with.") // TODO proper message
            return
        }
        room.state = SECURED
        face(target)
        anim("throw_climbing_hook")
        gfx("throw_climbing_hook")
        message("You throw the climbing hook across the chasm and secure it tightly.")
        val id = target.id
        val grappled = target.replace(id.replace("edges", "edges_grappled"))
        dungeon.queue(room, "tightrope", 8) {
            grappled.replace(id.replace("edges", "edges_bridged"))
        }
        delay(2)
    }

    private suspend fun Player.cross(target: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(target.tile) ?: return
        val horizontal = target.width > target.height
        val near = target.nearestTo(tile)
        val far = when {
            horizontal && near.x == target.x -> target.tile.addX(target.width - 1)
            horizontal && near.x == target.x + target.width - 1 -> target.tile
            !horizontal && near.y == target.y -> target.tile.addY(target.height - 1)
            !horizontal && near.y == target.y + target.height - 1 -> target.tile
            else -> return
        }
        if (tile != near) {
            walkOverDelay(near)
        }
        message("You cross the tightrope.")
        anim("cross_grapple_tightrope")
        exactMoveDelay(far, delay = 114, direction = far.delta(near).toDirection())
        if (room.state == SECURED) {
            room.state = CROSSED
            room.message(dungeon, "Everyone can now cross the tightrope.")
        }
    }

    companion object {
        private const val UNSECURED = 0
        private const val SECURED = 1
        private const val CROSSED = 2

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            // The wheel in one of the frozen rooms is facing the wall and can't be reached
            val wheel = room.objects(dungeon, "dungeoneering_spinning_wheel_").firstOrNull() ?: return
            val front = wheel.tile.add(Direction.westClockwise[wheel.rotation])
            if (Collisions.check(front, CollisionFlag.FLOOR)) {
                wheel.replace(wheel.id, rotation = (wheel.rotation + 2) and 0x3)
            }
        }
    }
}
