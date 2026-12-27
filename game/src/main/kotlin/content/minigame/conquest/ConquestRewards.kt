package content.minigame.conquest

import content.quest.questCompleted
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.type.random

/**
 * Exchanging Void Knight Commendations for experience, equipment and charms (interface 1011).
 * The interface shows the costs, rates and requirements itself from the commendations varbit and skill levels.
 */
class ConquestRewards : Script {

    init {
        npcOperate("Exchange", "knight_dorian_pest_control,captain_ethar_pest_control") {
            open("conquest_rewards")
        }

        interfaceOpened("conquest_rewards") {
            clear("conquest_reward")
            showPage("experience")
            interfaces.sendVisibility("conquest_rewards", "confirm_layer", false)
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
        if (!canExchange(reward, row.int("cost"))) {
            return
        }
        set("conquest_reward", reward)
        val name = if (item == null) reward.toSentenceCase() else ItemDefinitions.get(item).name
        interfaces.sendText("conquest_rewards", "confirm_text", "Are you sure you wish to exchange ${row.int("cost")} Commendations in return for a $name?")
        interfaces.sendVisibility("conquest_rewards", "confirm_layer", true)
    }

    private fun Player.exchange(reward: String, amount: Int) {
        val row = Rows.getOrNull("conquest_rewards.$reward") ?: return
        if (amount <= 0) {
            message("You don't have enough Commendations.") // Guessed wording
            return
        }
        val cost = row.int("cost") * amount
        if (!canExchange(reward, cost)) {
            return
        }
        val skill = row.skillOrNull("skill")
        val item = row.itemOrNull("item")
        when {
            reward.endsWith("_pack") -> {
                if (!inventory.transaction { pack(reward).forEach { (id, count) -> add(id, count) } }) {
                    message("You don't have enough inventory space.") // Guessed wording
                    return
                }
                dec("commendations", cost)
            }
            item != null -> {
                if (!inventory.add(item, amount)) {
                    message("You don't have enough inventory space.") // Guessed wording
                    return
                }
                dec("commendations", cost)
                // Only seen for the deflector, the article and plural are guessed for the rest
                val name = ItemDefinitions.get(item).name
                message("You exchange $cost Commendations for ${if (amount == 1) "a $name" else "$amount ${name.plural(amount)}"}.")
            }
            skill != null -> {
                dec("commendations", cost)
                val level = levels.getMax(skill)
                // Spending 10 or 100 at once is worth 1% or 10% more
                val bonus = when {
                    amount >= 100 -> 1.1
                    amount >= 10 -> 1.01
                    else -> 1.0
                }
                exp(skill, row.int("rate") * (level * level / 600) * amount * bonus)
            }
        }
    }

    /**
     * Items and amounts in one [pack]
     */
    private fun pack(pack: String): List<Pair<String, Int>> {
        val rows = Tables.get("conquest_packs").rows().filter { it.string("pack") == pack }
        if (pack != "seed_pack") {
            return rows.map { it.item("item") to random.nextInt(it.int("min"), it.int("max") + 1) }
        }
        val total = rows.sumOf { it.int("weight") }
        return List(3) {
            var roll = random.nextInt(total)
            val row = rows.first { row ->
                roll -= row.int("weight")
                roll < 0
            }
            row.item("item") to row.int("min")
        }
    }

    private fun Player.canExchange(reward: String, cost: Int): Boolean {
        if (get("commendations", 0) < cost) {
            message("You don't have enough Commendations.") // Guessed wording
            return false
        }
        val row = Rows.get("conquest_rewards.$reward")
        val skill = row.skillOrNull("skill")
        if (skill != null && levels.getMax(skill) < 25) {
            message("You need a ${skill.name} level of at least 25 to exchange Commendations for that.") // Guessed wording
            return false
        }
        if (reward in charms && !questCompleted("wolf_whistle")) {
            message("You must have completed Wolf Whistle to exchange Commendations for charms.") // Guessed wording
            return false
        }
        val combat = listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Ranged, Skill.Magic)
        if (row.boolOrNull("void_equipment") == true && (combat.any { levels.getMax(it) < 42 } || levels.getMax(Skill.Prayer) < 22)) {
            message("You must have level 42 Attack, Strength, Defence, Constitution, Ranged and Magic, as well as level 22 Prayer, before you can exchange Commendations for Void Knight equipment.")
            return false
        }
        val ranking = row.intOrNull("ranking") ?: 0
        if (get("conquest_ranking", 1000) < ranking) {
            message("You must have a Conquest ranking of at least $ranking in order to exchange Commendations for a Void Knight deflector.")
            return false
        }
        return true
    }

    private val charms = setOf("spinner", "torcher", "ravager", "shifter")

    private fun Player.showPage(page: String) {
        interfaces.sendVisibility("conquest_rewards", "experience_page", page == "experience")
        interfaces.sendVisibility("conquest_rewards", "equipment_page", page == "equipment")
        interfaces.sendVisibility("conquest_rewards", "consumables_page", page == "consumables")
    }
}
