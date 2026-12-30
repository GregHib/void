package content.entity.player.inv

import com.github.michaelbull.logging.InlineLogger
import content.entity.combat.attacking
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.swap

class Inventory : Script {

    val logger = InlineLogger()

    init {
        interfaceRefresh("inventory") { id ->
            interfaceOptions.unlockAll(id, "inventory", 0 until 28)
            interfaceOptions.unlock(id, "inventory", 28 until 56, "Drag")
            sendInventory(id)
        }

        interfaceSwap { _, _, _, _ ->
            queue.clearWeak()
        }

        interfaceSwap("inventory:*") { _, _, fromSlot, toSlot ->
            closeInterfaces()
            if (attacking) {
                mode = EmptyMode
            }
            if (!inventory.swap(fromSlot, toSlot)) {
                logger.info { "Failed switching interface items $this" }
            }
        }

        interfaceOption(id = "inventory:inventory") { (item, itemSlot, _, optionIndex, id) ->
            val itemDef = item.def
            val equipOption = when (optionIndex) {
                // The client lists "Wear" before the first option of these rings
                0, 1 -> itemDef.options.getOrNull(if (item.id in WEAR_FIRST) 1 - optionIndex else optionIndex)
                6 -> itemDef.options.getOrNull(3)
                7 -> itemDef.options.getOrNull(4)
                9 -> "Examine"
                else -> itemDef.options.getOrNull(optionIndex)
            }
            if (equipOption == null) {
                logger.info { "Unknown item option $item $optionIndex" }
                return@interfaceOption
            }
            closeInterfaces()
            if (attacking) {
                mode = EmptyMode
            }
            // Using an item breaks off whatever was being repeated, such as mining or fishing
            if (equipOption != "Examine" && mode is Interact) {
                suspension = null
                clearAnim()
                mode = EmptyMode
            }
            if (equipOption == "Dig") {
                anim("human_dig")
            }
            InterfaceApi.itemOption(this, ItemOption(item, itemSlot, id.substringBefore(":"), equipOption))
        }
    }

    private companion object {
        val WEAR_FIRST = setOf("explorers_ring_2", "explorers_ring_3", "explorers_ring_4")
    }
}
