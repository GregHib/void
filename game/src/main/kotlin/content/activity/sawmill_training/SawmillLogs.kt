package content.activity.sawmill_training

import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Logs go from the stacks into the hopper and come out as planks.
 * Speeds and messages: https://www.youtube.com/watch?v=tRyF-mmPLJc&t=136
 */
class SawmillLogs : Script {

    init {
        objectOperate("Take-logs(many)", "sawmill_log_stack") {
            takeLogs(Int.MAX_VALUE)
        }

        objectOperate("Take-log", "sawmill_log_stack") {
            takeLogs(1)
        }

        objectOperate("Return-logs", "sawmill_log_stack") {
            returnLogs()
        }

        itemOnObjectOperate("logs", "sawmill_log_stack") {
            returnLogs()
        }

        objectOperate("Load-logs(many)", "sawmill_hopper") { (target) ->
            loadLogs(target, Int.MAX_VALUE)
        }

        objectOperate("Load-log", "sawmill_hopper") { (target) ->
            loadLogs(target, 1)
        }

        itemOnObjectOperate("logs", "sawmill_hopper") { (target) ->
            loadLogs(target, Int.MAX_VALUE)
        }

        objectOperate("Take-plank(many)", "sawmill_plank_stack_*") {
            takePlanks(Int.MAX_VALUE)
        }

        objectOperate("Take-plank", "sawmill_plank_stack_*") {
            takePlanks(1)
        }

        objectOperate("Take-saw", "sawmill_saw_crate") {
            if (inventory.add("saw")) {
                message("In the crate you find a saw.")
            } else {
                // Line from another server, not found in a recording
                message("This crate is full of saws, but you don't have enough space to take one.")
            }
        }
    }

    private suspend fun Player.takeLogs(amount: Int) {
        if (!hasJob()) {
            return
        }
        if (inventory.isFull()) {
            message("Your inventory is full.")
            return
        }
        message(if (amount == 1) "You select a suitable log from the pile." else "You start selecting suitable logs from the pile.")
        var remaining = amount
        while (remaining-- > 0) {
            anim("sawmill_pick_up")
            pause(2)
            if (!inventory.add("logs") || remaining > 0 && inventory.isFull()) {
                message("Your inventory is full.")
                return
            }
        }
    }

    private suspend fun Player.returnLogs() {
        if (inventory.remove("logs", inventory.count("logs"))) {
            statement("You throw the logs back onto the pile.") // Line from another server, not found in a recording
        } else {
            message("You don't have any logs to return.") // TODO proper message
        }
    }

    private suspend fun Player.loadLogs(hopper: GameObject, amount: Int) {
        if (!hasJob()) {
            return
        }
        var remaining = amount
        while (remaining-- > 0) {
            if (!inventory.contains("logs")) {
                message("You have no logs to put on the conveyor belt.")
                return
            }
            if (get("sawmill_planks", 0) + PLANKS_PER_LOG > MAX_PLANKS) {
                message("The conveyor belt is full.") // Line from another server, not found in a recording
                return
            }
            anim("sawmill_load_hopper")
            hopper.anim("sawmill_hopper_logs")
            runConveyorBelt()
            pause(2)
            if (inventory.remove("logs")) {
                inc("sawmill_planks", PLANKS_PER_LOG)
            }
        }
    }

    /**
     * Sends a log down the belt unless there's one on it, starting over would make that one vanish.
     */
    private fun runConveyorBelt() {
        if (GameLoop.tick < World["sawmill_conveyor_belt_free", 0]) {
            return
        }
        World["sawmill_conveyor_belt_free"] = GameLoop.tick + 6
        GameObjects.findOrNull(conveyorBelt, "sawmill_conveyor_belt")?.anim("sawmill_conveyor_logs")
    }

    private suspend fun Player.takePlanks(amount: Int) {
        if (!hasJob()) {
            return
        }
        var remaining = amount
        while (remaining-- > 0 && get("sawmill_planks", 0) > 0) {
            if (inventory.isFull()) {
                message("Your inventory is full.")
                return
            }
            anim("sawmill_pick_up")
            pause(1)
            if (inventory.add("plank_2")) {
                dec("sawmill_planks")
            }
        }
    }

    private suspend fun Player.hasJob(): Boolean {
        if (get("sawmill_job", false)) {
            return true
        }
        // Line from another server, not found in a recording
        statement("You should get a job from the job board first.")
        return false
    }

    companion object {
        private val conveyorBelt = Tile(3324, 3496)
        private const val PLANKS_PER_LOG = 2
        private const val MAX_PLANKS = 126
    }
}
