package content.skill.construction

import content.entity.player.bank.Bank
import content.entity.player.bank.bank
import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.bank.pin.verifyBankAccess
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.inv.item.addOrDrop
import content.quest.quest
import content.skill.construction.House.Companion.changeFloor
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.houseSpawn
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.HouseFurniture.Companion.pick
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.roomLevel
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseRooms.houseRoom
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItemLimit.addToLimit
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ShiftItem.shiftToFreeIndex
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile

/**
 * Servants are hired from the Servants' Guild by players with two beds in their house. They run errands to the bank and sawmill,
 * serve food and drinks, show guests to the owner and expect to be paid after every eight jobs.
 * https://runescape.wiki/w/Servant?oldid=3565577
 */
class HouseServant : Script {
    init {
        npcOperate("Talk-to", "poh_rick,poh_maid,poh_cook,poh_butler,poh_demon_butler") { (target) ->
            talk(target)
        }

        npcOperate("Fetch-from-bank", "poh_rick,poh_maid,poh_cook,poh_butler,poh_demon_butler") { (target) ->
            if (!inOwnHouse()) {
                showIn(target)
                return@npcOperate
            }
            follow(target)
            fetch()
        }

        itemOnNPCOperate("*", "poh_rick,poh_maid,poh_cook,poh_butler,poh_demon_butler") { (target, item) ->
            if (!inOwnHouse()) {
                showIn(target)
                return@itemOnNPCOperate
            }
            follow(target)
            hand(item)
        }

        variableSet("house_servant_rang") { _, _, rang ->
            if (rang == true) {
                answer()
            }
        }

        // Anything which was still being carried when the server went down
        playerSpawn {
            deliver(home = false)
        }

        timerStart("house_servant") { get("house_servant_ticks", 1) }

        timerTick("house_servant") { Timer.CANCEL }

        timerStop("house_servant") {
            finish()
        }
    }

    private suspend fun Player.talk(servant: NPC) {
        if (!inOwnHouse()) {
            showIn(servant)
            return
        }
        follow(servant)
        if (!handOver()) {
            return
        }
        servantSays("greeting")
        choice {
            option("Go to the bank${if (servant().bool("sawmill")) "/sawmill" else ""}...") {
                errands()
            }
            option("Misc...") {
                chores(servant)
            }
            option("Stop following me") {
                servant.mode = EmptyMode
            }
            option("You're fired") {
                fire()
            }
        }
    }

    /**
     * Answers the bell-pull, which has already brought the servant over
     */
    private fun Player.answer() {
        clear("house_servant_rang")
        val servant: NPC = get("house_servant_npc") ?: return
        follow(servant)
        queue("house_servant") {
            servantSays("rang")
            errands()
        }
    }

    // Errands

    private suspend fun Player.errands() {
        choice {
            option<Neutral>("Can you take something to the bank for me?") {
                servantSays("bank")
            }
            option<Neutral>("Can you fetch something from the bank for me?") {
                fetch()
            }
            if (servant().bool("sawmill")) {
                option<Neutral>("Can you take something to the sawmill for me?") {
                    servantSays("logs")
                }
            }
            option("Never mind.")
        }
    }

    private suspend fun Player.fetch() {
        if (!verifyBankAccess()) {
            return
        }
        val items = Tables.get("servant_items").rows()
        val last: String? = get("house_servant_last")
        val options = items.map { it.string("name") }.toMutableList()
        val amount = get("house_servant_last_amount", 1)
        if (last != null) {
            options.add(0, "Fetch another ${if (amount > 1) "$amount " else ""}${ItemDefinitions.get(last).name.lowercase().plural(amount)}.")
        }
        val index = pick(options, title = "What would you like from the bank?")
        when {
            index == -1 -> return
            last != null && index == 0 -> send("fetch", last, amount)
            else -> send("fetch", items[if (last == null) index else index - 1].rowId, intEntry("Enter amount:"))
        }
    }

