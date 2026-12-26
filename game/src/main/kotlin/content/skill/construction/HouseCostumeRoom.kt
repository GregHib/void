package content.skill.construction

import content.entity.player.bank.pin.verifyBankAccess
import content.entity.player.dialogue.type.choice
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInventoryItems
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.InventoryDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Costume room storage: cape racks, magic wardrobes, toy boxes, treasure chests, fancy dress boxes and armour cases.
 * Each lists the items it can hold, selecting a stored item takes it out and selecting an item in the inventory stores it.
 * https://youtu.be/tOWlmQD0Zks?t=301
 */
class HouseCostumeRoom : Script {
    private val rows = 30
    private val rowHeight = 62
    private val storageTypes = listOf("magic_wardrobe", "toy_box", "fancy_dress_box", "armour_case")
    private val pageButtons = setOf("more", "back")

    /**
     * Inventories listing the items each storage holds, with the inventory of real items for treasure trail rewards
     */
    private val sources = mapOf(
        "cape_rack" to listOf("poh_costume_room_capes_inv" to null, "poh_costume_room_capes_inv_page2" to null),
        "magic_wardrobe" to listOf("poh_costume_room_magic_wardrobe_inv" to null),
        "fancy_dress_box" to listOf("poh_costume_room_ame_inv" to null),
        "armour_case" to listOf("poh_costume_room_armour_inv" to null, "poh_costume_room_armour_inv_page2" to null),
        "treasure_trail_1" to listOf("poh_costume_room_treasure_trail_1_inv" to "poh_costume_room_treasure_trail_1_inv_check", "poh_costume_room_treasure_trail_1a_inv" to "poh_costume_room_treasure_trail_1a_inv_check"),
        "treasure_trail_2" to listOf("poh_costume_room_treasure_trail_2_inv" to "poh_costume_room_treasure_trail_2_inv_check"),
        "treasure_trail_3" to listOf("poh_costume_room_treasure_trail_3_inv" to "poh_costume_room_treasure_trail_3_inv_check", "poh_costume_room_treasure_trail_3a_inv" to "poh_costume_room_treasure_trail_3a_inv_check"),
        "treasure_trail_4" to listOf("poh_costume_room_treasure_trail_4_inv" to "poh_costume_room_treasure_trail_4_inv_check"),
    )

