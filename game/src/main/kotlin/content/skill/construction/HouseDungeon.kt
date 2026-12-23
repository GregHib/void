package content.skill.construction

import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.skill.construction.House.Companion.closeHouseDoor
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.openHouseDoor
import content.skill.construction.HouseChallenge.Companion.guarded
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseRooms.houseRoom
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Dungeon furniture: doors which are locked to guests in challenge mode, oubliette cages which are always locked to them
 * and treasure room chests the owner leaves coins in for whoever kills the monster guarding them.
 * https://runescape.wiki/w/Treasure_room?oldid=3893378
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
                message("The door is locked.") // TODO proper message
                return@objectOperate
            }
            openHouseDoor(target)
        }

        objectOperate("Close", doors.replace("_closed", "_opened")) { (target) ->
            closeHouseDoor(target)
        }

        objectOperate("Pick-lock", doors) { (target) ->
            unlock(target, Skill.Thieving, "You attempt to pick the lock...", "You fail to pick the lock.") // TODO proper messages
        }

        objectOperate("Force", doors) { (target) ->
            unlock(target, Skill.Strength, "You attempt to force the door...", "You fail to force the door.") // TODO proper messages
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
     * Attempts to get through a locked door using [skill], the stronger the door the harder it is
     */
    private suspend fun Player.unlock(door: GameObject, skill: Skill, attempt: String, fail: String) {
        if (inPit(door)) {
            enterPit(door)
            return
        }
        if (!locked(door)) {
            message("The door is not locked.")
            return
        }
        message(attempt, ChatType.Filter)
        val water = door.id.contains("_cage_door") && houseOwner()?.houseFurniture(room(door) ?: return, "oubliette_floor") == "tentacle_pool"
        val animation = if (skill == Skill.Strength) "force_lock" else "pick_lock"
        anim(if (water) "${animation}_in_water" else animation)
        if (skill == Skill.Strength) {
            areaSound("poh_forcedoor", door.tile)
        }
        delay(2)
        val material = door.id.removePrefix("poh_dungeon_ldoor_").removePrefix("poh_dungeon_rdoor_").removeSuffix("_closed").removeSuffix("_cage_door")
        val strength = Tables.int("house_locks.$material.strength")
        if (random.nextInt(levels.get(skill) + 1) < random.nextInt(strength + 1)) {
            message(fail, ChatType.Filter)
            return
        }
        enterDoor(door)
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
            message("You find ${treasure.toDigitGroupString()} coins in the chest.") // TODO proper message
        } else {
            message("The chest is empty.") // TODO proper message
        }
        anim("human_openheavychest")
        chest.replace("${chest.id}_opened", ticks = TimeUnit.MINUTES.toTicks(1), collision = false) // Guessed
    }

    private suspend fun Player.treasure(capacity: Int) {
        val treasure = get("house_treasure", 0)
        choice("The chest holds ${treasure.toDigitGroupString()} coins.") {
            // TODO proper message
            option("Add coins") {
                addTreasure(capacity)
            }
            option("Take coins") {
                val entered = intEntry("How many coins would you like to take?")
                // Guests can loot the chest in the meantime
                val stored = get("house_treasure", 0)
                val amount = entered.coerceAtMost(stored)
                if (amount > 0 && inventory.add("coins", amount)) {
                    set("house_treasure", stored - amount)
                }
            }
            option("Cancel")
        }
    }

    private suspend fun Player.addTreasure(capacity: Int) {
        val last: Int? = get("house_treasure_added")
        if (last != null && GameLoop.tick - last < TimeUnit.MINUTES.toTicks(cooldownMinutes)) {
            message("You must wait five minutes between adding treasure to your chest.") // TODO proper message
            return
        }
        val space = capacity - get("house_treasure", 0)
        if (space <= 0) {
            message("The chest can't hold any more coins.") // TODO proper message
            return
        }
        val amount = intEntry("How many coins would you like to add?").coerceAtMost(inventory.count("coins")).coerceAtMost(space)
        if (amount > 0 && inventory.remove("coins", amount)) {
            set("house_treasure", get("house_treasure", 0) + amount)
            set("house_treasure_added", GameLoop.tick)
        }
    }
}