    /**
     * Asks what to do with an [item] handed to a servant
     */
    private suspend fun Player.hand(item: Item) {
        val unnoted = if (item.isNote) item.noted?.id ?: return else item.id
        if (Rows.getOrNull("bones.$unnoted") != null) {
            servantSays("bones")
            return
        }
        if (item.def["unbankable", 0] != 0) {
            message("This item cannot be banked.")
            return
        }
        val plank = plank(item.id)
        choice {
            if (item.isNote) {
                option("Un-cert") {
                    send("uncert", item.id, intEntry("Enter amount:"))
                }
            }
            if (plank != null && servant().bool("sawmill")) {
                option("Sawmill") {
                    val amount = intEntry("Enter amount:").coerceAtMost(inventory.count(item.id)).coerceAtMost(servant().int("capacity"))
                    val fee = amount * Tables.int("sawmill_prices.${item.id}.cost")
                    if (amount > 0) {
                        speak(servant(), "cost", "[cost]" to fee.toDigitGroupString())
                        choice("Convert the planks for ${fee.toDigitGroupString()} coins?") {
                            option("Yes") {
                                send("sawmill", item.id, amount)
                            }
                            option("No")
                        }
                    }
                }
            }
            option("Bank") {
                send("bank", item.id, intEntry("Enter amount:"))
            }
            option("Never mind")
        }
    }

    /**
     * Sends the servant away with up to as many of [item] as they can carry. Anything they're given is brought back when they return,
     * or banked if the owner has left the house by then.
     */
    private suspend fun Player.send(task: String, item: String, entered: Int) {
        if (!handOver()) {
            return
        }
        val row = servant()
        val available = if (task == "fetch") bank.count(item) else inventory.count(item)
        val amount = entered.coerceAtMost(row.int("capacity")).coerceAtMost(available)
        if (task == "fetch" && available == 0) {
            servantSays("missing")
            return
        }
        if (amount <= 0 || !paid(row)) {
            return
        }
        when (task) {
            "fetch" -> {
                set("house_servant_last", item)
                set("house_servant_last_amount", amount)
            }
            "bank" -> {
                val banked = Item(item).noted?.takeIf { Item(item).isNote }?.id ?: item
                var added = 0
                inventory.transaction {
                    added = link(bank).addToLimit(banked, amount)
                    if (added == 0) {
                        error = TransactionError.Full()
                    }
                    remove(item, added)
                }
                if (inventory.transaction.error != TransactionError.None) {
                    servantSays("bank_full")
                    return
                }
            }
            "uncert" -> {
                val unnoted = Item(item).noted?.id ?: return
                if (!inventory.remove(item, amount)) {
                    return
                }
                carry(unnoted, amount)
            }
            "sawmill" -> {
                val planks = plank(item) ?: return
                inventory.transaction {
                    remove("coins", amount * Tables.int("sawmill_prices.$item.cost"))
                    remove(item, amount)
                }
                if (inventory.transaction.error != TransactionError.None) {
                    player<Sad>("Oh dear, I can't afford that.")
                    return
                }
                carry(planks, amount)
            }
        }
        leave(task, row.int("ticks"))
        when (task) {
            "bank" -> speak(row, "banking")
            "sawmill" -> speak(row, "sawing")
        }
    }

    /**
     * What the servant is holding is saved until it's delivered so it can't be lost
     */
    private fun Player.carry(item: String, amount: Int) {
        set("house_servant_item", item)
        set("house_servant_amount", amount)
    }

    private fun plank(logs: String): String? = Tables.get("planks").rows().firstOrNull { it.item("log") == logs }?.item("plank")

    private fun Player.leave(task: String, ticks: Int) {
        inc("house_servant_jobs")
        set("house_servant_task", task)
        set("house_servant_ticks", ticks)
        val servant: NPC = get("house_servant_npc") ?: return
        servant.mode = EmptyMode
        servant.hide = true
        softTimers.start("house_servant")
    }

    /**
     * Finishes the servants job, anything they were carrying is put in the bank if there's nobody to give it to
     */
    private fun Player.finish() {
        val task: String = remove("house_servant_task") ?: return
        val servant: NPC? = get("house_servant_npc")
        val home = servant != null && inOwnHouse()
        if (task == "fetch" && home) {
            val item: String = get("house_servant_last") ?: return
            val index = bank.indexOf(item)
            val amount = bank.removeToLimit(item, get("house_servant_last_amount", 1))
            closeBankSlot(index)
            carry(item, amount)
        }
        deliver(home)
        if (servant == null || !home) {
            return
        }
        servant.hide = false
        servant.tele(tile)
        follow(servant)
        // The owner could be busy, so chores wait for them unless they leave the house
        queue("house_servant") {
            if (get<NPC>("house_servant_npc") !== servant) {
                return@queue
            }
            when (task) {
                "tea" -> serveTea()
                "drinks" -> serveDrink()
                "dinner" -> serveDinner()
                else -> returned()
            }
        }
    }

