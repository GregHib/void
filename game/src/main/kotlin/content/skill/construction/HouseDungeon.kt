package content.skill.construction

import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.item
import content.skill.construction.House.Companion.closeHouseDoor
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.openHouseDoor
import content.skill.construction.HouseChallenge.Companion.announce
import content.skill.construction.HouseChallenge.Companion.guarded
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseRooms.houseRoom
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

/**
 * Dungeon furniture: doors which are locked to guests in challenge mode, oubliette cages which are always locked to them
 * and treasure room chests the owner leaves coins in for whoever kills the monster guarding them.
 * https://runescape.wiki/w/Treasure_room?oldid=3893378
 * https://rsprox.net/download/2904
 */
class HouseDungeon : Script {
    private val cooldownMinutes = 5

    init {
        val doors = "poh_dungeon_ldoor_oak_closed,poh_dungeon_rdoor_oak_closed,poh_dungeon_ldoor_steel_closed,poh_dungeon_rdoor_steel_closed,poh_dungeon_ldoor_marble_closed,poh_dungeon_rdoor_marble_closed," +
            "oak_cage_door_closed,oak_and_steel_cage_door_closed,steel_cage_door_closed,spiked_cage_door_closed,bone_cage_door_closed"

        objectOperate("Open", doors) { (target) ->
            if (inPit(target)) {
                enterPit(target)
                return@objectOperate
            }
            if (locked(target)) {
                message("The door is locked.")
                return@objectOperate
            }
            openHouseDoor(target)
        }

        objectOperate("Close", doors.replace("_closed", "_opened")) { (target) ->
            closeHouseDoor(target)
        }

        objectOperate("Pick-lock", doors) { (target) ->
            unlock(target, Skill.Thieving, "pick")
        }

        objectOperate("Force", doors) { (target) ->
            unlock(target, Skill.Strength, "force")
        }

        val chests = "wooden_treasure_crate,oak_treasure_room_chest,teak_treasure_room_chest,mahogany_treasure_room_chest,magic_treasure_room_chest"
        objectOperate("Open", chests) { (target) ->
            if (inOwnHouse()) {
                treasure(Tables.int("house_treasure_chests.${target.id}.capacity"))
            } else {
                loot(target)
            }
        }

        objectOperate("Search", chests.split(",").joinToString(",") { "${it}_opened" }) {
            message("The chest is empty.") // TODO proper message
        }
    }

    /**
     * Whether a [door] is to a dungeon pit, which has no other doors
     */
    private fun Player.inPit(door: GameObject): Boolean = room(door)?.let { houseOwner()?.houseRoom(it) } == "dungeon_pit"

    private fun Player.room(obj: GameObject): Int? = houseBase()?.let { roomPosition(it, obj.tile.zone) }

    /**
     * Anyone can go into a pit but they can't leave until the monster in it is dead
     * https://runescape.wiki/w/Dungeon_pit?oldid=3881946
     */
    private suspend fun Player.enterPit(door: GameObject) {
        val corner = door.tile.zone.tile
        val inside = tile.zone == door.tile.zone && tile.x - corner.x in 1..6 && tile.y - corner.y in 1..6
        if (inside && houseOwner()?.guarded(room(door) ?: return) == true) {
            message("You can't leave until you've killed the guardian of the pit.") // TODO proper message
            return
        }
        enterDoor(door)
    }

    private fun Player.locked(door: GameObject): Boolean = !inOwnHouse() && (door.id.contains("_cage_door") || houseOwner()?.get("house_challenge_mode", false) == true)

