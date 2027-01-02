package content.minigame.tai_bwo_wannai_cleanup

import content.entity.combat.hit.directHit
import content.entity.combat.inCombat
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.random

/**
 * Broodoo victims are hurt by the cure for whatever killed them: food, antipoison or relicym's balm.
 * https://runescape.wiki/w/Broodoo_victim?oldid=3800522
 */
class BroodooVictims : Script {

    // The most damaging foods: https://x.com/JagexAsh/status/1526879215022395392
    private val fruitAndVegetables = setOf(
        "cabbage", "onion", "raw_potato", "baked_potato", "tomato", "sweetcorn", "cooked_sweetcorn", "banana", "sliced_banana",
        "red_banana", "orange", "orange_chunks", "orange_slices", "lemon", "lemon_chunks", "lemon_slices", "lime", "lime_chunks",
        "lime_slices", "pineapple", "pineapple_chunks", "pineapple_ring", "strawberry", "watermelon", "watermelon_slice",
        "cooking_apple", "papaya_fruit", "peach", "dwellberries", "calquat_fruit", "coconut",
    )

    init {
        itemOnNPCOperate("*", "broodoo_victim_blue") { (target, item, slot) ->
            feed(target, item, slot)
        }

        itemOnNPCOperate("*", "broodoo_victim_green,broodoo_victim_orange") { (target, item, slot) ->
            cure(target, item, slot)
        }

        npcCombatAttack("broodoo_victim_*") { (target, damage) ->
            // TODO unsure how often a victim weakens its target, only seen once in a fight: https://youtu.be/3oqSnGt6UZs?t=342
            if (target !is Player || damage <= 0 || this["broodoo_weakened", false]) {
                return@npcCombatAttack
            }
            this["broodoo_weakened"] = true
            for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Magic, Skill.Ranged)) {
                target.levels.drain(skill, 4)
            }
            target.message("You feel incredibly weakened.")
        }
    }

    private fun Player.feed(victim: NPC, item: Item, slot: Int) {
        val edible = item.def.options.contains("Eat") && item.def.contains("heals")
        val damage = when {
            fruitAndVegetables.contains(item.id) -> 100..350
            edible -> 100..250
            else -> {
                noInterest()
                return
            }
        }
        if (!offer(victim, item, slot, damage, Skill.Cooking)) {
            return
        }
        message("You offer the food to the broodoo victim...")
        message("The entity swiftly takes the food and devours it.")
    }

    private fun Player.cure(victim: NPC, item: Item, slot: Int) {
        // Only doses work, not unfinished potions
        val potion = if (item.id.last().isDigit()) Rows.getOrNull("broodoo_cures.${item.id.substringBeforeLast("_")}") else null
        if (potion == null || !potion.npcList("victims").contains(victim.id)) {
            noInterest()
            return
        }
        if (!offer(victim, item, slot, potion.intRange("damage"), Skill.Herblore)) {
            return
        }
        sound("broodoo_victim_cure")
        message("You offer the ${if (victim.id == "broodoo_victim_green") "poison" else "disease"} cure to the broodoo victim...")
        message("The entity snatches the potion and drinks some.")
    }

    /**
     * Uses up one portion of the [item], experience is a fifth of the damage done
     */
    private fun Player.offer(victim: NPC, item: Item, slot: Int, damage: IntRange, skill: Skill): Boolean {
        val excess = item.def["excess", ""]
        val used = if (excess == "") inventory.remove(slot, item.id) else inventory.replace(slot, item.id, excess)
        if (!used) {
            return false
        }
        val before = victim.levels.get(Skill.Constitution)
        victim.directHit(this, damage.random(random))
        exp(skill, (before - victim.levels.get(Skill.Constitution)) / 5.0)
        if (!victim.inCombat) {
            victim.interactPlayer(this, "Attack")
        }
        return true
    }
}