    /**
     * The servant waits with anything there isn't space for
     */
    private suspend fun Player.returned() {
        val waiting = get("house_servant_amount", 0)
        if (waiting == 0) {
            servantSays("returned")
        } else {
            speak(servant(), "returned_full", "[count]" to waiting.toString())
        }
    }

    /**
     * Gives the player what the servant has been waiting with, returning false when they're not free for another job yet
     */
    private suspend fun Player.handOver(): Boolean {
        if (!contains("house_servant_item")) {
            return true
        }
        deliver(home = true)
        returned()
        if (!contains("house_servant_item")) {
            return true
        }
        choice {
            option<Neutral>("Take them back to the bank please.") {
                deliver(home = false)
            }
            option<Neutral>("Thanks.")
        }
        return false
    }

    /**
     * Moves the items after an emptied bank slot down, the same as withdrawing the last of an item
     */
    private fun Player.closeBankSlot(index: Int) {
        if (index == -1 || bank[index].isNotEmpty()) {
            return
        }
        bank.transaction { shiftToFreeIndex(index) }
        Bank.decreaseTab(this, Bank.getTab(this, index))
    }

    // Wages

    /**
     * Servants ask for their wage before their seventh job since being paid and leave if they still haven't been by their eighth
     */
    private suspend fun Player.paid(row: RowDefinition): Boolean {
        val jobs = get("house_servant_jobs", 0)
        if (jobs < 6) {
            return true
        }
        val wage = wage(row)
        var stay = false
        speak(row, if (jobs == 6 && row.stringOrNull("wage_soon") != null) "wage_soon" else "wage_due")
        choice {
            if (inventory.contains("coins", wage)) {
                option<Neutral>("Okay, here's ${wage.toDigitGroupString()} coins.") {
                    stay = inventory.remove("coins", wage)
                }
            } else if (bank.contains("coins", wage)) {
                option<Neutral>("Okay, take ${wage.toDigitGroupString()} coins from my bank.") {
                    // TODO proper message
                    if (verifyBankAccess()) {
                        val index = bank.indexOf("coins")
                        stay = bank.remove("coins", wage)
                        closeBankSlot(index)
                    }
                }
            }
            option<Neutral>("I'll pay you later.")
            option<Neutral>("You're fired!") {
                dismiss()
            }
        }
        if (get("house_servant", "none") == "none") {
            return false
        }
        if (stay) {
            // Paying early doesn't bring the next payment forward
            set("house_servant_jobs", jobs - JOBS_PER_WAGE)
            speak(row, "paid")
            return true
        }
        if (jobs >= 7) {
            dismiss()
            return false
        }
        return true
    }

    private suspend fun Player.fire() {
        choice("Do you really want to fire your servant?") {
            option("Yes") {
                player<Neutral>("You're fired!")
                dismiss()
            }
            option("No")
        }
    }

    private suspend fun Player.dismiss() {
        val row = servant()
        set("house_servant", "none")
        removeServant()
        speak(row, "fired")
    }

    // Chores

    private suspend fun Player.chores(servant: NPC) {
        choice {
            option("Make tea") {
                if (kitchen("kitchen_larder_space", "kitchen_sink_space", "kitchen_stove_space") && cup() != null) {
                    chore("tea")
                } else {
                    servantSays("no_kitchen")
                    kitchenNeeds()
                }
            }
            option("Serve dinner") {
                dinner()
            }
            option<Neutral>("Serve drinks please.") {
                if (barrel() == null) {
                    servantSays("no_ale")
                } else {
                    chore("drinks")
                }
            }
            option<Neutral>("Stay at the entrance and greet guests.") {
                servantSays("greet")
                servant.mode = EmptyMode
                servant.tele(houseSpawn(houseBase() ?: return@option))
            }
        }
    }

    // https://rsprox.net/download/2934
    private suspend fun Player.kitchenNeeds() = statement("Your kitchen must contain:<br><col=800000>A larder<br><col=800000>A stove<br><col=800000>A sink<br><col=800000>Kitchen shelves")

