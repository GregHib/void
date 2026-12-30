package content.area.kandarin.seers_village

import content.achievement.dailyPerkUsed
import content.achievement.hasTaskReward
import content.achievement.useDailyPerk
import content.entity.player.bank.bank
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

private const val COAL_TRUCK_DISPLAY_KEY = "coal_truck_coal"
private const val COAL_TRUCK_COUNT = "coal_truck_coal_count"
private const val COAL_TRUCK_DEFAULT_CAPACITY = 120
private const val COAL_TRUCK_HEADBAND_1_CAPACITY = 140
private const val COAL_TRUCK_HEADBAND_2_CAPACITY = 168
private const val COAL_TRUCK_HEADBAND_3_CAPACITY = 196
private const val COAL_TRUCK_DISPLAY_FULL = 140
private const val COAL_TRUCK_BASE_DISPLAY_OFFSET = COAL_TRUCK_DISPLAY_FULL - COAL_TRUCK_DEFAULT_CAPACITY
private const val ACTIVE_COAL_TRUCKS =
    "coal_truck,coal_truck_with_some_coal,coal_truck_almost_half_full,coal_truck_nearly_full,coal_truck_full,coal_truck_impressively_stacked,coal_truck_maximum_stack"

private enum class CoalTruckTier(val capacity: Int, val tasks: String? = null) {
    Base(COAL_TRUCK_DEFAULT_CAPACITY),
    Easy(COAL_TRUCK_HEADBAND_1_CAPACITY, "seers_village_easy"),
    Medium(COAL_TRUCK_HEADBAND_2_CAPACITY, "seers_village_medium"),
    Hard(COAL_TRUCK_HEADBAND_3_CAPACITY, "seers_village_hard"),
}

class CoalTrucks : Script {

    init {
        playerSpawn {
            normaliseCoalTruckState()
        }

        itemOnObjectOperate("coal", ACTIVE_COAL_TRUCKS) {
            bankCoal()
            val stored = coalTruckCount()
            val capacity = coalTruckCapacity()
            val space = capacity - stored
            if (space <= 0) {
                message("The coal truck is full.")
                return@itemOnObjectOperate
            }

            val amount = inventory.count("coal").coerceAtMost(space)
            if (amount <= 0 || !inventory.remove("coal", amount)) {
                return@itemOnObjectOperate
            }
            val total = stored + amount
            storeCoalTruckCount(total)
            if (total >= 120) {
                set("king_coal_task", true)
            }
            sound("coalfill")
            message("You put the coal in the truck.")
            if (total >= capacity) {
                message("The coal truck is now full.")
            }
        }

        objectOperate("Investigate", ACTIVE_COAL_TRUCKS) {
            val stored = coalTruckCount()
            if (stored <= 0) {
                message("There is nothing in this coal truck.")
                return@objectOperate
            }
            if (stored == 1) {
                message("The truck contains one piece of coal.")
                return@objectOperate
            }
            message("The truck contains $stored pieces of coal.")
        }

        objectOperate("Remove-coal", ACTIVE_COAL_TRUCKS) {
            val stored = coalTruckCount()
            if (stored <= 0) {
                message("The coal truck is empty.")
                return@objectOperate
            }
            val amount = minOf(stored, inventory.spaces)
            if (!inventory.add("coal", amount)) {
                message("You do not have enough space in your backpack!")
                return@objectOperate
            }

            val remaining = stored - amount
            storeCoalTruckCount(remaining)
            sound("coalfill")
            if (remaining == 0) {
                message("The truck is now empty.")
                return@objectOperate
            }
            message("You remove some of the coal from the truck.")
        }
    }

    /**
     * The first 200 coal of each day goes straight to the bank after the elite tasks, leaving the truck empty
     */
    private fun Player.bankCoal() {
        if (!hasTaskReward("seers_village_elite")) {
            return
        }
        val amount = minOf(inventory.count("coal"), 200 - dailyPerkUsed("coal_truck_bank"))
        if (amount <= 0 || !bank.add("coal", amount)) {
            return
        }
        inventory.remove("coal", amount)
        useDailyPerk("coal_truck_bank", 200, amount)
        message("$amount of your coal is sent straight to your bank.") // TODO proper message
    }

    private fun Player.normaliseCoalTruckState(): Int {
        val display = get(COAL_TRUCK_DISPLAY_KEY, 0).coerceIn(0, COAL_TRUCK_HEADBAND_3_CAPACITY)
        val count = get(COAL_TRUCK_COUNT, 0)
        val capacity = coalTruckCapacity()
        val stored = when {
            count > 0 -> count.coerceIn(0, COAL_TRUCK_HEADBAND_3_CAPACITY)
            else -> coalTruckCountValue(display, capacity)
        }
        val transformed = coalTruckDisplayValue(stored, capacity)
        if (transformed != display) {
            set(COAL_TRUCK_DISPLAY_KEY, transformed)
        }
        if (count != 0) {
            set(COAL_TRUCK_COUNT, 0)
        }
        return stored
    }

    private fun Player.coalTruckCount(): Int = normaliseCoalTruckState()

    private fun Player.storeCoalTruckCount(stored: Int) {
        val amount = stored.coerceIn(0, COAL_TRUCK_HEADBAND_3_CAPACITY)
        set(COAL_TRUCK_COUNT, 0)
        set(COAL_TRUCK_DISPLAY_KEY, coalTruckDisplayValue(amount, coalTruckCapacity()))
    }

    private fun Player.coalTruckCapacity(): Int = coalTruckTier().capacity

    private fun Player.coalTruckTier(): CoalTruckTier = when {
        hasCoalTruckTier(CoalTruckTier.Hard) -> CoalTruckTier.Hard
        hasCoalTruckTier(CoalTruckTier.Medium) -> CoalTruckTier.Medium
        hasCoalTruckTier(CoalTruckTier.Easy) -> CoalTruckTier.Easy
        else -> CoalTruckTier.Base
    }

    private fun Player.hasCoalTruckTier(tier: CoalTruckTier): Boolean {
        return hasTaskReward(tier.tasks ?: return false)
    }
}

private fun coalTruckCountValue(display: Int, capacity: Int): Int = when {
    display <= 0 -> 0
    else -> (display - coalTruckDisplayOffset(capacity)).coerceIn(1, COAL_TRUCK_HEADBAND_3_CAPACITY)
}

private fun coalTruckDisplayValue(stored: Int, capacity: Int): Int = when {
    stored <= 0 -> 0
    else -> (stored + coalTruckDisplayOffset(capacity)).coerceIn(1, COAL_TRUCK_HEADBAND_3_CAPACITY)
}

private fun coalTruckDisplayOffset(capacity: Int): Int = if (capacity == COAL_TRUCK_DEFAULT_CAPACITY) COAL_TRUCK_BASE_DISPLAY_OFFSET else 0
