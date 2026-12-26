package content.achievement

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Idle
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Option for an area's taskmaster who hands out the rewards of [sets], easiest first.
 */
fun ChoiceOption.tasks(vararg sets: String) = option<Quiz>("I'd like to talk about Tasks.") {
    // TODO proper message
    taskMaster(*sets)
}

suspend fun Player.taskMaster(vararg sets: String, options: ChoiceOption.() -> Unit = {}) {
    choice {
        option<Quiz>("Tell me about the Task System.") {
            npc<Idle>("Well, the Task System is a potent method of guiding yourself to useful things to do around the world.")
            npc<Neutral>("If you complete every Task of a difficulty in this area's set, come and see me to claim your reward.") // TODO proper message
        }
        option<Happy>("Can I claim any rewards from you?") {
            claimTaskRewards(*sets)
        }
        for (toggle in Tables.get("task_toggles").rows()) {
            if (hasTaskReward(toggle.string("required")) && toggle.stringList("taskmasters").any { it in sets }) {
                toggleOption(this@taskMaster, toggle)
            }
        }
        options()
        option<Idle>("Sorry, I was just leaving.")
    }
}

/**
 * Option to swap where a teleport goes
 */
private fun ChoiceOption.toggleOption(player: Player, toggle: RowDefinition) {
    val changed = player["${toggle.rowId}_toggled", false]
    val name = toggle.rowId.toLowerSpaceCase().replaceFirstChar { it.uppercase() }
    val destination = toggle.string(if (changed) "place" else "other")
    option<Quiz>("Can you change my $name to $destination?") {
        // TODO proper message
        player["${toggle.rowId}_toggled"] = !changed
        npc<Happy>("Of course. It will take you to $destination from now on.") // TODO proper message
    }
}

suspend fun Player.claimTaskRewards(vararg sets: String) {
    for (set in sets) {
        if (hasTaskReward(set)) {
            continue
        }
        val reward = Rows.get("task_rewards.$set")
        if (!Tasks.setCompleted(this, reward.int("area"), reward.int("difficulty"))) {
            break
        }
        claimTaskReward(set, reward)
        return
    }
    // Whoever is asked, a lost reward is replaced with the best one earned in the area
    val area = Rows.get("task_rewards.${sets.first()}").int("area")
    val last = Tables.get("task_rewards").rows().filter { it.int("area") == area && hasTaskReward(it.rowId) }.maxByOrNull { it.int("difficulty") }
    if (last != null && replaceTaskReward(last)) {
        return
    }
    npc<Neutral>("Sorry, you're not owed any achievement rewards at the moment. Look at your Achievement System for things to do to earn more.")
}

private suspend fun Player.claimTaskReward(set: String, reward: RowDefinition) {
    val previous = reward.stringOrNull("previous")
    if (previous != null && !hasTaskReward(previous)) {
        npc<Neutral>("You'll need to claim the reward for the easier Tasks first. Speak to ${Rows.get("task_rewards.$previous").string("taskmaster")}.") // TODO proper message
        return
    }
    val upgrade = if (previous == null) null else Rows.get("task_rewards.$previous").item("item")
    if (upgrade != null && !inventory.contains(upgrade)) {
        npc<Neutral>("You'll need to have your previous reward with you so that I can upgrade it.") // TODO proper message
        return
    }
    val item = reward.item("item")
    val claimed = inventory.transaction {
        if (upgrade != null) {
            remove(upgrade)
        }
        add(item)
        for (lamp in reward.itemList("lamps")) {
            add(lamp)
        }
    }
    if (!claimed) {
        npc<Neutral>("You don't seem to have space, speak to me again when you have more free spaces in your inventory.") // TODO proper message
        return
    }
    addVarbit("task_rewards_claimed", set)
    for (line in reward.stringList("speech")) {
        npc<Happy>(line)
    }
    item(item, "You receive your reward for completing the Tasks.") // TODO proper message
    player<Happy>("Thanks very much.")
    npc<Neutral>("If you should lose it, come back to see me and I'm sure I'll have another.")
}

/**
 * Hands out another of the [reward] item when neither it nor an upgraded version is owned.
 */
private suspend fun Player.replaceTaskReward(reward: RowDefinition): Boolean {
    val item = reward.item("item")
    val name = item.dropLast(1)
    if ((1..4).any { ownsItem("$name$it") }) {
        return false
    }
    player<Sad>("I seem to have lost my reward...") // TODO proper message
    if (!inventory.add(item)) {
        npc<Neutral>("You don't seem to have space for another one.") // TODO proper message
        return true
    }
    npc<Neutral>("Here's your replacement. Please be more careful.")
    return true
}