    /**
     * Servants agree to make dinner before finding anything they need for it is missing, and ask for the same kitchen as for tea
     * https://rsprox.net/download/2933
     */
    private suspend fun Player.dinner() {
        val row = servant()
        if (!paid(row)) {
            return
        }
        speak(row, "dinner")
        if (!built("dining_room", "dining_room_table_space")) {
            servantSays("no_table")
            return
        }
        if (!kitchen("kitchen_larder_space", "kitchen_sink_space", "kitchen_stove_space") || cup() == null) {
            servantSays("no_kitchen")
            kitchenNeeds()
            return
        }
        // https://rsprox.net/download/2946
        leave("dinner", 40)
    }

    private suspend fun Player.chore(task: String) {
        val row = servant()
        if (!paid(row)) {
            return
        }
        speak(row, task)
        // https://rsprox.net/download/2946
        leave(task, if (task == "drinks") 20 else 40)
    }

    private suspend fun Player.serveTea() {
        val cup = cup() ?: return
        servantSays("milk")
        choice {
            option<Neutral>("Yes please.") {
                addOrDrop("cup_of_tea_${cup}_milky")
            }
            option<Neutral>("No thanks.") {
                addOrDrop("cup_of_tea_$cup")
            }
            option<Neutral>("Actually I don't want any.")
        }
    }

    private suspend fun Player.serveDrink() {
        val barrel = barrel() ?: return
        servantSays("drink")
        choice {
            option<Neutral>("Yes please!") {
                addOrDrop("${barrel.removeSuffix("_barrel")}_player_owned_house")
                if (servant().stringOrNull("served") != null) {
                    servantSays("served")
                }
            }
            option<Neutral>("No thanks.")
        }
    }

    /**
     * Puts a plate of food on the dining table for each player in the house, an owner on their own gets one whether or not they're sat down
     * https://rsprox.net/download/304
     */
    private suspend fun Player.serveDinner() {
        val base = houseBase() ?: return
        val index = houseRoomIds.indices.firstOrNull { houseRoomIds[it] == "dining_room" && houseFurniture(houseRoomPositions[it], "dining_room_table_space") != null } ?: return
        val position = houseRoomPositions[index]
        val table = Tables.objList("house_furniture.${houseFurniture(position, "dining_room_table_space")}.objects").first()
        val tables = roomZone(base, position).toCuboid().mapNotNull { GameObjects.findOrNull(it, table) }
        val places = tables.flatMap { obj -> (0 until obj.width).flatMap { x -> (0 until obj.height).map { y -> obj.tile.add(x, y) } } }
        val diners = Players.count { it.get<String>("house_owner") == accountName }
        for (tile in places.take(diners)) {
            FloorItems.add(tile, servant().item("food"), revealTicks = FloorItems.IMMEDIATE, disappearTicks = 300)
        }
        servantSays("returned")
    }

    private fun Player.kitchen(vararg hotspots: String) = houseRoomPositions.any { position -> houseRoom(position) == "kitchen" && hotspots.all { houseFurniture(position, it) != null } }

    private fun Player.built(room: String, hotspot: String) = houseRoomPositions.any { houseRoom(it) == room && houseFurniture(it, hotspot) != null }

    private fun Player.barrel(): String? = houseRoomPositions.firstNotNullOfOrNull { houseFurniture(it, "kitchen_barrel_space") }

    /**
     * The best cups on the kitchen shelves
     */
    private fun Player.cup(): String? {
        val shelves = houseRoomPositions.flatMap { listOfNotNull(houseFurniture(it, "kitchen_shelf_space"), houseFurniture(it, "kitchen_shelf_space_2")) }
        val items = shelves.flatMap { Tables.itemListOrNull("house_storage.$it.items") ?: emptyList() }
        return when {
            "porcelain_cup_gold" in items -> "gold"
            "porcelain_cup_white" in items -> "white"
            "empty_cup_player_owned_house" in items -> "clay"
            else -> null
        }
    }

    // Guests

    /**
     * Offers to take a guest to the owner of the house
     */
    private suspend fun Player.showIn(servant: NPC) {
        val owner = houseOwner() ?: return
        val room = ownersRoom()
        if (room == null) {
            npc<Neutral>(servant.id, "Sorry, I only serve my master.") // TODO proper message
            return
        }
        npc<Neutral>(servant.id, "${owner.name} is entertaining in the $room. Would ${title()} care to follow me?")
        choice {
            option<Neutral>("Yes please.") {
                if (ownersRoom() == null) {
                    npc<Neutral>(servant.id, "Sorry, I only serve my master.") // TODO proper message
                } else {
                    changeFloor(owner.tile)
                }
            }
            option<Neutral>("No thanks.")
        }
    }

