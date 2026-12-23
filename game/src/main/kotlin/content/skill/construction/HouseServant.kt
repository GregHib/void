package content.skill.construction

import content.entity.player.bank.Bank
import content.entity.player.bank.bank
import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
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
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItemLimit.addToLimit
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ShiftItem.shiftToFreeIndex
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile

/**
 * Servants are hired from the Servants' Guild by players with two beds in their house. They run errands to the bank and sawmill,
 * serve food and drinks, show guests to the owner and expect to be paid after every eight jobs.
 * https://runescape.wiki/w/Servant?oldid=3565577
 */
class HouseServant : Script {
    init {
        npcOperate("Talk-to", "rick_2,maid_ardougne_2,cook_ardougne_2,butler_ardougne_2,demon_butler_ardougne_2") { (target) ->
            interview(target.def(this).stringId.removeSuffix("_2").removeSuffix("_ardougne"))
        }

        npcOperate("Talk-to", "chief_servant_ardougne") {
            chiefServant()
        }

        npcOperate("Talk-to", "poh_rick,poh_maid,poh_cook,poh_butler,poh_demon_butler") { (target) ->
            if (!inOwnHouse()) {
                showIn(target)
                return@npcOperate
            }
            servantSays("greeting")
            follow(target)
            choice {
                option("Go to the bank${if (servant().bool("sawmill")) "/sawmill" else ""}...") {
                    errands()
                }
                option("Misc...") {
                    chores(target)
                }
                option("Stop following me") {
                    target.mode = EmptyMode
                }
                option("You're fired") {
                    fire()
                }
            }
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

        objectOperate("Ring", "rope_bell_pull,bell_pull,posh_bell_pull") {
            anim("ring_bell_pull")
            if (!inOwnHouse()) {
                message("I'd better not do that.") // TODO proper message
                return@objectOperate
            }
            val servant: NPC? = get("house_servant_npc")
            if (servant == null) {
                message("The house has no servant.") // TODO proper message
                return@objectOperate
            }
            if (servant.hide) {
                message("Your servant is busy at the moment.") // TODO proper message
                return@objectOperate
            }
            delay(2)
            servant.tele(tile)
            follow(servant)
            servantSays("rang")
            errands()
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

    // Hiring

    private suspend fun Player.interview(id: String) {
        val row = Rows.getOrNull("house_servants.$id") ?: return
        speak(row, "offer")
        choice {
            option<Neutral>("What can you do?") {
                speak(row, "skills")
            }
            option<Neutral>("Tell me about your previous jobs.") {
                for (line in row.stringList("jobs")) {
                    npc<Neutral>(row.npc("npc"), address(row, line))
                }
                if (id == "rick") {
                    player<Neutral>("So you've been in West Ardougne?")
                    npc<Neutral>("poh_rick", "Yeah, but I ain't got the plague or nuthin'! Honest, guv!")
                }
            }
            option("You're hired!") {
                hire(id, row)
            }
        }
    }

    private suspend fun Player.hire(id: String, row: RowDefinition) {
        if (levels.get(Skill.Construction) < row.int("level")) {
            speak(row, "low_level")
            return
        }
        if (get("house_servant", "none") != "none") {
            statement("You already have a servant.")
            return
        }
        if (beds() < 2) {
            statement("You need a second bedroom with a bed for your servant to sleep in.")
            return
        }
        if (!inventory.remove("coins", wage(row))) {
            player<Neutral>("You're hired... well, I don't have the money on me, but can I owe you? I'm good for it, honest.")
            speak(row, "unpaid")
            return
        }
        set("house_servant", id)
        set("house_servant_jobs", 0)
        player<Happy>("You're hired!")
        speak(row, "hired")
    }

    private suspend fun Player.chiefServant() {
        npc<Neutral>("Welcome to the Ardougne Domestic Service Agency!")
        val hired = get("house_servant", "none") != "none"
        choice {
            if (hired) {
                option<Neutral>("I'd like to dismiss my servant, please.") {
                    npc<Neutral>("Oh dear, are you sure?")
                    choice {
                        option<Neutral>("Yes, I want to dismiss my servant.") {
                            set("house_servant", "none")
                            npc<Neutral>("Very well, you no longer have a servant.")
                        }
                        option<Neutral>("No, I'll keep my servant for now.")
                    }
                }
            } else {
                option<Neutral>("Tell me about servants.") {
                    npc<Neutral>("Do you need help around your house? Our trained, efficient workers are ready to serve you.")
                    npc<Neutral>("They can cook meals for you and your friends, make tea, serve drinks, greet guests, and even take items to and from the bank for you.")
                    npc<Neutral>("The more expensive servants will be able to make trips to the bank more quickly. Some of them can also go to the sawmill to change logs to planks for you.")
                    npc<Neutral>("Remember, you'll need to keep paying your servant. You pay them once when you hire them, and then they'll periodically ask for wages. You can dismiss your servant at any time.")
                }
            }
            option<Neutral>("Can I hire a servant?") {
                npc<Neutral>(
                    when {
                        !contains("house_location") -> "Do you even own a house? These are strictly domestic servants; they won't follow you around the world!"
                        hired -> "According to our records, one of our people is already working for you. If you want to hire a different one you will have to dismiss them."
                        beds() < 2 -> "First you'll need to make sure you have a servant's room. A servant will automatically take the second-best bedroom, leaving the best for yourself, of course! So you will need to build two bedrooms in your house."
                        else -> "Certainly! We have a number of servants here now looking for work. Why not have a chat to them and see which one you would like to hire?"
                    },
                )
            }
            option<Happy>("Thank you.")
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
        val items = Tables.get("servant_items").rows()
        val last: String? = get("house_servant_last")
        val options = items.map { it.string("name") }.toMutableList()
        val amount = get("house_servant_last_amount", 1)
        if (last != null) {
            options.add(0, "Fetch another ${if (amount > 1) "$amount " else ""}${ItemDefinitions.get(last).name.lowercase()}.")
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
        if (!deliver()) {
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
                    message("Your bank is too full to deposit any more.")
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
                    message("You don't have enough coins to pay for the planks.") // TODO proper message
                    return
                }
                carry(planks, amount)
            }
        }
        leave(task, row.int("ticks"))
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
            bank.transaction { moveToLimit(item, get("house_servant_last_amount", 1), this@finish.inventory) }
            closeBankSlot(index)
        }
        deliver(home)
        if (servant == null || !home) {
            return
        }
        servant.hide = false
        servant.tele(tile)
        follow(servant)
        weakQueue("house_servant") {
            when (task) {
                "tea" -> serveTea()
                "drinks" -> serveDrink()
                "dinner" -> serveDinner()
                else -> servantSays("returned")
            }
        }
    }

    /**
     * Hands over what the servant is carrying, or puts it in the bank when the owner isn't [home].
     * Returns false if the servant is left holding some of it as there isn't enough space.
     */
    private fun Player.deliver(home: Boolean = true): Boolean {
        val item: String = get("house_servant_item") ?: return true
        var amount = get("house_servant_amount", 0)
        for (inventory in if (home) listOf(inventory, bank) else listOf(bank, inventory)) {
            if (amount > 0) {
                inventory.transaction { amount -= addToLimit(item, amount) }
            }
        }
        if (amount > 0) {
            set("house_servant_amount", amount)
            message("Your servant is holding on to some of your items until you have space for them.") // TODO proper message
            return false
        }
        clear("house_servant_item")
        clear("house_servant_amount")
        return true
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

    private fun Player.wage(row: RowDefinition): Int {
        val wage = row.int("wage")
        // The discount is a reward so isn't given while the quest is missing
        return if (quest("love_story") == "completed") wage * 3 / 4 else wage
    }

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
        speak(row, "wage_due")
        choice {
            if (inventory.contains("coins", wage)) {
                option<Neutral>("Okay, here's ${wage.toDigitGroupString()} coins.") {
                    stay = inventory.remove("coins", wage)
                }
            } else if (bank.contains("coins", wage)) {
                option<Neutral>("Okay, take ${wage.toDigitGroupString()} coins from my bank.") {
                    // TODO proper message
                    val index = bank.indexOf("coins")
                    stay = bank.remove("coins", wage)
                    closeBankSlot(index)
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
                    unable("I can't make tea unless you have a kitchen with a stove, a sink, a larder and some shelves.")
                }
            }
            option("Serve dinner") {
                if (!built("dining_room", "dining_room_table_space")) {
                    unable("I regret that I cannot make a meal unless [sir] has a dining table for me to serve it on.")
                } else if (kitchen("kitchen_larder_space", "kitchen_stove_space", "kitchen_table_space") && cup() != null) {
                    chore("dinner")
                } else {
                    unable("I can't make a meal unless you have a kitchen with a stove, a table, a larder and some shelves.")
                }
            }
            option<Neutral>("Serve drinks please.") {
                if (barrel() == null) {
                    unable("I cannot serve drinks unless you have a kitchen with an ale barrel, [sir].")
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

    // TODO proper messages for each servant
    private suspend fun Player.unable(text: String) = npc<Neutral>(servant().npc("npc"), address(servant(), text))

    private suspend fun Player.chore(task: String) {
        val row = servant()
        if (!paid(row)) {
            return
        }
        speak(row, task)
        leave(task, 10) // Guessed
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
            }
            option<Neutral>("No thanks.")
        }
    }

    /**
     * Puts a plate of food for everyone on the dining table
     */
    private suspend fun Player.serveDinner() {
        val base = houseBase() ?: return
        val index = houseRoomIds.indices.firstOrNull { houseRoomIds[it] == "dining_room" && houseFurniture(houseRoomPositions[it], "dining_room_table_space") != null } ?: return
        val position = houseRoomPositions[index]
        val table = Tables.objList("house_furniture.${houseFurniture(position, "dining_room_table_space")}.objects").first()
        val zone = roomZone(base, position)
        val tables = zone.toCuboid().mapNotNull { GameObjects.findOrNull(it, table) }
        for (obj in tables) {
            for (x in 0 until obj.width) {
                for (y in 0 until obj.height) {
                    FloorItems.add(obj.tile.add(x, y), servant().item("food"), revealTicks = FloorItems.IMMEDIATE, disappearTicks = 300)
                }
            }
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

    private suspend fun Player.speak(row: RowDefinition, line: String) = npc<Neutral>(row.npc("npc"), address(row, row.string(line)))

    private fun Player.address(row: RowDefinition, text: String) = text
        .replace("[sir]", title())
        .replace("[Sir]", title().toSentenceCase())
        .replace("[master]", if (male) "master" else "mistress")
        .replace("[wage]", wage(row).toDigitGroupString())

    private fun Player.title() = if (male) "sir" else "madam"

    companion object {
        private const val JOBS_PER_WAGE = 8

        private fun Player.beds() = houseRoomPositions.count { houseRoom(it) == "bedroom" && houseFurniture(it, "bedroom_bed_space") != null }

        /**
         * Servants need a bed of their own to stay in the house
         */
        fun Player.spawnServant(tile: Tile) {
            removeServant()
            val row = Rows.getOrNull("house_servants.${get("house_servant", "none")}") ?: return
            if (beds() < 2) {
                return
            }
            val servant = NPCs.add(row.npc("npc"), tile)
            servant["house_owner"] = accountName
            set("house_servant_npc", servant)
        }

        /**
         * Removes the servant from the house, finishing whatever they were doing
         */
        fun Player.removeServant() {
            val servant: NPC? = remove("house_servant_npc")
            softTimers.stop("house_servant")
            if (servant != null && servant.index != -1) {
                NPCs.remove(servant)
            }
        }
    }
}
