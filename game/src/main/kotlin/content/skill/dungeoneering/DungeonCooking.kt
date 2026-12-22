package content.skill.dungeoneering

import content.entity.player.dialogue.type.makeAmount
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.type.random

/**
 * Rates and timings were measured from packet recordings.
 */
class DungeonCooking : Script {

    init {
        itemOnObjectOperate(Tables.get("dungeon_cooking").rows().joinToString(",") { it.rowId }, "rand_fire_*,rand_range_lit_*") { (target, item) ->
            val row = Rows.getOrNull("dungeon_cooking.${item.id}") ?: return@itemOnObjectOperate
            if (!has(Skill.Cooking, row.int("level"), true)) { // TODO proper message
                return@itemOnObjectOperate
            }
            var amount = inventory.count(item.id)
            if (amount > 1) {
                amount = makeAmount(listOf(item.id), type = "Cook", maximum = amount, text = "How many would you like to cook?").second
            }
            closeDialogue()
            cook(row, item, amount, target)
        }
    }

    private fun Player.cook(row: RowDefinition, item: Item, count: Int, target: GameObject) {
        if (count <= 0) {
            return
        }
        if (!GameObjects.contains(target)) {
            message("You do not have a fire in which to cook this.")
            return
        }
        if (!has(Skill.Cooking, row.int("level"), true)) {
            return
        }
        val cooked = success(row, target)
        if (!inventory.replace(item.id, row.item(if (cooked) "cooked" else "burnt"))) {
            return
        }
        face(target)
        anim(if (target.id.startsWith("rand_range_lit_")) "dungeon_range_light" else "cook_fire")
        sound("cook")
        val name = item.def.name.lowercase().removePrefix("raw ")
        if (cooked) {
            message("You cook the $name.", ChatType.Filter)
            exp(Skill.Cooking, row.int("xp") / 10.0)
        } else {
            message("You accidentally burn the $name.", ChatType.Filter)
        }
        weakQueue("cooking", COOK_TICKS) {
            cook(row, item, count - 1, target)
        }
    }

    private fun Player.success(row: RowDefinition, target: GameObject): Boolean {
        val levels = levels.get(Skill.Cooking) - row.int("level")
        var chance = (CHANCE + levels * CHANCE_PER_LEVEL).coerceAtMost(MAX_CHANCE)
        // Fires made from lower tier branches than the food burn more
        val heat = target.id.removePrefix("rand_fire_").removePrefix("rand_range_lit_").substringBefore("_").toInt()
        chance -= (row.int("tier") - heat).coerceAtLeast(0) * CHANCE_PER_TIER
        // TODO confirm range chances, only recorded at level 99 (379 of 396) so the bonus at lower
        //  levels and whether the tier of the branches matters are both assumed to match fires
        if (target.id.startsWith("rand_range_lit_")) {
            chance += RANGE_CHANCE
        }
        return random.nextInt(1000) < chance
    }

    companion object {
        private const val COOK_TICKS = 2

        /**
         * Chances are out of 1000
         */
        private const val CHANCE = 551
        private const val CHANCE_PER_LEVEL = 26
        private const val MAX_CHANCE = 807
        private const val CHANCE_PER_TIER = 26
        private const val RANGE_CHANCE = 150
    }
}
