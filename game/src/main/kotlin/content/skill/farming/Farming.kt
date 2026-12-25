package content.skill.farming

import content.entity.player.bank.bank
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.MapValues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.inv.transact.operation.ShiftItem.shiftToFreeIndex
import world.gregs.voidps.engine.timer.epochMinutes
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

class Farming : Script {

    init {
        playerSpawn {
            // Repair patches stuck on values missing from their varbit map; they can't be sent or grow
            for (patches in FarmingPatches.patches.values) {
                for (variable in patches) {
                    val value: String = this[variable] ?: continue
                    if (varbitMap(variable)?.containsKey(value) == false) {
                        clear(variable)
                    }
                }
            }
            if (!contains("farming_offset_mins")) {
                set("farming_offset_mins", random.nextInt(0, 30))
            }
            if (contains("last_growth_cycle") || hasCrop()) {
                timers.start("farming_tick", true)
            }
        }

        timerStart("farming_tick") { restart ->
            if (restart) 0 else TimeUnit.SECONDS.toTicks(60 - epochSeconds().rem(60))
        }

        timerTick("farming_tick") {
            val epoch = epochMinutes()
            val lastCycle = get("last_growth_cycle", epoch - 1) + 1
            set("last_growth_cycle", epoch)
            for (min in lastCycle..epoch) {
                val minute = min - get("farming_offset_mins", 0)
                grow(this, minute)
            }
            TimeUnit.MINUTES.toTicks(1)
        }
    }

    /**
     * A patch with something already in the ground needs the growth timer even when it has never
     * run. Only raking and composting start it, so a crop planted into an already clear patch would
     * otherwise sit unfinished forever.
     */
    private fun Player.hasCrop(): Boolean {
        for (patches in FarmingPatches.patches.values) {
            for (variable in patches) {
                val value: String = this[variable] ?: continue
                if (!value.startsWith("weeds")) {
                    return true
                }
            }
        }
        return false
    }

