package content.skill.constitution

import content.entity.combat.hit.directHit
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.Items
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace

class Eating : Script {

    init {
        itemOption("Eat", handler = ::consume)
        itemOption("Drink", handler = ::consume)
        itemOption("Heal", handler = ::consume)
    }

    fun consume(player: Player, it: ItemOption) {
        val (item, slot, _, option) = it
        if (!item.def.contains("heals") && !item.def.contains("excess")) {
            return
        }
        val drink = option == "Drink"
        val blocked: String? = player[if (drink) "no_drinks_message" else "no_food_message"]
        if (blocked != null) {
            player.message(blocked)
            return
        }
        val combo = item.def.contains("combo")
        val delay = when {
            combo -> "combo_delay"
            drink -> "drink_delay"
            else -> "food_delay"
        }
        val defaultEatTicks = when {
            combo -> 1
            drink -> 2
            else -> 3
        }
        val eatTicks = item.def["eat_delay", defaultEatTicks]
        if (eatTicks > 0) {
            if (player.hasClock(delay)) {
                return
            }
            player.start(delay, eatTicks)
        }
        val attackTicks = item.def["attack_delay", if (drink) 0 else 3]
        val actionRemaining = player.remaining("action_delay")
        if (actionRemaining > 0 && attackTicks > 0) {
            player.start("action_delay", actionRemaining + attackTicks)
        }
        if (!Items.consumable(player, item)) {
            return
        }
        val replacement = item.def["excess", ""]
        val message = item.def["eat_message", "null"]
        val smash = player["vial_smashing", false] && replacement == "vial"
        if (replacement.isEmpty() || smash) {
            player.inventory.remove(slot, item.id)
        } else {
            player.inventory.replace(slot, item.id, replacement)
        }
        player.anim("eat_drink")
        if (message != "null" && message.isNotBlank()) {
            player.message(message, ChatType.Filter)
        } else if (message == "null") {
            player.message("You ${if (drink) "drink" else "eat"} the ${item.def.name.lowercase()}.", ChatType.Filter)
        }
        player.sound(if (drink) "drink" else "eat")
        Items.consume(player, item, slot)
        if (smash) {
            player.message("You quickly smash the empty vial using the trick a Barbarian taught you.", ChatType.Filter)
        }
        val range: IntRange = item.def.getOrNull("heals") ?: return
        val amount = range.random()
        if (amount <= 0) {
            return
        }
        if (item.def.contains(Params.DUNGEONEERING)) {
            player.directHit(amount, "healed")
        } else if (player.levels.restore(Skill.Constitution, amount) > 0) {
            player["om_nom_nom_nom_task"] = true
        }
    }
}
