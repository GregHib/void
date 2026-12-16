package content.minigame.stealing_creation

import content.entity.player.dialogue.type.choice
import content.skill.mining.Pickaxe
import content.skill.woodcutting.Hatchet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Stealing Creation reward tools and armour, both give bonus experience until their charges run out.
 * Charges count the bonus experience left.
 * https://runescape.wiki/w/Stealing_Creation/Rewards?oldid=4908035
 */
class SacredClayRewards : Script {

    // Adding the bonus fires the experience handler again
    private var applying = false

    init {
        itemOption("Transform", "proto_tool") { (item, slot) ->
            chooseTool(item.id, slot, tools.keys.toList())
        }

        itemOption("Transform", "volatile_clay_tool") { (item, slot) ->
            val tool = tools.keys.random(random)
            if (inventory.replace(slot, item.id, "volatile_clay_$tool")) {
                message("Your volatile tool transforms into a ${tool.replace("_", " ")}!") // TODO proper message
            }
        }

        itemOption("Revert", "sacred_clay_*") { (item, slot) ->
            inventory.replace(slot, item.id, "proto_tool")
        }

        itemOption("Revert", "volatile_clay_*") { (item, slot) ->
            // Reverting by hand loses the charge down to the next tenth
            val charges = threshold(item.charges())
            if (charges <= 0) {
                inventory.remove(slot, item.id)
                message("Your tool crumbles to dust.") // TODO proper message
                return@itemOption
            }
            inventory.transaction { replace(slot, item.id, "volatile_clay_tool", charges) }
        }

        itemOption("Count-charges", "sacred_clay_*,volatile_clay_*,proto_tool") { (item) ->
            count(item)
        }

        // Worn, the same things are on the equipment's own menu
        itemOption("Check", "sacred_clay_*,volatile_clay_*", "worn_equipment") { (item) ->
            count(item)
        }

        itemOption("Transform", "sacred_clay_*") { (item, slot) ->
            chooseStyle(item, slot)
        }

        itemOption("Transform", "sacred_clay_*", "worn_equipment") { (item) ->
            chooseStyle(item, null)
        }

        experience { skill, from, to ->
            if (applying || to <= from) {
                return@experience
            }
            applying = true
            try {
                if (skill in combatSkills) {
                    armourBonus(skill, to - from)
                } else {
                    toolBonus(skill, to - from)
                }
            } finally {
                applying = false
            }
        }
    }

    private fun Player.count(item: Item) {
        val percent = item.charges() * 100 / item.def["charges", 1]
        message("This item has $percent% of its charges remaining.")
    }

    /**
     * Asks which combat style to transform into, [slot] is where the piece is carried or null when it's being worn
     */
    private suspend fun Player.chooseStyle(item: Item, slot: Int?) {
        val style = styles.indexOfFirst { it.contains(item.id) }
        if (style == -1) {
            return
        }
        if (item.charges() <= 0) {
            message("Your ${item.def.name.lowercase()} has no charge left to transform with.") // TODO proper message
            return
        }
        choice("Select an armour type") {
            for (index in styles.indices) {
                if (index != style) {
                    option(styleNames[index]) {
                        transform(slot, item.id, index)
                    }
                }
            }
        }
    }

    /**
     * Choice dialogues hold five lines, so the seven tools are split over two pages that lead round to each other
     */
    private suspend fun Player.chooseTool(id: String, slot: Int, options: List<String>) {
        val all = tools.keys.toList()
        choice("What tool do you want?") {
            for (tool in options.take(4)) {
                option(tool.replace("_", " ").replaceFirstChar(Char::uppercase)) {
                    if (inventory[slot].id == id) {
                        inventory.replace(slot, id, "sacred_clay_$tool")
                    }
                }
            }
            option("More...") {
                chooseTool(id, slot, if (options.size > 4) options.drop(4) else all)
            }
        }
    }

    /**
     * Transforms the chosen piece and every charged piece worn into [style]
     */
    private fun Player.transform(slot: Int?, id: String, style: Int) {
        if (slot != null && inventory[slot].id == id) {
            val piece = styles.first { it.contains(id) }.indexOf(id)
            if (spend(piece)) {
                inventory.replace(slot, id, styles[style][piece])
            }
        }
        for (index in equipment.indices) {
            val worn = equipment[index]
            val piece = styles.firstNotNullOfOrNull { set -> set.indexOf(worn.id).takeIf { it != -1 } } ?: continue
            if (worn.charges() <= 0 || worn.id == styles[style][piece]) {
                continue
            }
            if (styles[style][piece] == "sacred_clay_bow" && equipment[EquipSlot.Shield.index].isNotEmpty()) {
                message("Your weapon cannot transform into a bow unless your left hand is free.")
                continue
            }
            if (spend(piece)) {
                equipment.replace(index, worn.id, styles[style][piece])
            }
        }
    }

    /**
     * Uses one of a piece's transformations, saying how many it has left.
     * shortcut: counted per kind of piece rather than per item, a player owning two helms shares one count, move to the item if items gain a second counter
     */
    private fun Player.spend(piece: Int): Boolean {
        val key = "sacred_clay_transforms_${pieces[piece]}"
        // Kept as the number used: a variable set to zero is the same as one never set
        val left = TRANSFORMS - get(key, 0)
        if (left <= 0) {
            message("This item cannot transform any more until it is recharged.") // TODO proper message
            return false
        }
        inc(key)
        message("This item will transform ${left - 1} more times.")
        return true
    }

