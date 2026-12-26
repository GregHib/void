package content.skill.fletching

import content.achievement.Tasks
import content.entity.player.dialogue.type.makeAmount
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.queue.weakQueue

class FletchUnfinished : Script {

    init {
        itemOnItem("knife", "*logs*") { _, toItem ->
            fletchLogDialog(toItem.id)
        }
    }
}

/**
 * Opens the "What would you like to fletch?" make-menu for [logId] and produces the chosen unfinished
 * item. [hasTool] is re-checked before every cut - a knife by default; the beaver additionally counts
 * as a knife while it's actively cutting. [onMissingTool] fires (and fletching stops) when a cut can't
 * proceed. [animate] plays the per-cut animation (the player's knife-cut by default).
 */
fun Player.fletchLogDialog(
    logId: String,
    animate: Player.() -> Unit = { anim("fletching_log") },
    hasTool: Player.() -> Boolean = { inventory.contains("knife") },
    onMissingTool: Player.() -> Unit = { message("You need a knife to do that.") },
) {
    val displayItems = fletchableProducts(logId)
    if (displayItems.isEmpty()) {
        return
    }

    weakQueue("fletching_make_dialog") {
        val (selected, amount) = makeAmount(
            displayItems,
            type = "Make",
            maximum = 27,
            text = "What would you like to fletch?",
        )
        val unf = if (selected == "arrow_shaft") {
            Rows.getOrNull("arrow_shafts.$logId") ?: return@weakQueue
        } else {
            Rows.getOrNull("fletching_unf.$selected") ?: return@weakQueue
        }
        if (!has(Skill.Fletching, unf.int("level"), true)) {
            return@weakQueue
        }
        fletchLog(selected, unf, logId, amount, animate, hasTool, onMissingTool)
    }
}

fun Player.fletchLog(
    addItem: String,
    unf: RowDefinition,
    logId: String,
    amount: Int,
    animate: Player.() -> Unit = { anim("fletching_log") },
    hasTool: Player.() -> Boolean = { inventory.contains("knife") },
    onMissingTool: Player.() -> Unit = { message("You need a knife to do that.") },
) {
    if (amount <= 0 || !inventory.contains(logId)) {
        return
    }

    // Re-checked each cut: if the tool is gone (e.g. the beaver finished cutting mid-batch), stop.
    if (!hasTool()) {
        onMissingTool()
        return
    }

    weakQueue("fletching", unf.int("ticks")) {
        val makeAmount = unf.int("amount")
        val success = inventory.transaction {
            remove(logId)
            add(addItem, makeAmount)
        }

        if (!success) {
            return@weakQueue
        }

        val itemCreated = getFletched(addItem)
        message("You carefully cut the wood into $itemCreated.", ChatType.Game)
        val xp = unf.int("xp") / 10.0
        exp(Skill.Fletching, xp)
        if (addItem == "magic_longbow_u" && tile in Areas["seers_village"]) {
            Tasks.step(this, "the_long_of_it_task", addItem)
        }
        if (addItem == "yew_stock" && (tile in Areas["yanille"] || tile in Areas["witchaven"])) {
            Tasks.step(this, "almost_made_in_ardougne_task", addItem)
        }
        animate()
        fletchLog(addItem, unf, logId, amount - 1, animate, hasTool, onMissingTool)
    }
}

fun getFletched(itemName: String): String = when {
    itemName.contains("shortbow", ignoreCase = true) -> "a Shortbow"
    itemName.contains("longbow", ignoreCase = true) -> "a Longbow"
    itemName.contains("stock", ignoreCase = true) -> "a Stock"
    itemName.contains("shaft", ignoreCase = true) -> "Shafts"
    else -> "null"
}

/** Products in the same order as the log's make-menu, including the arrow-shaft setting. */
fun fletchableProducts(logId: String): List<String> {
    val products = Tables.itemListOrNull("fletchables.$logId.products") ?: return emptyList()
    return if (!Settings["fletching.moreArrowShafts", false] && logId != "logs") products.filter { it != "arrow_shaft" } else products
}
