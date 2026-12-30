package content.skill.construction

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.skill.construction.House.Companion.buildLevel
import content.skill.construction.House.Companion.freeBuild
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.HouseConnections.connectStairs
import content.skill.construction.HouseCostumeRoom.Companion.hasStoredCostumes
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.GROUND_LEVEL
import content.skill.construction.HouseGrid.HOUSE_CENTRE
import content.skill.construction.HouseGrid.roomAbove
import content.skill.construction.HouseGrid.roomBelow
import content.skill.construction.HouseGrid.roomLevel
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomSide
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.exitPortals
import content.skill.construction.HouseHotspots.returnedItems
import content.skill.construction.HouseLoader.loadHouse
import content.skill.construction.HouseLoader.roomTemplate
import content.skill.construction.HouseRooms.addHouseRoom
import content.skill.construction.HouseRooms.houseRoom
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import content.skill.construction.HouseRooms.moveHouseRoom
import content.skill.construction.HouseRooms.removeHouseRoom
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.type.Zone

class RoomCreation(val dynamicZones: DynamicZones) : Script {
    // Levels at which the buildable area grows from 3x3 up to 7x7 rooms
    private val sizeLevels = intArrayOf(15, 30, 45, 60)

    init {
        objectOperate("Build", "door_hotspot*") { (target) ->
            val base = houseBase()
            if (base == null || !inOwnHouse() || !get("house_build_mode", false)) {
                return@objectOperate
            }
            val zone = target.tile.zone
            val room = if (tile.zone == zone) zone.add(roomSide(target.tile)) else zone
            val position = roomPosition(base, room)
            val existing = position?.let { houseRoom(it) }
            if (position != null && existing != null) {
                removeRoom(position, existing)
                return@objectOperate
            }
            val range = buildRange()
            if (room.x - base.x - 1 !in range) {
                message("Your house is already at the maximum width.")
                return@objectOperate
            }
            if (room.y - base.y - 1 !in range) {
                message("Your house is already at the maximum height.")
                return@objectOperate
            }
            // Rooms can still be moved when there isn't space for any more
            if (position == null || (houseRoomIds.none { Tables.bool("house_rooms.$it.movable") } && !hasRoomSpace())) {
                return@objectOperate
            }
            if (roomLevel(position) > GROUND_LEVEL && roomBelow(position) !in houseRoomPositions) {
                statement("You can't build a room that would have no room to support it.")
                return@objectOperate
            }
            if (roomLevel(position) > GROUND_LEVEL && Tables.bool("house_rooms.${houseRoom(roomBelow(position))}.outdoor")) {
                statement("You can't build a room that would have no room to support it.")
                return@objectOperate
            }
            set("house_preview_position", position)
            open("room_creation")
        }

        interfaceOption("Build", "room_creation:*") {
            close("room_creation")
            val position: Int = get("house_preview_position") ?: return@interfaceOption
            if (!canBuildRoom(it.component, position)) {
                return@interfaceOption
            }
            if (existingRoom(it.component) == null) {
                if (!hasRoomSpace()) {
                    return@interfaceOption
                }
            } else if (!moveRoom(it.component, position)) {
                return@interfaceOption
            }
            set("house_preview_room", it.component)
            set("house_preview_rotation", 0)
            walkTrigger { clearPreview() }
            preview()
        }
    }

    /**
     * Asks to move the only [room] of its type to [position], its furniture moves along with it
     */
    private suspend fun Player.moveRoom(room: String, position: Int): Boolean {
        val existing = existingRoom(room) ?: return false
        // https://rsprox.net/download/2777
        val menagerie = room == "menagerie"
        val limit = if (menagerie) "You can only build one menagerie." else "You can only build one of those rooms."
        // https://runescape.wiki/w/Games_room?oldid=3611521
        if (!Tables.bool("house_rooms.$room.movable")) {
            statement(limit)
            return false
        }
        if (isSupporting(existing) || roomBelow(position) == existing) {
            statement("That room is supporting something else, so it can't be moved.")
            return false
        }
        var move = false
        choice(limit) {
            option(if (menagerie) "Move your menagerie here." else "Move the room here.") {
                move = true
            }
            option("Cancel.")
        }
        return move
    }

    /**
     * Range of room grid coordinates the players level allows building in.
     * Sizes grow from the south-west, so even sizes extend one further north and east of the [HOUSE_CENTRE]
     */
    private fun Player.buildRange(): IntRange {
        val size = 3 + sizeLevels.count { buildLevel >= it }
        return HOUSE_CENTRE - (size - 1) / 2..HOUSE_CENTRE + size / 2
    }

    private suspend fun Player.preview() {
        val base = houseBase()
        if (base == null || !inOwnHouse()) {
            clearPreview()
            return
        }
        val position: Int = get("house_preview_position") ?: return
        val room: String = get("house_preview_room") ?: return
        dynamicZones.copy(roomTemplate(room, position), roomZone(base, position), get("house_preview_rotation", 0))
        // https://youtu.be/9A33G_NfcuY?t=21
        choice {
            option("Rotate clockwise.") {
                rotate(1)
            }
            option("Rotate anticlockwise.") {
                rotate(3)
            }
            option("Build.") {
                build()
            }
            option("Cancel.") {
                clearPreview()
            }
        }
    }

