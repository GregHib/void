package content.skill.construction

import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.isFloorFree
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import content.skill.summoning.pet.getPetHunger
import content.skill.summoning.pet.isFinalStage
import content.skill.summoning.pet.itemFor
import content.skill.summoning.pet.npcFor
import content.skill.summoning.pet.pet
import content.skill.summoning.pet.petNpc
import content.skill.summoning.pet.petRowForItem
import content.skill.summoning.pet.petRowForNpc
import content.skill.summoning.pet.sendPetDetailsStats
import content.skill.summoning.pet.stageForItem
import content.skill.summoning.pet.stageForNpc
import content.skill.summoning.pet.talkTo
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.type.Zone

/**
 * Menagerie pet houses store pets so they don't need to be carried around and feeders keep every stored pet fed and refill the hunger of those with the player.
 * Pets are moved between the pet house and the inventory like any other storage interface.
 * The small obelisk renews summoning points like any other obelisk.
 * Stored pets roam the menagerie, using versions without the pick-up option.
 */
class HouseMenagerie : Script {
    private val petHouses = "oak_pet_house,teak_pet_house,mahogany_pet_house,consecrated_pet_house,desecrated_pet_house,natural_pet_house"

    init {
        objectOperate("Store", petHouses) { (target) ->
            if (openable(target)) {
                open("pet_house")
            }
        }

        // https://runescape.wiki/w/Menagerie?oldid=3818276
        npcOperate("Interact", Tables.get("menagerie_pets").rows().joinToString(",") { it.npc("roaming") }) { (target) ->
            talkTo(target)
        }

        interfaceOpened("pet_house") { id ->
            open("pet_house_side")
            tab(Tab.Inventory)
            interfaceOptions.send(id, "items")
            interfaceOptions.unlockAll(id, "items", 0 until 15)
            interfaceOptions.send("pet_house_side", "inventory")
            interfaceOptions.unlockAll("pet_house_side", "inventory", 0 until 28)
            sendInventory(petHouse)
            sendInventory(inventory)
        }

        interfaceClosed("pet_house") {
            close("pet_house_side")
        }

        interfaceOption("Close", "pet_house:close") {
            closeMenu()
        }

        interfaceOption("Take", "pet_house:items") { (item) ->
            val pets = petHouse
            pets.transaction {
                moveToLimit(item.id, 1, this@interfaceOption.inventory)
            }
            when (pets.transaction.error) {
                is TransactionError.Full -> inventoryFull()
                else -> {
                    despawnHousePet(item.id)
                    sync()
                    // https://youtu.be/X0FDOfY6Kb4?t=77
                    // https://runescape.wiki/w/Talk:Clockwork_cat
                    message(if (item.id == "clockwork_cat") "Your clockwork cat whirrs and purrs out of the menagerie." else "You take your pet out of the menagerie.")
                }
            }
        }

        interfaceOption("Store", "pet_house_side:inventory") { (item) ->
            if (hasOpen("pet_house")) {
                storePet(item)
            }
        }

        val pets = Tables.get("pets").rows().flatMap { row -> listOfNotNull(row.itemOrNull("baby_item"), row.itemOrNull("grown_item"), row.itemOrNull("overgrown_item")) }.toSet()

        itemOnObjectOperate(pets.joinToString(","), petHouses) { (target, item) ->
            if (openable(target)) {
                storePet(item)
            }
        }

        objectOperate("Feed-all", "oak_pet_feeder,teak_pet_feeder,mahogany_pet_feeder") {
            if (!inOwnHouse()) {
                message("You can only do that in your own house.") // TODO proper message
                return@objectOperate
            }
            feedAll()
        }
    }

    /**
     * Whether the player can use their [house], limiting it to the number of pets it can hold
     */
    private suspend fun Player.openable(house: GameObject): Boolean {
        if (!inOwnHouse()) {
            message("You can only do that in your own house.")
            return false
        }
        if (get("house_build_mode", false)) {
            // https://youtu.be/7VRYU4UqbYo?t=400
            statement("You cannot do that in building mode.")
            return false
        }
        movePets()
        set("house_pet_limit", Tables.intOrNull("house_storage_limits.${house.id}.limit") ?: 15)
        return true
    }

