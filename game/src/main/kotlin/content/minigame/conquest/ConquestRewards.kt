package content.minigame.conquest

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

/**
 * Exchanging Void Knight Commendations for experience, equipment and charms (interface 1011).
 * The interface shows the costs, rates and requirements itself from the commendations varbit and skill levels.
 */
class ConquestRewards : Script {

    init {
        npcOperate("Exchange", "knight_dorian_pest_control,captain_ethar_pest_control") {
            openRewards()
        }

        interfaceOption("Experience", "conquest_rewards:tab_experience_*") {
            showPage("experience")
        }

        interfaceOption("Equipment", "conquest_rewards:tab_equipment_*") {
            showPage("equipment")
        }

        interfaceOption("Consumables", "conquest_rewards:tab_consumables_*") {
            showPage("consumables")
        }

        interfaceOption("Exchange-1", "conquest_rewards:*") {
            exchange(it.component.substringBeforeLast("_"), 1)
        }

        interfaceOption("Exchange-10", "conquest_rewards:*") {
            exchange(it.component.substringBeforeLast("_"), 10)
        }

        interfaceOption("Exchange-100", "conquest_rewards:*") {
            exchange(it.component.substringBeforeLast("_"), 100)
        }

        interfaceOption("Exchange-All", "conquest_rewards:*") {
            val reward = it.component.substringBeforeLast("_")
            exchange(reward, get("commendations", 0) / Rows.get("conquest_rewards.$reward").int("cost"))
        }

        interfaceOption("Exchange", "conquest_rewards:*") {
            confirm(it.component)
        }

        interfaceOption("Yes", "conquest_rewards:confirm_yes") {
            interfaces.sendVisibility("conquest_rewards", "confirm_layer", false)
            val reward: String = remove("conquest_reward") ?: return@interfaceOption
            exchange(reward, 1)
        }

        interfaceOption("No", "conquest_rewards:confirm_no") {
            interfaces.sendVisibility("conquest_rewards", "confirm_layer", false)
            clear("conquest_reward")
        }
    }

    private fun Player.confirm(reward: String) {
        val row = Rows.getOrNull("conquest_rewards.$reward") ?: return
        val item = row.itemOrNull("item")
        if (item == null) {
            message("Packs are not available yet.") // TODO herb, mineral and seed pack contents are unknown
            return
        }
        if (!canExchange(reward, row.int("cost"))) {
            return
        }
        set("conquest_reward", reward)
        val name = ItemDefinitions.get(item).name
        interfaces.sendText("conquest_rewards", "confirm_text", "Are you sure you wish to exchange ${row.int("cost")} Commendations in return for a $name?")
        interfaces.sendVisibility("conquest_rewards", "confirm_layer", true)
    }

    private fun Player.exchange(reward: String, amount: Int) {
        val row = Rows.getOrNull("conquest_rewards.$reward") ?: return
        if (amount <= 0) {
            message("You don't have enough Commendations.") // TODO proper message
            return
        }
        val cost = row.int("cost") * amount
        if (!canExchange(reward, cost)) {
            return
        }
        val skill = row.skillOrNull("skill")
        val item = row.itemOrNull("item")
        when {
            item != null -> {
                if (!inventory.add(item, amount)) {
                    message("You don't have enough inventory space.") // TODO proper message
                    return
                }
                dec("commendations", cost)
            }
            skill != null -> {
                if (levels.getMax(skill) < 25) {
                    message("You need a ${skill.name} level of 25 to exchange Commendations for experience.") // TODO proper message
                    return
                }
                dec("commendations", cost)
                val level = levels.getMax(skill)
                exp(skill, (row.int("rate") * (level * level / 600) * amount).toDouble())
            }
        }
    }

    private fun Player.canExchange(reward: String, cost: Int): Boolean {
        if (get("commendations", 0) < cost) {
            message("You don't have enough Commendations.") // TODO proper message
            return false
        }
        val row = Rows.get("conquest_rewards.$reward")
        if (row.boolOrNull("void_equipment") == true && (combat.any { levels.getMax(it) < 42 } || levels.getMax(Skill.Prayer) < 22)) {
            message("You must have level 42 Attack, Strength, Defence, Constitution, Ranged and Magic, as well as level 22 Prayer, before you can exchange Commendations for Void Knight equipment.")
            return false
        }
        val ranking = row.intOrNull("ranking") ?: 0
        if (get("conquest_ranking", 1000) < ranking) {
            message("You need a Conquest ranking of $ranking to exchange Commendations for that.") // TODO proper message
            return false
        }
        return true
    }

    companion object {
        fun Player.openRewards() {
            open("conquest_rewards")
            clear("conquest_reward")
            showPage("experience")
            interfaces.sendVisibility("conquest_rewards", "confirm_layer", false)
        }

        private fun Player.showPage(page: String) {
            interfaces.sendVisibility("conquest_rewards", "experience_page", page == "experience")
            interfaces.sendVisibility("conquest_rewards", "equipment_page", page == "equipment")
            interfaces.sendVisibility("conquest_rewards", "consumables_page", page == "consumables")
        }

        private val combat = listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Ranged, Skill.Magic)
    }
}