    /**
     * Attempts to get through a locked door using [skill], the stronger the door the harder it is unless the player has a lockpick
     * https://youtu.be/NKqwB1LLvKk?t=246
     */
    private suspend fun Player.unlock(door: GameObject, skill: Skill, action: String) {
        if (inPit(door)) {
            enterPit(door)
            return
        }
        if (!locked(door)) {
            // https://rsprox.net/download/2877
            message(if (get("house_challenge_mode", false)) "It's your door so you don't need to $action the lock." else "The door is not locked.")
            return
        }
        message("You attempt to $action the lock...", ChatType.Filter)
        val water = door.id.contains("_cage_door") && houseOwner()?.houseFurniture(room(door) ?: return, "oubliette_floor") == "tentacle_pool"
        val animation = if (skill == Skill.Strength) "force_lock" else "pick_lock"
        anim(if (water) "${animation}_in_water" else animation)
        if (skill == Skill.Strength) {
            areaSound("poh_forcedoor", door.tile)
        }
        delay(2)
        val material = door.id.removePrefix("poh_dungeon_ldoor_").removePrefix("poh_dungeon_rdoor_").removeSuffix("_closed").removeSuffix("_door")
        val row = Rows.get("house_locks.$material")
        val chance = if (skill == Skill.Thieving && inventory.contains("lockpick")) "lockpick_chance" else "chance"
        if (!Level.success(levels.get(skill), row.intRange(chance))) {
            message("You fail to $action the lock.", ChatType.Filter)
            return
        }
        message("You $action the lock and the door opens.", ChatType.Filter)
        exp(skill, row.int("xp") / 10.0)
        openHouseDoor(door)
    }

    /**
     * Whoever gets to the chest once its guardian is dead can take everything in it
     */
    private fun Player.loot(chest: GameObject) {
        val owner = houseOwner() ?: return
        val position = room(chest) ?: return
        if (!owner["house_challenge_mode", false]) {
            message("The chest is locked.") // TODO proper message
            return
        }
        if (owner.guarded(position)) {
            message("You need to kill the guardian before you can open the chest.") // TODO proper message
            return
        }
        val treasure = owner["house_treasure", 0]
        if (treasure > 0) {
            if (!inventory.add("coins", treasure)) {
                inventoryFull()
                return
            }
            owner["house_treasure"] = 0
            message("In the chest you find ${treasure.toDigitGroupString()} coins!")
            owner.announce("$name has reached the treasure: Coins x ${treasure.toDigitGroupString()}")
        } else {
            message("The chest is empty.") // TODO proper message
        }
        anim("human_openheavychest")
        chest.replace("${chest.id}_opened", ticks = TimeUnit.MINUTES.toTicks(1), collision = false) // Guessed
    }

    private suspend fun Player.treasure(capacity: Int) {
        if (get("house_challenge_mode", false)) {
            message("Only guests can open the chest when the house is in challenge mode.")
            return
        }
        item("coins_7", "Amount of treasure: <col=7f0000>${get("house_treasure", 0).toDigitGroupString()}</col>")
        choice {
            option("Add coins") {
                addTreasure(capacity)
            }
            option("Take coins") {
                // Guests can loot the chest in the meantime
                val stored = get("house_treasure", 0)
                if (stored == 0) {
                    message("The prize chest is empty.")
                } else if (inventory.add("coins", stored)) {
                    set("house_treasure", 0)
                    message("In the chest you find ${stored.toDigitGroupString()} coins!")
                } else {
                    inventoryFull()
                }
            }
        }
    }

    private suspend fun Player.addTreasure(capacity: Int) {
        val last: Int? = get("house_treasure_added")
        if (last != null && GameLoop.tick - last < TimeUnit.MINUTES.toTicks(cooldownMinutes)) {
            item("coins_7", "After you add coins to a chest, you must wait a few minutes before doing so again.")
            return
        }
        val entered = intEntry("Enter amount:")
        val space = capacity - get("house_treasure", 0)
        if (entered > space) {
            item("coins_7", "The treasure chest can only store ${capacity.toDigitGroupString()} coins.")
        }
        val amount = entered.coerceAtMost(inventory.count("coins")).coerceAtMost(space)
        if (amount > 0 && inventory.remove("coins", amount)) {
            set("house_treasure", get("house_treasure", 0) + amount)
            set("house_treasure_added", GameLoop.tick)
            item("coins_7", "You add ${amount.toDigitGroupString()} ${"coin".plural(amount)}.")
        }
    }
}