    init {
        objectOperate("Search", "oak_cape_rack,teak_cape_rack,mahogany_cape_rack,gilded_cape_rack,marble_cape_rack,magic_cape_rack") { (target) ->
            openStorage(target.id, "cape_rack")
        }

        objectOperate(
            "Open",
            "oak_magic_wardrobe,carved_oak_magic_wardrobe,teak_magic_wardrobe,carved_teak_magic_wardrobe,mahogany_magic_wardrobe,gilded_magic_wardrobe,marble_magic_wardrobe," +
                "oak_toy_box,teak_toy_box,mahogany_toy_box,oak_treasure_chest,teak_treasure_chest,mahogany_treasure_chest," +
                "oak_fancy_dress_box,teak_fancy_dress_box,mahogany_fancy_dress_box,oak_armour_case,teak_armour_case,mahogany_armour_case",
        ) { (target) ->
            if (target.id.endsWith("treasure_chest")) {
                // Rewards which are already stored can always be taken out
                val levels = (1..4).filter { it <= (limit(target.id) ?: 4) || stored("treasure_trail_$it").isNotEmpty() }
                if (levels.size == 1) {
                    openStorage(target.id, "treasure_trail_${levels.first()}")
                    return@objectOperate
                }
                choice("Take which level of Treasure Trail reward?") {
                    for (level in levels) {
                        option("Level $level") {
                            openStorage(target.id, "treasure_trail_$level")
                        }
                    }
                }
                return@objectOperate
            }
            val key = storageTypes.first { target.id.endsWith(it) }
            openStorage(target.id, key)
        }

        interfaceOpened("poh_costume_room") { id ->
            interfaces.sendText(id, "title", get("house_costume_furniture", ""))
            val scrollbar = InterfaceDefinitions.getComponent(id, "scrollbar")!!.id
            val scroll = InterfaceDefinitions.getComponent(id, "scroll")!!.id
            sendScript("scrollbar_vertical", scrollbar, scroll)
            sendScript("set_scroll_height", scrollbar, scroll, rows * rowHeight, 0)
            val items = InterfaceDefinitions.getComponent(id, "items")!!.id
            sendScript("interface_inv_init", items, InventoryDefinitions.get("poh_costume_menu_inv").id, 1, rows, 0, -1, "", "", "", "", "")
            refresh()
        }

        interfaceClosed("poh_costume_room") {
            clear("house_costume_furniture")
            clear("house_costume_storage")
            clear("house_costume_limit")
            clear("house_costume_page")
        }

        interfaceOption("Close", "poh_costume_room:close") {
            closeMenu()
        }

        interfaceOption("Select", "poh_costume_room:select_*") {
            val items = slots(get("house_costume_storage") ?: return@interfaceOption)
            val page: Int = get("house_costume_page") ?: 0
            val row = it.component.removePrefix("select_").toInt() - 1
            if (row == pageRow(items, page)) {
                set("house_costume_page", if (hasNextPage(items, page)) page + 1 else 0)
                val scrollbar = InterfaceDefinitions.getComponent(it.id, "scrollbar")!!.id
                val scroll = InterfaceDefinitions.getComponent(it.id, "scroll")!!.id
                sendScript("scrollbar_resize", scrollbar, scroll, 0) // Scroll to top
                refresh()
                return@interfaceOption
            }
            if (!inOwnHouse()) {
                message("You can only store stuff in your own house.")
                return@interfaceOption
            }
            val slot = pageItems(items, page).getOrNull(row) ?: return@interfaceOption
            val item = slot.item
            val pieces = pieces(slot)
            if (containsVarbit(slot.source, item)) {
                if (inventory.spaces < pieces.size || !inventory.add(*pieces.toTypedArray())) {
                    inventoryFull()
                    return@interfaceOption
                }
                removeVarbit(slot.source, item)
            } else if (isFull(item)) {
                message("Your ${get("house_costume_furniture", "").lowercase()} can't hold any more of those.") // TODO proper message
                return@interfaceOption
            } else if (inventory.remove(*pieces.toTypedArray())) {
                addVarbit(slot.source, item)
            } else {
                message(if (pieces.size > 1) "You don't have the full set to store." else "You don't have that item to store.") // TODO proper message
                return@interfaceOption
            }
            refresh()
        }
    }

    /**
     * Guests can look at what the owner has stored, owners need to enter their bank pin first
     * https://runescape.wiki/w/Costume_room?oldid=3728405
     */
    private suspend fun Player.openStorage(furniture: String, key: String) {
        if (inOwnHouse() && !verifyBankAccess()) {
            return
        }
        set("house_costume_furniture", ObjectDefinitions.get(furniture).name)
        set("house_costume_storage", key)
        set("house_costume_limit", limit(furniture) ?: Int.MAX_VALUE)
        set("house_costume_page", 0)
        open("poh_costume_room")
    }

    private fun limit(furniture: String): Int? = Tables.intOrNull("house_storage_limits.$furniture.limit")

    /**
     * Whether the storage already holds as much as it can of the same kind as [item].
     * Cape racks only limit capes of accomplishment and treasure chests which levels of trail can be added to.
     */
    private fun Player.isFull(item: String): Boolean {
        val storage: String = get("house_costume_storage") ?: return true
        val limit = get("house_costume_limit", Int.MAX_VALUE)
        if (storage.startsWith("treasure_trail")) {
            return storage.removePrefix("treasure_trail_").toInt() > limit
        }
        var items = stored(storage)
        if (storage == "cape_rack") {
            val capes = Tables.itemList("house_accomplishment_capes.capes.items")
            if (item !in capes) {
                return false
            }
            items = items.filter { it in capes }
        }
        return items.size >= limit
    }

    private fun Player.stored(storage: String): List<String> = slots(storage).filter { collector().containsVarbit(it.source, it.item) }.map { it.item }

    /**
     * Whose costumes are stored in the furniture being used
     */
    private fun Player.collector(): Player = houseOwner() ?: this

    /**
     * An item shown on the interface, [real] is the matching item in the treasure trail check inventories.
     */
    private class Slot(val item: String, val real: Int?, val source: String)