    /**
     * The room the owner is in, or null if the player can't be taken there. Servants don't lead anyone out of cages, or past the dungeons locks
     */
    private fun Player.ownersRoom(): String? {
        val owner = houseOwner() ?: return null
        val base = houseBase() ?: return null
        val from = roomPosition(base, tile.zone) ?: return null
        val to = roomPosition(base, owner.tile.zone) ?: return null
        if (contains("house_caged") || roomLevel(from) == DUNGEON_LEVEL || roomLevel(to) == DUNGEON_LEVEL) {
            return null
        }
        return owner.houseRoom(to)?.toSentenceCase()?.lowercase()
    }

    private fun Player.follow(servant: NPC) {
        if (servant.mode !is Follow) {
            servant.mode = Follow(servant, this)
        }
    }

    private fun Player.servant(): RowDefinition = Rows.get("house_servants.${get("house_servant", "none")}")

    private suspend fun Player.servantSays(line: String) = speak(servant(), line)

    companion object {
        private const val JOBS_PER_WAGE = 8

        /**
         * Beds in the house, a servant sleeps in the second
         */
        fun Player.beds() = houseRoomPositions.count { houseRoom(it) == "bedroom" && houseFurniture(it, "bedroom_bed_space") != null }

        fun Player.wage(row: RowDefinition): Int {
            val wage = row.int("wage")
            // The discount is a reward so isn't given while the quest is missing
            return if (quest("love_story") == "completed") wage * 3 / 4 else wage
        }

        suspend fun Player.speak(row: RowDefinition, line: String, vararg values: Pair<String, String>) {
            say(row, values.fold(row.string(line)) { result, (key, value) -> result.replace(key, value) })
        }

        /**
         * Some servants speak in their own [colour], which has to be repeated for every line
         */
        suspend fun Player.say(row: RowDefinition, line: String) {
            val text = address(row, line)
            val colour = row.stringOrNull("colour")
            if (colour == null) {
                npc<Neutral>(row.npc("npc"), text)
                return
            }
            npc<Neutral>(row.npc("npc"), get<FontDefinitions>().get("q8_full").splitLines(text, 380).joinToString("\n") { "<col=$colour>$it" })
        }

        private fun Player.address(row: RowDefinition, text: String) = text
            .replace("[sir]", title())
            .replace("[Sir]", title().toSentenceCase())
            .replace("[master]", if (male) "master" else "mistress")
            .replace("[wage]", wage(row).toDigitGroupString())
            .replace("[level]", levels.get(Skill.Construction).toString())

        private fun Player.title() = if (male) "sir" else "madam"

        /**
         * Servants need a bed of their own to stay in the house
         */
        fun Player.spawnServant(tile: Tile) {
            removeServant()
            val row = Rows.getOrNull("house_servants.${get("house_servant", "none")}") ?: return
            if (beds() < 2) {
                // https://youtu.be/kLYcT26KFRE?t=40
                message("You have no secondary bedroom for your servant. Your servant will not return until you build one.")
                return
            }
            val servant = NPCs.add(row.npc("npc"), tile)
            servant["house_owner"] = accountName
            set("house_servant_npc", servant)
        }

        /**
         * Hands over what the servant is carrying, or banks it when the owner isn't [home]. Anything there's no space for is kept
         */
        private fun Player.deliver(home: Boolean) {
            val item: String = get("house_servant_item") ?: return
            var amount = get("house_servant_amount", 0)
            for (inventory in if (home) listOf(inventory) else listOf(bank, inventory)) {
                if (amount > 0) {
                    inventory.transaction { amount -= addToLimit(item, amount) }
                }
            }
            if (amount > 0) {
                set("house_servant_amount", amount)
                return
            }
            clear("house_servant_item")
            clear("house_servant_amount")
        }

        /**
         * Removes the servant from the house, finishing whatever they were doing
         */
        fun Player.removeServant() {
            val servant: NPC? = remove("house_servant_npc")
            softTimers.stop("house_servant")
            deliver(home = false)
            if (servant != null && servant.index != -1) {
                NPCs.remove(servant)
            }
        }
    }
}
