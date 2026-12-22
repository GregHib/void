package content.skill.dungeoneering

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.random

/**
 * Rates and timings were measured from packet recordings of solo dungeons.
 */
class DungeonFishing : Script {

    init {
        objectOperate("Fish", "rand_fishing_resource_*") { (target) ->
            fish(target)
        }
    }

    private suspend fun Player.fish(target: GameObject) {
        val row = Rows.getOrNull("dungeon_fishing.${target.id}") ?: return
        val dungeon = dungeonMap ?: return
        closeDialogue()
        if (!canFish(row)) {
            return
        }
        message("You cast out your line.", ChatType.Filter)
        message("You attempt to catch a fish.", ChatType.Filter)
        face(target)
        anim("fish_fishing_rod")
        while (true) {
            pause(ROLL_TICKS)
            // Another party member could have depleted it
            if (!GameObjects.contains(target) || !canFish(row)) {
                break
            }
            // Attempts are shared and kept when a player stops part way through
            // TODO do larger parties get more attempts per spot? Only solo dungeons were recorded
            val remaining = dungeon.fishingAttempts.getOrDefault(target.tile, ATTEMPTS) - 1
            dungeon.fishingAttempts[target.tile] = remaining
            // The last attempt always succeeds
            if ((remaining <= 0 || success(row)) && !catch(row)) {
                break
            }
            if (remaining <= 0) {
                message("You have depleted this resource.", ChatType.Filter)
                deplete(target)
                break
            }
            anim("fish_rod") // TODO confirm animations for this revision, the recordings are from RS3
        }
        clearAnim()
    }

    private fun Player.canFish(row: RowDefinition): Boolean {
        // TODO proper message, the lack of a level was never recorded
        if (!has(Skill.Fishing, row.int("level"), true)) {
            return false
        }
        // TODO can the rod be used from the toolkit or while equipped?
        if (!inventory.contains("fly_fishing_rod_dungeoneering")) {
            message("You need a fly fishing rod to catch these fish.") // TODO proper message
            return false
        }
        if (!inventory.contains("feather_dungeoneering")) {
            message("<red>You need feathers to lure any fish here.")
            return false
        }
        // Using the last feather frees up a slot
        if (inventory.isFull() && inventory.count("feather_dungeoneering") > 1) {
            message("Your inventory is too full to hold any more fish.") // TODO proper message
            return false
        }
        return true
    }

    private fun Player.success(row: RowDefinition): Boolean {
        // TODO confirm the increase per level, only spots 0, 1, 9 and 10 levels below the player were recorded
        val levels = levels.get(Skill.Fishing) - row.int("level")
        val chance = (CHANCE + levels * CHANCE_PER_LEVEL).coerceAtMost(MAX_CHANCE)
        return random.nextInt(1000) < chance
    }

    private fun Player.catch(row: RowDefinition): Boolean {
        inventory.transaction {
            remove("feather_dungeoneering")
            add(row.item("fish"))
        }
        if (inventory.transaction.error != TransactionError.None) {
            return false
        }
        message("You catch a fish.", ChatType.Filter)
        exp(Skill.Fishing, row.int("xp") / 10.0)
        return true
    }

    private fun deplete(target: GameObject) {
        target.remove()
        // Removing the spot restores the placeholder it was spawned over
        GameObjects.findOrNull(target.tile, "rand_fishing_resource")?.remove()
    }

    companion object {
        private const val ROLL_TICKS = 2
        private const val ATTEMPTS = 14

        /**
         * Chances are out of 1000
         */
        private const val CHANCE = 620
        private const val CHANCE_PER_LEVEL = 28
        private const val MAX_CHANCE = 857
    }
}
