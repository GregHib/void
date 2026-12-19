package content.minigame.stealing_creation

import content.entity.combat.underAttack
import content.entity.player.dialogue.type.intEntry
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Turns sacred clay into tools, equipment, food, potions, runes, arrows, barriers and summoning items.
 * Uses the highest class of clay carried unless another is selected. Players using a kiln can't be attacked for a short time.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Processing
 */
class CreationKiln : Script {

    init {
        objectOperate("Process", "stealing_creation_kiln") {
            if (controller(this) == null || StealingCreationTutorial.refuses(this, "kiln")) {
                return@objectOperate
            }
            val highest = (5 downTo 1).firstOrNull { inventory.contains("sacred_clay_class_$it") }
            if (highest == null) {
                message("You try to use the processing point, but quickly realise you have no sacred clay with you.")
                return@objectOperate
            }
            // The kiln is no way out of a fight already begun
            if (underAttack) {
                message("You can't use the creation kiln while you are under attack.") // TODO proper message
                return@objectOperate
            }
            start("stealing_creation_kiln_protection", PROTECTION_TICKS)
            open("stealing_creation_kiln")
            sendScript("stealing_creation_kiln_open")
            select(highest)
        }

        interfaceClosed("stealing_creation_kiln") {
            stop("stealing_creation_kiln_protection")
        }

        // Once its protection is gone being hit breaks off the work
        combatDamage { (_, _, damage) ->
            if (damage > 0 && hasOpen("stealing_creation_kiln") && !hasClock("stealing_creation_kiln_protection")) {
                close("stealing_creation_kiln")
            }
        }

        interfaceOption("Select clay", "stealing_creation_kiln:class_*") {
            select(it.component.removePrefix("class_").toInt())
        }

        interfaceOption(id = "stealing_creation_kiln:*") {
            if (!it.option.startsWith("Make")) {
                return@interfaceOption
            }
            val row = Rows.getOrNull("stealing_creation_kiln_products.${it.component}") ?: return@interfaceOption
            if (StealingCreationTutorial.refuses(this, "make:${it.component}")) {
                return@interfaceOption
            }
            val clay = get("stealing_creation_kiln_class", 1)
            val available = inventory.count("sacred_clay_class_$clay")
            val amount = when (it.optionIndex) {
                0 -> 1
                1 -> 5
                2 -> intEntry("Enter amount:")
                else -> available
            }
            make(it.component, clay, amount.coerceAtMost(available))
        }
    }

    private fun Player.select(clay: Int) {
        set("stealing_creation_kiln_class", clay)
        for (tier in 1..5) {
            set("stealing_creation_kiln_clay_class_$tier", inventory.count("sacred_clay_class_$tier"))
            interfaces.sendVisibility("stealing_creation_kiln", "selected_$tier", tier == clay)
        }
    }

    /**
     * Uses [amount] clay of class [clay] to make [product]
     */
    private fun Player.make(product: String, clay: Int, amount: Int) {
        if (amount <= 0) {
            message("You have no clay to process.")
            return
        }
        val row = Rows.get("stealing_creation_kiln_products.$product")
        val skill = row.skill("skill")
        if (!has(skill, (clay - 1) * 20)) {
            message("You do not have the required ${skill.name} level for that quality of clay.")
            return
        }
        val item = row.itemList("items")[clay - 1]
        val perClay = if (row.boolOrNull("per_class") == true) row.int("amount") * clay else row.int("amount")
        inventory.transaction {
            remove("sacred_clay_class_$clay", amount)
            add(item, perClay * amount)
        }
        if (inventory.transaction.error != TransactionError.None) {
            message("You don't have enough inventory space.") // TODO proper message
            return
        }
        when (product) {
            "food" -> message("The sacred clay has transformed into something bland, but edible.")
            "hatchet" -> message("The sacred clay has become sharp enough to cut through wood.")
        }
        inc("stealing_creation_processed", POINTS_PER_CLASS * clay * amount)
        // Stays open for the next item, moving on to the best clay left when this class runs out
        val left = (5 downTo 1).filter { inventory.contains("sacred_clay_class_$it") }
        select(if (clay in left) clay else left.firstOrNull() ?: clay)
    }

    companion object {
        private const val PROTECTION_TICKS = 16
        private const val POINTS_PER_CLASS = 15
    }
}