    private fun Player.armourBonus(skill: Skill, gained: Int) {
        val pieces = equipment.indices.filter { index -> equipment[index].charges() > 0 && styles.any { it.contains(equipment[index].id) } }
        if (pieces.isEmpty()) {
            return
        }
        // Drain is shared between all charged pieces worn
        val bonus = gained.coerceAtMost(pieces.sumOf { equipment[it].charges() } * 10)
        val remaining = pieces.associateWith { equipment[it].charges() }.toMutableMap()
        var drain = bonus / 10
        // A piece that runs out leaves its share for the others to pay
        while (drain > 0) {
            val charged = remaining.filterValues { it > 0 }.keys.toList()
            val share = (drain + charged.size - 1) / charged.size
            for (index in charged) {
                val taken = minOf(share, remaining.getValue(index), drain)
                remaining[index] = remaining.getValue(index) - taken
                drain -= taken
            }
        }
        for (index in pieces) {
            val item = equipment[index]
            val charges = remaining.getValue(index)
            equipment.transaction { setCharge(index, charges) }
            if (charges == 0) {
                message("<red>Your ${item.def.name.lowercase()} has run out of charge.") // TODO proper message
            }
        }
        experience.set(skill, experience.direct(skill) + bonus)
    }

    /**
     * Bonus experience is only earned by actions which use the tool, such as smithing at an anvil but not smelting.
     * The best pickaxe or hatchet carried is always the one used, other skills mark their tool actions.
     * https://runescape.wiki/w/Sacred_clay_hammer?oldid=6469391
     */
    private fun Player.toolBonus(skill: Skill, gained: Int) {
        val tool = if (skill == Skill.Construction) "hammer" else tools.entries.firstOrNull { it.value == skill }?.key ?: return
        if (skill != Skill.Mining && skill != Skill.Woodcutting && !get("clay_tool_used", false)) {
            return
        }
        val (inv, index) = heldTool(skill, tool) ?: return
        val item = inv[index]
        val volatile = item.id.startsWith("volatile")
        val bonus = (if (volatile) gained * 6 / 5 else gained).coerceAtMost(item.charges() * 10)
        val used = ((bonus + 9) / 10).coerceAtLeast(1).coerceAtMost(item.charges())
        val before = item.charges()
        if (!inv.discharge(this, index, used)) {
            return
        }
        experience.set(skill, experience.direct(skill) + bonus)
        val after = before - used
        if (after <= 0) {
            message("Your ${item.def.name.lowercase()} crumbles to dust.") // TODO proper message
        } else if (volatile && after <= threshold(before)) {
            inv.replace(index, item.id, "volatile_clay_tool")
            message("Your ${item.def.name.lowercase()} reverts to a volatile tool.") // TODO proper message
        }
    }

    /**
     * The tool the skill would use: the best pickaxe or hatchet, otherwise the first one carried
     */
    private fun Player.heldTool(skill: Skill, tool: String): Pair<Inventory, Int>? {
        val ids = listOf("sacred_clay_$tool", "volatile_clay_$tool")
        val id = when (skill) {
            Skill.Mining -> Pickaxe.best(this)?.id
            Skill.Woodcutting -> Hatchet.best(this)?.id
            else -> null
        }
        if (id != null && id !in ids) {
            return null
        }
        val slot = inventory.items.indexOfFirst { it.id in ids && (id == null || it.id == id) }
        if (slot != -1) {
            return inventory to slot
        }
        val weapon = equipment[EquipSlot.Weapon.index]
        return if (weapon.id in ids && (id == null || weapon.id == id)) equipment to EquipSlot.Weapon.index else null
    }

    /**
     * Charge a volatile tool keeps when it reverts, the tenth below its current charge
     */
    private fun threshold(charges: Int) = (charges - 1) / VOLATILE_STEP * VOLATILE_STEP

    companion object {
        private const val VOLATILE_STEP = 2934

        // The most a recording shows a piece having left, taken as what a fresh piece starts with
        private const val TRANSFORMS = 10

        private val pieces = listOf("head", "body", "legs", "weapon")

        private val tools = mapOf(
            "pickaxe" to Skill.Mining,
            "hatchet" to Skill.Woodcutting,
            "harpoon" to Skill.Fishing,
            "butterfly_net" to Skill.Hunter,
            "fletching_knife" to Skill.Fletching,
            "hammer" to Skill.Smithing,
            "needle" to Skill.Crafting,
        )

        private val combatSkills = setOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic, Skill.Constitution)

        private val styleNames = listOf("Melee", "Ranged", "Magic")

        // Head, body, legs, weapon for each combat style
        private val styles = listOf(
            listOf("sacred_clay_helm", "sacred_clay_platebody", "sacred_clay_platelegs", "sacred_clay_scimitar"),
            listOf("sacred_clay_coif", "sacred_clay_body", "sacred_clay_chaps", "sacred_clay_bow"),
            listOf("sacred_clay_hat", "sacred_clay_robe_top", "sacred_clay_robe_bottom", "sacred_clay_staff"),
        )
    }
}
