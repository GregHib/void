package content.minigame.herblore_habitat

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.engineQueue

/**
 * Works out which jadinkos a player attracts from the plants, environmental feature and juju potion they are using.
 * Growing plants count as soon as they are planted but diseased or dead ones don't.
 * https://runescape.wiki/w/Jadinko/Combinations?oldid=3918837
 */
class JadinkoAttraction : Script {

    init {
        playerSpawn {
            refresh()
        }

        variableSet("farming_vine_flower_patch_herblore_habitat,farming_vine_bush_patch_herblore_habitat,farming_fruit_tree_patch_herblore_habitat,habitat_feature,juju_hunter,jadinko_ward,jadinko_week") { _, _, _ ->
            refresh()
        }

        entered("herblore_habitat") {
            updateJadinkoWeek()
        }
    }

    private fun Player.refresh() {
        val flower = crop("farming_vine_flower_patch_herblore_habitat")?.removeSuffix("_blossom")
        val bush = crop("farming_vine_bush_patch_herblore_habitat")
        val tree = crop("farming_fruit_tree_patch_herblore_habitat")
        val feature = get("habitat_feature", "none")
        // Water dilutes the potion until the flower has dried
        val juju = get("juju_hunter", 0) > 0 && !get("farming_vine_flower_patch_herblore_habitat", "").contains("watered")
        val setup = "$flower $bush $tree $feature $juju ${get("jadinko_ward", "")} ${get("jadinko_week", 0)}"
        if (setup == get("habitat_setup", "")) {
            return
        }
        set("habitat_setup", setup)
        val inside = tile in Areas["herblore_habitat"]
        val rows = Tables.get("jadinkos").rows()
        for (row in rows) {
            val species = row.rowId
            val attracted = if (row.bool("god")) {
                attractsGod(row, flower, feature, bush, tree, juju, inside)
            } else {
                attracts(row, flower, feature, bush, tree, juju)
            }
            if (!attracted) {
                removeVarbit("jadinkos_attracted", species)
                continue
            }
            val arrived = !containsVarbit("jadinkos_attracted", species)
            addVarbit("jadinkos_attracted", species)
            if (!row.bool("god")) {
                set("jadinko_known_$species", 1)
            }
            if (arrived && inside) {
                announce(row)
                visit(row)
            }
        }
        for (group in Tables.get("jadinko_groups").rows()) {
            val value = rows.firstOrNull { it.stringOrNull("group") == group.rowId && containsVarbit("jadinkos_attracted", it.rowId) }?.int("value") ?: 0
            for (slot in 1..group.int("slots")) {
                val variable = "jadinko_${group.rowId}_$slot"
                if (value == 0 || !hasClock("${variable}_caught")) {
                    set(variable, value)
                }
            }
        }
    }

    private fun Player.crop(patch: String): String? {
        val value: String = get(patch) ?: return null
        if (value.startsWith("weeds") || value.contains("diseased") || value.contains("dead") || value.endsWith("_stump")) {
            return null
        }
        return value.substringBeforeLast("_").removeSuffix("_watered")
    }

    private fun Player.attracts(row: RowDefinition, flower: String?, feature: String, bush: String?, tree: String?, juju: Boolean): Boolean {
        if (get("jadinko_ward", "") == row.rowId) {
            return false
        }
        if (row.bool("juju") && !juju) {
            return false
        }
        val required = row.stringOrNull("flower")
        if (required != null && flower != required && (required != "any" || flower == null)) {
            return false
        }
        return row.stringOrNull("feature").let { it == null || it == feature } &&
            row.stringOrNull("bush").let { it == null || it == bush } &&
            row.stringOrNull("tree").let { it == null || it == tree }
    }

    private fun Player.attractsGod(row: RowDefinition, flower: String?, feature: String, bush: String?, tree: String?, juju: Boolean, inside: Boolean): Boolean {
        if (!juju) {
            return false
        }
        val god = row.rowId
        var met = 0
        if (flower == get("jadinko_${god}_flower", "")) {
            met++
        }
        if (feature == get("jadinko_${god}_feature", "")) {
            met++
        }
        if ((bush ?: "none") == get("jadinko_${god}_bush", "")) {
            met++
        }
        if ((tree ?: "none") == get("jadinko_${god}_tree", "")) {
            met++
        }
        if (met in 2..3 && inside) {
            // https://youtu.be/QYKl41457hU?t=210
            message("You have met $met of the requirements to attract a ${name(god)} jadinko.")
            visit(row)
        }
        return met == 4
    }

    /**
     * Only the hidden and god jadinkos are announced
     */
    private fun Player.announce(row: RowDefinition) {
        val colour = row.stringOrNull("colour") ?: return
        if (row.bool("god")) {
            message("<col=$colour>You've attracted some ${name(row.rowId)} jadinkos to the nearby island.")
        } else {
            message("<col=$colour>You've attracted ${row.rowId} jadinkos to the area.")
        }
    }

    private fun name(god: String) = god.replaceFirstChar { it.uppercase() }

    /**
     * A jadinko only this player can see briefly appears beside them
     * TODO length of the visit is guessed
     */
    private fun Player.visit(row: RowDefinition) {
        if (tile !in Areas["herblore_habitat_middle_camp"]) {
            return
        }
        val group = row.stringOrNull("group") ?: return
        val space = tile.toCuboid(1).random(this) ?: return
        val variable = "jadinko_${group}_visitor"
        set(variable, row.int("value"))
        NPCs.add(Tables.npc("jadinko_groups.$group.visitor"), space, ticks = VISIT_TICKS)
        engineQueue(variable, VISIT_TICKS) {
            set(variable, 0)
        }
    }

    companion object {
        private const val VISIT_TICKS = 10

        /**
         * Hides a spawn from the player who caught it until another arrives to take its place.
         * Other players who attract the same species still see it.
         * TODO time taken to be replaced is guessed
         */
        fun hideJadinko(player: Player, jadinko: NPC, ticks: Int = 7) {
            val variable = VariableDefinitions.getVarbit(jadinko.def.varbit) ?: return
            player.start("${variable}_caught", ticks)
            player[variable] = 0
            player.engineQueue("${variable}_caught", ticks) {
                val group = variable.removePrefix("jadinko_").substringBeforeLast("_")
                val row = Tables.get("jadinkos").rows().firstOrNull { it.stringOrNull("group") == group && containsVarbit("jadinkos_attracted", it.rowId) }
                set(variable, row?.int("value") ?: 0)
            }
        }
    }
}
