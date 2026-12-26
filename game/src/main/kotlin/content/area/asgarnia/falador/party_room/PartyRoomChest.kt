package content.area.asgarnia.falador.party_room

import com.github.michaelbull.logging.InlineLogger
import content.entity.player.bank.pin.verifyBankAccess
import content.entity.player.dialogue.type.intEntry
import content.entity.player.inv.item.tradeable
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.config.Config
import world.gregs.config.list
import world.gregs.config.writeKey
import world.gregs.config.writeSection
import world.gregs.config.writeValue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.moveToLimit
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.stack.ItemDependentStack
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveAllToLimit
import java.io.File

/**
 * Players donate items to the Party Room chest by offering them, once accepted they belong to the room
 * and can only be won back out of a balloon.
 */
class PartyRoomChest : Script {

    private val logger = InlineLogger()

    private val Player.offered: Inventory
        get() = inventories.inventory("partyroom_tempinv")

    init {
        worldSpawn {
            load()
        }

        // https://runescape.wiki/w/Update:Patch_Notes_(17_March_2009)
        entered("falador_party_room") {
            set("no_summoning_message", "The Party Room is a familiar-free area.") // TODO proper message
        }

        exited("falador_party_room") {
            clear("no_summoning_message")
        }

        playerSpawn {
            // Offers are still in the chest interface if the player disconnected with it open
            returnOffers()
        }

        objectOperate("Open", "party_room_chest_closed") { (target) ->
            anim("open_chest")
            sound("chest_open")
            target.replace("party_room_chest_open")
        }

        objectOperate("Shut", "party_room_chest_open") { (target) ->
            anim("close_chest")
            sound("chest_close")
            target.replace("party_room_chest_closed")
        }

        objectOperate("Deposit", "party_room_chest_open") {
            // https://runescape.wiki/w/Update:Patch_Notes_(17_March_2009)
            if (!verifyBankAccess()) {
                return@objectOperate
            }
            if (PartyRoomDrop.countdown > 0) {
                // https://youtu.be/_QhME-5e_nQ
                message("The balloons will drop in ${PartyRoomDrop.time()}.")
            }
            open("party_room_dropping")
        }

        interfaceOpened("party_room_dropping") { id ->
            open("party_room_side")
            tab(Tab.Inventory)
            for (component in listOf("chest", "dropping")) {
                interfaceOptions.send(id, component)
                interfaceOptions.unlockAll(id, component, 0 until chest.size)
            }
            interfaceOptions.send(id, "offered")
            interfaceOptions.unlockAll(id, "offered", 0 until offered.size)
            sendInventory(offered)
            sendInventory(chest)
            sendInventory(dropping)
            interfaces.sendText(id, "time", PartyRoomDrop.countdown.toString())
        }

        interfaceOpened("party_room_side") { id ->
            interfaceOptions.send(id, "inventory")
            interfaceOptions.unlockAll(id, "inventory", 0 until inventory.size)
            sendInventory(inventory)
        }

        interfaceClosed("party_room_dropping") {
            close("party_room_side")
            open("inventory")
            returnOffers()
        }

        interfaceOption("Close", "party_room_dropping:close") {
            closeMenu()
        }

        interfaceOption(id = "party_room_side:inventory") { (item, _, option) ->
            offer(item, amount(option, inventory.count(item.id)))
        }

        interfaceOption(id = "party_room_dropping:offered") { (item, _, option) ->
            withdraw(item, amount(option, offered.count(item.id)))
        }

        interfaceOption("Accept", "party_room_dropping:accept") {
            accept()
        }
    }

    private suspend fun Player.amount(option: String, all: Int): Int = when (option.substringAfter("-")) {
        "1", "Deposit" -> 1
        "5" -> 5
        "10" -> 10
        "All" -> all
        "X" -> intEntry("Enter amount:")
        else -> 0
    }

    private fun Player.offer(item: Item, amount: Int) {
        // The menu can close while an amount is being entered
        if (amount < 1 || !hasOpen("party_room_dropping")) {
            return
        }
        val def = item.def
        if (def.lendTemplateId != -1 || def.dummyItem != 0 || !item.tradeable) {
            message("You can't put that item in the chest.") // TODO proper message
            return
        }
        if (inventory.moveToLimit(item.id, amount, offered) == 0) {
            message("Accept or withdraw some items before adding any more.") // TODO proper message
        }
    }

    private fun Player.withdraw(item: Item, amount: Int) {
        if (amount < 1 || !hasOpen("party_room_dropping")) {
            return
        }
        offered.moveToLimit(item.id, amount, inventory)
    }

    private fun Player.accept() {
        for (item in offered.items.filter { it.isNotEmpty() }) {
            val moved = offered.moveToLimit(item.id, item.amount, chest)
            if (moved > 0) {
                AuditLog.event(this, "party_room_donate", item.copy(amount = moved))
            }
        }
        if (!offered.isEmpty()) {
            message("There isn't enough room in the chest for all of those items.") // TODO proper message
        }
        refresh()
    }

    private fun Player.returnOffers() {
        val target = inventory
        offered.transaction {
            moveAllToLimit(target)
        }
    }

    private fun load() {
        chest.clear()
        dropping.clear()
        val file = file()
        if (!file.exists()) {
            return
        }
        Config.fileReader(file) {
            while (nextSection()) {
                val inventory = if (section() == dropping.id) dropping else chest
                while (nextPair()) {
                    val index = key().toInt()
                    val (id, amount) = list()
                    if (!ItemDefinitions.contains(id as String)) {
                        logger.warn { "Unknown item '$id' in the party room chest." }
                        continue
                    }
                    inventory.transaction { set(index, Item(id, amount as Int)) }
                }
            }
        }
    }

    companion object {
        private const val CAPACITY = 216

        /**
         * Donated items waiting for the next drop
         */
        val chest = Inventory.debug(CAPACITY, stackRule = ItemDependentStack, id = "partyroom_chestinv")

        /**
         * Items which can be found in balloons
         */
        val dropping = Inventory.debug(CAPACITY, stackRule = ItemDependentStack, id = "partyroom_dropinv")

        /**
         * Show the shared contents to everyone looking in the chest
         */
        fun refresh() {
            for (player in Players) {
                if (player.hasOpen("party_room_dropping")) {
                    player.sendInventory(chest)
                    player.sendInventory(dropping)
                }
            }
        }

        fun save() {
            val file = file()
            file.absoluteFile.parentFile.mkdirs()
            Config.atomicFileWriter(file) {
                for (inventory in listOf(chest, dropping)) {
                    writeSection(inventory.id)
                    for (index in inventory.indices) {
                        val item = inventory[index]
                        if (item.isEmpty()) {
                            continue
                        }
                        writeKey(index.toString())
                        list(2) { writeValue(if (it == 0) item.id else item.amount) }
                        write("\n")
                    }
                }
            }
        }

        // Kept in its own directory as every toml file directly in the players path is read as an account
        private fun file() = File(Settings["storage.players.path"]).resolve(Settings["storage.partyRoom.path", "party_room/chest.toml"])
    }
}