    /**
     * The items shown for a type of [storage] in the order of their inventories
     */
    private fun slots(storage: String): List<Slot> {
        val slots = ArrayList<Slot>()
        if (storage == "toy_box") {
            Tables.itemList("house_toy_box.page.items").mapTo(slots) { Slot(it, null, "poh_toy_box") }
            Tables.itemList("house_toy_box_page2.page.items").mapTo(slots) { Slot(it, null, "poh_toy_box_page2") }
        }
        for ((source, check) in sources[storage] ?: emptyList()) {
            val ids = InventoryDefinitions.get(source).ids ?: continue
            val real = check?.let { InventoryDefinitions.get(it).ids }
            for ((index, id) in ids.withIndex()) {
                if (id == -1 || ItemDefinitions.get(id).stringId in pageButtons) {
                    continue
                }
                slots.add(Slot(ItemDefinitions.get(id).stringId, real?.getOrNull(index), source))
            }
        }
        return slots
    }

    /**
     * When there are more items than rows the last row is used to switch between pages
     */
    private fun pageItems(items: List<Slot>, page: Int): List<Slot> {
        if (items.size <= rows) {
            return items
        }
        return items.drop(page * (rows - 1)).take(rows - 1)
    }

    /**
     * The row of the "More" or "Back" button, "More" is always last and "Back" follows the final item
     */
    private fun pageRow(items: List<Slot>, page: Int): Int? {
        if (items.size <= rows) {
            return null
        }
        return if (hasNextPage(items, page)) rows - 1 else pageItems(items, page).size
    }

    /**
     * The items stored and taken for a [slot].
     * Sets list their pieces, then the treasure trail check item is used, otherwise the "_poh" display version of an item stands in for the real one.
     */
    private fun pieces(slot: Slot): List<String> {
        Rows.getOrNull("house_costume_sets.${slot.item}")?.let { return it.itemList("pieces") }
        if (slot.real != null && slot.real != -1) {
            return listOf(ItemDefinitions.get(slot.real).stringId)
        }
        return listOf(slot.item.removeSuffix("_poh"))
    }

    private fun name(item: String): String = Rows.getOrNull("house_costume_sets.$item")?.string("name") ?: ItemDefinitions.get(item).name

    private fun hasNextPage(items: List<Slot>, page: Int) = (page + 1) * (rows - 1) < items.size

    private fun Player.refresh() {
        val items = slots(get("house_costume_storage") ?: return)
        val page: Int = get("house_costume_page") ?: 0
        val visible = pageItems(items, page)
        sendInventoryItems(
            inventory = InventoryDefinitions.get("poh_costume_menu_inv").id,
            size = rows,
            items = IntArray(rows * 2) { index ->
                val row = index.rem(rows)
                val item = visible.getOrNull(row)?.item ?: if (row == pageRow(items, page)) (if (hasNextPage(items, page)) "more" else "back") else null
                when {
                    item == null -> if (index < rows) -1 else 0
                    index < rows -> ItemDefinitions.get(item).id
                    else -> 1
                }
            },
            primary = false,
        )
        for (index in 1..rows) {
            val slot = visible.getOrNull(index - 1)
            val item = slot?.item
            val text = when {
                item != null -> name(item)
                index - 1 == pageRow(items, page) -> if (hasNextPage(items, page)) "More..." else "Back"
                else -> ""
            }
            interfaces.sendText("poh_costume_room", "name_$index", text)
            interfaces.sendVisibility("poh_costume_room", "overlay_$index", slot != null && !collector().containsVarbit(slot.source, slot.item))
        }
    }

    companion object {
        private val storage = listOf(
            "poh_costume_room_capes_inv",
            "poh_costume_room_capes_inv_page2",
            "poh_costume_room_magic_wardrobe_inv",
            "poh_costume_room_ame_inv",
            "poh_costume_room_armour_inv",
            "poh_costume_room_armour_inv_page2",
            "poh_costume_room_treasure_trail_1_inv",
            "poh_costume_room_treasure_trail_1a_inv",
            "poh_costume_room_treasure_trail_2_inv",
            "poh_costume_room_treasure_trail_3_inv",
            "poh_costume_room_treasure_trail_3a_inv",
            "poh_costume_room_treasure_trail_4_inv",
            "poh_toy_box",
            "poh_toy_box_page2",
        )

        /**
         * Whether anything is stored in the furniture of the costume room
         */
        fun Player.hasStoredCostumes() = storage.any { get<List<Any>>(it)?.isNotEmpty() == true }
    }
}