    fun grow(player: Player, minute: Int) {
        if (minute.rem(Settings["farming.decompose.mins", 2]) == 0) {
            growCompost(player)
        }
        val mins = Settings["farming.growth.mins", 5]
        if (minute.rem(mins) != 0) {
            return
        }
        growSaplings(player)
        for ((multiplier, varbits) in FarmingPatches.patches) {
            if (minute.rem(mins * multiplier) != 0) {
                continue
            }
            for (variable in varbits) {
                val current: String = player[variable] ?: continue
                val type = current.substringAfterLast("_")
                if (type == "life1" || type == "life2" || type == "life3" || type == "life4" || type == "life5" || type == "life6" || type == "dead") {
                    if ((variable.startsWith("farming_fruit_tree_patch") || variable.startsWith("farming_cactus_patch")) && type.startsWith("life")) {
                        val map = varbitMap(variable) ?: continue
                        val stage = current.substringAfterLast("_life").toInt()
                        val next = current.replace("life$stage", "life${stage + 1}")
                        if (!map.containsKey(next)) {
                            continue
                        }
                        player[variable] = next
                    }
                    // Vine bushes keep growing berries back, one at a time, from bare (life5) to full (life1)
                    if (variable.startsWith("farming_vine_bush_patch") && type.startsWith("life") && type != "life1") {
                        player[variable] = "${current.substringBeforeLast("_")}_life${type.removePrefix("life").toInt() - 1}"
                    }
                    continue
                }
                if (type == "stump") {
                    val map = varbitMap(variable) ?: continue
                    val next = current.replace("_watered", "").replace("_$type", "_${if (variable.startsWith("farming_fruit_tree")) "life6" else "life1"}")
                    if (map.containsKey(next)) {
                        player[variable] = next
                    }
                    continue
                }
                val produce = current.substringBeforeLast("_")
                if (produce.endsWith("diseased")) {
                    if (variable.contains("herb_patch") && !produce.startsWith("goutweed")) {
                        val stage = current.removeSuffix("_diseased").substringAfterLast("_")
                        player[variable] = "herb_dead_$stage"
                    } else {
                        player[variable] = current.replace("diseased", "dead")
                    }
                    amuletOfFarming(player, variable)
                    continue
                }
                if (current.startsWith("weeds") && !player["disable_weeds", false]) {
                    if (!Settings["farming.weeds.regrow", true]) {
                        continue
                    }
                    val stage = type.toInt()
                    // Stage 3 is fully overgrown - weeds stop there rather than wrapping back to clear
                    if (stage >= 3) {
                        continue
                    }
                    val next = stage + 1
                    player[variable] = when (next) {
                        3 -> if (variable.contains("farming_veg_")) {
                            "weeds_${
                                when (random.nextInt(3)) {
                                    0 -> "life1"
                                    1 -> "life2"
                                    else -> "life3"
                                }
                            }"
                        } else {
                            "weeds_3"
                        }
                        else -> "weeds_$next"
                    }
                    continue
                }
                val map = varbitMap(variable) ?: continue
                val stage = type.toIntOrNull() ?: continue
                var next = current.replace("_watered", "").replace("_$stage", "_${stage + 1}")
                if (!map.containsKey(next)) {
                    next = current.replace("_watered", "").replace("_$type", "_claim")
                }
                if (!map.containsKey(next)) {
                    next = current.replace("_watered", "").replace("_$type", "_life1")
                }
                if (isFullyGrown(player, variable)) {
                    if (!map.containsKey(next)) {
                        continue
                    }
                    if (next.endsWith("_claim") || next.endsWith("_life1")) {
                        player.clear("${variable}_protect")
                    }
                } else if (disease(player, variable, produce, type)) {
                    next = current.replace(produce, "${produce}_diseased")
                } else {
                    if (!map.containsKey(next)) {
                        continue
                    }
                    if (next.endsWith("_claim") || next.endsWith("_life1")) {
                        player.clear("${variable}_protect")
                    }
                }
                player[variable] = next
                amuletOfFarming(player, variable)
            }
        }
    }

    private val compostBins = listOf("compost_bin_falador", "compost_bin_catherby", "compost_bin_port_phasmatys", "compost_bin_ardougne", "compost_bin_herblore_habitat")

    private fun growCompost(player: Player) {
        for (variable in compostBins) {
            val value: String = player[variable] ?: continue
            if (!value.contains("rotting")) {
                continue
            }
            val stage = value.substringAfterLast("_").toIntOrNull() ?: continue
            if (stage >= 30) {
                player[variable] = value.substringBefore("_rotting") + "_ready"
                continue
            }
            player[variable] = value.replace(stage.toString(), "${stage + 1}")
        }
    }

    private fun growSaplings(player: Player) {
        growSaplings(player.inventory)
        growSaplings(player.beastOfBurden)
        // Bank handled separately to handling sorting
        player.bank.transaction {
            for (i in inventory.indices) {
                val item = inventory[i]
                if (!item.id.endsWith("_seedling_w")) {
                    continue
                }
                val sapling = item.id.replace("_seedling_w", "_sapling")
                val index = inventory.indexOf(sapling)
                if (index == -1) {
                    replace(i, item.id, sapling, item.amount)
                } else {
                    remove(i, item.id, item.amount)
                    shiftToFreeIndex(i)
                    add(sapling, item.amount)
                }
            }
        }
    }

    private fun growSaplings(inventory: Inventory) {
        inventory.transaction {
            for (i in inventory.indices) {
                val item = inventory[i]
                if (!item.id.endsWith("_seedling_w")) {
                    continue
                }
                replace(i, item.id, item.id.replace("_seedling_w", "_sapling"), item.amount)
            }
        }
    }

    fun disease(player: Player, spot: String, produce: String, type: String): Boolean {
        // https://x.com/JagexKieren/status/905860041240137729
        if (spot == "farming_herb_patch_my_arm" || type == "0" || produce.endsWith("_watered")) {
            return false
        }
        if (player["${spot}_protect", false]) {
            return false
        }
        if (produce == "poison_ivy") { // Immune
            return false
        }
        if (spot.startsWith("farming_veg_patch")) {
            val flowerSpot = spot.substringBeforeLast("_").replace("veg", "flower")
            val flower = player[flowerSpot, "weeds_3"]
            if (produce == "sweetcorn" && flower.startsWith("scarecrow")) {
                return false
            }
            if ((produce == "potato" || produce == "onion" || produce == "tomato") && flower.startsWith("marigold")) {
                return false
            }
            if (produce == "cabbage" && flower.startsWith("rosemary")) {
                return false
            }
            if (produce == "watermelon" && flower.startsWith("nasturtium")) {
                return false
            }
            if (flower.startsWith("lilly")) {
                return false
            }
        }
        val chance = sequenceOf(produce, "${produce}_tree", "${produce}_plant")
            .mapNotNull { Tables.intOrNull("farming_produce.$it.disease_chance") }
            .firstOrNull() ?: return false
        if (player.containsVarbit("patch_super_compost", spot)) {
            return random.nextInt(128) <= chance / 5
        } else if (player.containsVarbit("patch_compost", spot)) {
            return random.nextInt(128) <= chance / 2
        }
        return random.nextInt(128) <= chance
    }

    private fun varbitMap(varbit: String): Map<String, Int>? {
        val definition = VariableDefinitions.get(varbit) ?: return null
        return (definition.values as? MapValues)?.values as? Map<String, Int>
    }

    private fun isFullyGrown(player: Player, variable: String): Boolean {
        if (!ObjectDefinitions.loaded) {
            return false
        }
        val definition = ObjectDefinitions.getOrNull(variable) ?: return false
        return ObjectDefinitions.resolve(definition, player).stringId.contains("_fullygrown")
    }

    private fun amuletOfFarming(player: Player, patch: String) {
        if (player["amulet_of_farming_patch", ""] != patch) {
            return
        }
        player.jingle("farming_amulet_alert")
        player.sound("farming_amulet")
        player.message("A low hum resonates from the <col=ef1020>Amulet of Nature</col> - it seeks audience with you.")
    }
}
