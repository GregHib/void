package content.skill.construction

import content.entity.player.dialogue.type.statement
import content.skill.construction.HouseFurniture.Companion.pick
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Workshop furniture: clockmaker's benches for crafting toys and clockwork, the helmet pluming stand and heraldry easels
 * which paint the players family crest. Workbenches and upgrading are part of [FurnitureCreation].
 */
class HouseWorkshop : Script {
    private val stands = listOf("pluming_stand", "shield_easel", "banner_easel")
    private val materialNames = mapOf("plank" to "a wood plank", "clockwork" to "a clockwork mechanism")

    init {
        objectOperate("Craft", "crafting_table_*") { (target) ->
            val bench = target.id.removePrefix("crafting_table_").toIntOrNull() ?: return@objectOperate
            val products = Tables.get("house_clockmaking").rows().filter { it.int("bench") <= bench }.map { it.rowId }
            craft(target, product(products) ?: return@objectOperate)
        }

        objectOperate("Make-helmet", "pluming_stand") { (target) ->
            paint(target)
        }

        objectOperate("Use", "shield_easel,banner_easel") { (target) ->
            paint(target)
        }
    }

    /**
     * https://youtu.be/QSN5QBWeCQs?t=10
     */
    private suspend fun Player.product(products: List<String>): String? {
        val horseys = products.filter { it.startsWith("toy_horsey_") }
        val toys = products.filter { it.startsWith("toy_") || it == "clockwork_cat" } - horseys.toSet()
        val kinds = listOf(
            "Sextant" to products.filter { it == "sextant" },
            "Watch" to products.filter { it == "watch" },
            "Clockwork mechanism" to products.filter { it == "clockwork" },
            "Wooden cat" to products.filter { it == "wooden_cat" },
            "Toy horsey" to horseys,
            "Clockwork toy" to toys,
        ).filter { it.second.isNotEmpty() }
        val (_, items) = kinds.getOrNull(pick(kinds.map { it.first })) ?: return null
        return when (items) {
            horseys -> items.getOrNull(pick(items.map { it.removePrefix("toy_horsey_").toSentenceCase() }, title = "Select a horsey colour"))
            toys -> items.getOrNull(pick(items.map { "Clockwork ${it.substringAfter("_")}" }, title = "Select a toy"))
            else -> items.first()
        }
    }

    private suspend fun Player.craft(bench: GameObject, item: String) {
        val row = Rows.getOrNull("house_clockmaking.$item") ?: return
        if (!has(Skill.Crafting, row.int("level"), message = true)) {
            return
        }
        face(bench)
        inventory.transaction {
            for (material in row.itemList("materials")) {
                remove(material)
            }
            add(item)
        }
        if (inventory.transaction.error != TransactionError.None) {
            // https://rsprox.net/download/2598
            val materials = row.itemList("materials").asReversed().map { materialNames[it] ?: "a ${ItemDefinitions.get(it).name.lowercase()}" }
            statement("To make that you need ${materials.joinToString(" and ")}.")
            return
        }
        anim("construction_build")
        exp(Skill.Crafting, row.int("xp") / 10.0)
    }

    /**
     * Paints the players family crest onto one of the items the heraldry [stand] can make
     */
    private suspend fun Player.paint(stand: GameObject) {
        val crest = Tables.get("family_crests").rows().getOrNull(get("heraldry_crest", 0) - 1)
        if (crest == null) {
            statement("You must speak to the chief herald of Falador before you can make heraldic items.")
            return
        }
        val rows = Tables.get("house_heraldry").rows().filter { it.int("stand") <= stands.indexOf(stand.id) + 1 }
        val available = rows.filter { row -> row.itemList("materials").all { inventory.contains(it) } }
        if (available.isEmpty()) {
            val materials = rows.joinToString(" or ") { row -> row.itemList("materials").joinToString(" and ") { ItemDefinitions.get(it).name.lowercase() } }
            message("You need $materials to make a heraldic item.") // TODO proper message
            return
        }
        val row = available.getOrNull(pick(available.map { ItemDefinitions.get("${it.rowId}_${crest.rowId}").name })) ?: return
        if (!has(Skill.Crafting, row.int("level"), message = true)) {
            return
        }
        inventory.transaction {
            for (material in row.itemList("materials")) {
                remove(material)
            }
            add("${row.rowId}_${crest.rowId}")
        }
        if (inventory.transaction.error != TransactionError.None) {
            return
        }
        face(stand)
        anim("construction_build")
    }
}
