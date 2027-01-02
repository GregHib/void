package content.skill.ranged

import content.entity.player.inv.item.drop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.MoveItem.move
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Holds four kinds of crossbow bolts, up to 255 of each.
 * https://runescape.wiki/w/Bolt_pouch?oldid=3825414
 */
class BoltPouch : Script {

    private val ordinals = listOf("first", "second", "third", "fourth")

    init {
        itemOption("Open", "bolt_pouch") {
            open("bolt_pouch")
        }

        interfaceOpened("bolt_pouch") {
            refresh()
        }

        slotChanged("worn_equipment", EquipSlot.Ammo) {
            if (interfaces.contains("bolt_pouch")) {
                refresh()
            }
        }

        // Kebbit bolts since https://runescape.wiki/w/Update:Patch_Notes_(1_April_2009)
        val bolts = Rows.get("ammo_groups.bolt").itemList("items") + listOf("barbed_bolts", "bone_bolts", "kebbit_bolts", "long_kebbit_bolts")
        itemOnItem(bolts.joinToString(","), "bolt_pouch") { bolt, _ ->
            store(bolt.id)
        }

        interfaceOption("Remove from Pouch", "bolt_pouch:slot_1,bolt_pouch:slot_2,bolt_pouch:slot_3,bolt_pouch:slot_4") {
            take(it.component.removePrefix("slot_").toInt())
        }

        interfaceOption("Wield Bolts", "bolt_pouch:slot_1,bolt_pouch:slot_2,bolt_pouch:slot_3,bolt_pouch:slot_4") {
            wield(it.component.removePrefix("slot_").toInt())
        }

        interfaceOption("Unwield Ammo", "bolt_pouch:ammo") {
            unwield()
        }

        destroyed("bolt_pouch") {
            for (bolts in empty(this)) {
                drop(tile, bolts.id, bolts.amount)
            }
        }
    }

    private fun Player.store(bolt: String) {
        val slot = SLOTS.firstOrNull { bolts(it).id == bolt } ?: SLOTS.firstOrNull { bolts(it).isEmpty() }
        if (slot == null) {
            message("Your bolt pouch can't hold any more types of bolt.") // TODO proper message
            return
        }
        val stored = bolts(slot).amount
        val amount = inventory.count(bolt).coerceAtMost(CAPACITY - stored)
        if (amount <= 0) {
            message("You can't hold any more of those bolts.")
            return
        }
        if (!inventory.remove(bolt, amount)) {
            return
        }
        set("bolt_pouch_$slot", bolt)
        set("bolt_pouch_amount_$slot", stored + amount)
        message("You add some bolts into the bolt pouch.")
        if (interfaces.contains("bolt_pouch")) {
            refresh()
        }
    }

    private fun Player.take(slot: Int) {
        val bolts = bolts(slot)
        if (bolts.isEmpty()) {
            message("There's nothing to remove in this slot.")
            return
        }
        if (!inventory.add(bolts.id, bolts.amount)) {
            inventoryFull()
            return
        }
        clear(this, slot)
        message("You remove all the bolts from the ${ordinals[slot - 1]} slot of your bolt pouch.")
        refresh()
    }

    /**
     * Ammo already worn goes to the inventory, not back into the pouch
     * https://runescape.wiki/w/Bolt_pouch
     */
    private fun Player.wield(slot: Int) {
        val bolts = bolts(slot)
        if (bolts.isEmpty()) {
            message("You don't have any bolts in this slot.")
            return
        }
        if (!hasRequirements(bolts, message = true)) {
            return
        }
        val blocked: Set<EquipSlot>? = get("blocked_equip_slots")
        if (blocked != null && blocked.contains(EquipSlot.Ammo)) {
            message(get("blocked_equip_message", "You can't equip that here."))
            return
        }
        val worn = equipped(EquipSlot.Ammo)
        val same = worn.id == bolts.id
        if (same && worn.amount > Int.MAX_VALUE - bolts.amount) {
            return
        }
        // Inside the transaction `inventory` is the worn equipment
        val backpack = inventory
        val wielded = equipment.transaction {
            if (worn.isNotEmpty() && !same) {
                move(EquipSlot.Ammo.index, backpack)
            }
            if (!failed) {
                set(EquipSlot.Ammo.index, Item(bolts.id, bolts.amount + if (same) worn.amount else 0))
            }
        }
        if (!wielded) {
            inventoryFull()
            return
        }
        clear(this, slot)
        message("You wield some bolts from your bolt pouch.")
        refresh()
    }

    private fun Player.unwield() {
        if (equipped(EquipSlot.Ammo).isEmpty()) {
            message("You're not wielding any bolts.")
            return
        }
        if (!equipment.move(EquipSlot.Ammo.index, inventory)) {
            inventoryFull()
        }
    }

    private fun Player.refresh() {
        // The client shows the amounts in the pouch from the varbits
        for (slot in SLOTS) {
            show("slot_$slot", bolts(slot))
        }
        val ammo = equipped(EquipSlot.Ammo)
        show("ammo", ammo)
        interfaces.sendText("bolt_pouch", "ammo_amount", if (ammo.isEmpty()) "0" else "<green>${ammo.amount}")
    }

    private fun Player.show(component: String, bolts: Item) {
        interfaces.sendText("bolt_pouch", "${component}_name", if (bolts.isEmpty()) "Nothing" else bolts.def.name)
        interfaces.sendVisibility("bolt_pouch", "${component}_model", bolts.isNotEmpty())
        if (bolts.isNotEmpty()) {
            interfaces.sendItem("bolt_pouch", "${component}_model", bolts)
        }
    }

    companion object {
        private val SLOTS = 1..4
        private const val CAPACITY = 255

        /**
         * Removes and returns everything held in the pouch
         */
        fun empty(player: Player): List<Item> {
            val bolts = SLOTS.map { player.bolts(it) }.filter { it.isNotEmpty() }
            for (slot in SLOTS) {
                clear(player, slot)
            }
            return bolts
        }

        private fun clear(player: Player, slot: Int) {
            player.clear("bolt_pouch_$slot")
            player.clear("bolt_pouch_amount_$slot")
        }

        private fun Player.bolts(slot: Int): Item {
            val amount = get("bolt_pouch_amount_$slot", 0)
            return if (amount == 0) Item.EMPTY else Item(get("bolt_pouch_$slot", ""), amount)
        }
    }
}