    private fun Player.storePet(item: Item) {
        val row = petRowForItem(item.id)
        if (row == null) {
            message("You can only store pets in the pet house.") // TODO proper message
            return
        }
        // https://runescape.wiki/w/Menagerie?oldid=3818276
        if (!row.isFinalStage(item.id)) {
            message("Your pet needs to be fully grown to live in the pet house.") // TODO proper message
            return
        }
        val pets = petHouse
        val limit = get("house_pet_limit", 15)
        if (pets.items.count { it.isNotEmpty() } >= limit) {
            // https://rsprox.net/download/2782
            message("The pet house is full. Only $limit creatures can live in this kind of pet house.")
            return
        }
        if (inventory.remove(item.id)) {
            pets.add(item.id)
            // The feeder keeps stored pets fed
            if (get("pet_active_item", "") != item.id) {
                feed(row.rowId)
            }
            spawnHousePet(item.id)
            sync()
            // https://youtu.be/7VRYU4UqbYo?t=519
            // https://runescape.wiki/w/Talk:Clockwork_cat
            message(if (item.id == "clockwork_cat") "Your clockwork cat tick-tocks into the menagerie." else "Your pet clambers into the pet house.")
        }
    }

    /**
     * Moves pets stored before pet houses had an interface into the pet house inventory
     */
    private fun Player.movePets() {
        val stored: List<String> = remove("house_pets") ?: return
        for (pet in stored) {
            petHouse.add(pet)
        }
    }

    private fun Player.feed(pet: String) {
        clear("pet_${pet}_hunger")
        clear("pet_${pet}_warn")
    }

    private fun Player.sync() {
        sendInventory(petHouse)
        sendInventory(inventory)
    }

    /**
     * Fills the hunger of the pet following the player and any in their inventory.
     * Stored pets don't get hungry so there is nothing to do for them.
     * https://runescape.wiki/w/Menagerie?oldid=3818276
     */
    private fun Player.feedAll() {
        val pets = (inventory.items.map { it.id } + get("pet_active_item", "")).filter { it.isNotBlank() }.mapNotNull { petRowForItem(it)?.rowId }.toSet()
        if (pets.isEmpty()) {
            message("You have no pets with you.") // TODO proper message
            return
        }
        val hungry = pets.filter { getPetHunger(it) > 0 }
        if (hungry.isEmpty()) {
            message("Your pets aren't hungry.") // TODO proper message
            return
        }
        for (pet in hungry) {
            feed(pet)
        }
        if (pet != null) {
            sendPetDetailsStats()
        }
        anim("climb_down")
        message("You fill the feeder and your pets happily eat.") // TODO proper message
    }

    private fun Player.despawnHousePet(item: String) {
        val pets = housePets
        val index = pets.indexOfFirst { it.petItem() == item }
        if (index == -1) {
            return
        }
        NPCs.remove(pets.removeAt(index))
    }

    /**
     * The pet item a roaming pet came from, found by going back through the pet's menagerie version to its normal npc
     */
    private fun NPC.petItem(): String? {
        val npc = petNpc()
        val row = petRowForNpc(npc) ?: return null
        return row.stageForNpc(npc)?.let { row.itemFor(it) }
    }

    companion object {
        private val Player.petHouse: Inventory
            get() = inventories.inventory("pet_house")

        private val Player.housePets: MutableList<NPC>
            get() = get("house_pet_npcs") ?: mutableListOf<NPC>().also { set("house_pet_npcs", it) }

        fun Player.spawnHousePets(base: Zone) {
            despawnHousePets()
            for (pet in petHouse.items) {
                if (pet.isNotEmpty()) {
                    spawnHousePet(pet.id, base)
                }
            }
        }

        private fun Player.spawnHousePet(item: String, base: Zone? = houseBase()) {
            if (base == null || !inOwnHouse() || get("house_build_mode", false)) {
                return
            }
            val row = petRowForItem(item) ?: return
            val npc = row.stageForItem(item)?.let { row.npcFor(it) } ?: return
            val roaming = Rows.getOrNull("menagerie_pets.$npc")?.npcOrNull("roaming") ?: return
            val rooms = houseRoomIds.indices.filter { houseRoomIds[it] == "menagerie" }.map { roomZone(base, houseRoomPositions[it]) }
            val tiles = rooms.flatMap { room -> room.toCuboid().filter(::isFloorFree) }
            val tile = tiles.randomOrNull() ?: return
            val spawned = NPCs.add(roaming, tile)
            spawned.mode = Wander(spawned, tile)
            housePets.add(spawned)
        }

        fun Player.despawnHousePets() {
            val pets: MutableList<NPC> = remove("house_pet_npcs") ?: return
            for (npc in pets) {
                NPCs.remove(npc)
            }
        }
    }
}