    private suspend fun Player.rotate(turns: Int) {
        set("house_preview_rotation", (get("house_preview_rotation", 0) + turns) % 4)
        preview()
    }

    private fun Player.build() {
        clearWalkTrigger()
        val position: Int = remove("house_preview_position") ?: return
        val room: String = remove("house_preview_room") ?: return
        val rotation: Int = remove("house_preview_rotation") ?: 0
        val base = houseBase()
        if (base == null || !inOwnHouse()) {
            return
        }
        buildRoom(base, room, position, rotation)
    }

    private fun Player.clearPreview() {
        clearWalkTrigger()
        clear("house_preview_room")
        clear("house_preview_rotation")
        clear("house_preview_position")
        val base = houseBase() ?: return
        loadHouse(base, buildMode = true)
    }

    companion object {
        // Levels at which the maximum number of rooms increases from 20 up to 32, boosts don't count
        private val roomLevels = intArrayOf(38, 44, 50, 56, 62, 68, 74, 80, 86, 92, 96, 99)

        /**
         * Asks to remove [room] at [position] and its furniture, calling [onRemove] before the house is reloaded
         */
        suspend fun Player.removeRoom(position: Int, room: String, onRemove: Player.() -> Unit = {}) {
            if (exitPortals(position) > 0 && exitPortals() <= exitPortals(position)) {
                statement("Your house must have at least one exit portal.")
                return
            }
            if (isSupporting(position)) {
                statement("You can't remove a room that is supporting another room.")
                return
            }
            if (room == "costume_room" && hasStoredCostumes()) {
                statement("You need to take everything out of your costume room before removing it.") // TODO proper message
                return
            }
            choice("Remove the ${room.replace('_', ' ')}?") {
                option("Yes") {
                    val base = houseBase()
                    if (base == null || !inOwnHouse() || position !in houseRoomPositions) {
                        return@option
                    }
                    if (!freeBuild && !inventory.add(*returnedItems(position).toTypedArray())) {
                        inventoryFull()
                        return@option
                    }
                    removeHouseRoom(position)
                    onRemove()
                    loadHouse(base, buildMode = true)
                    message("Room deleted!")
                }
                option("No")
            }
        }

        /**
         * Rooms on the ground floor can't be taken away from under the rooms above them
         */
        private fun Player.isSupporting(position: Int) = roomLevel(position) == GROUND_LEVEL && houseRoom(roomAbove(position)) != null

        /**
         * Position of the players [room] when they can only have one
         */
        private fun Player.existingRoom(room: String): Int? {
            if (!Tables.bool("house_rooms.$room.unique")) {
                return null
            }
            return houseRoomPositions.getOrNull(houseRoomIds.indexOf(room))
        }

        /**
         * Whether the players level allows building another room
         */
        fun Player.hasRoomSpace(): Boolean {
            val level = if (freeBuild) 99 else levels.getMax(Skill.Construction)
            val limit = 20 + roomLevels.count { level >= it }
            if (houseRoomIds.size >= limit) {
                // https://rsprox.net/download/2902
                message("You can only build $limit rooms with your Construction level.")
                return false
            }
            return true
        }

        /**
         * Whether the player can build [room] at [position], with the level, coins and on the right floor
         */
        fun Player.canBuildRoom(room: String, position: Int): Boolean {
            val row = Rows.getOrNull("house_rooms.$room") ?: return false
            if (!freeBuild && !has(Skill.Construction, row.int("level"), message = true)) {
                return false
            }
            val quest = row.stringOrNull("quest")
            if (!freeBuild && quest != null && !questCompleted(quest)) {
                message("You need to complete ${quest.toSentenceCase()} to build that room.") // TODO proper message
                return false
            }
            val dungeon = row.bool("dungeon")
            if (dungeon && roomLevel(position) != DUNGEON_LEVEL) {
                message("That room can only be built underground.")
                return false
            }
            if (!dungeon && roomLevel(position) == DUNGEON_LEVEL) {
                message("That room can't be built underground.") // TODO proper messages
                return false
            }
            if (row.bool("outdoor") && roomLevel(position) > GROUND_LEVEL) {
                message("That room can only be built on ground level.")
                return false
            }
            if (!freeBuild && inventory.count("coins") < row.int("cost")) {
                // https://rsprox.net/download/2549
                message("You can't afford to build that room.")
                return false
            }
            return true
        }

        /**
         * Pays for and builds [room] at [position] connecting any stairs above or below, then reloads the house
         */
        fun Player.buildRoom(base: Zone, room: String, position: Int, rotation: Int) {
            if (freeBuild || inventory.remove("coins", Rows.get("house_rooms.$room").int("cost"))) {
                val existing = existingRoom(room)
                if (existing != null) {
                    moveHouseRoom(existing, position, rotation)
                } else {
                    addHouseRoom(room, position, rotation)
                    connectStairs(position)
                }
            } else {
                message("You can't afford to build that room.")
            }
            loadHouse(base, buildMode = true)
        }
    }
}
