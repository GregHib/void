package content.skill.construction

import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject

/**
 * The furniture saved for a players house, stored as parallel lists of the room, hotspot and furniture built on it
 */
object HouseHotspots {
    val Player.houseFurnitureRooms: List<Int>
        get() = get("house_furniture_rooms") ?: emptyList()

    val Player.houseFurnitureHotspots: List<String>
        get() = get("house_furniture_hotspots") ?: emptyList()

    val Player.houseFurnitureIds: List<String>
        get() = get("house_furniture_ids") ?: emptyList()

    /**
     * The hotspot [obj] belongs to, hotspots in a group share the group name
     */
    fun hotspot(obj: GameObject): String? {
        val row = Rows.getOrNull("house_hotspots.${obj.id}") ?: return null
        return row.stringOrNull("group") ?: obj.id
    }

    fun Player.houseFurniture(position: Int, hotspot: String): String? {
        val rooms = houseFurnitureRooms
        val hotspots = houseFurnitureHotspots
        val index = rooms.indices.firstOrNull { rooms[it] == position && hotspots[it] == hotspot } ?: return null
        return houseFurnitureIds[index]
    }

    /**
     * Number of exit portals in the house, or only those in the room at [position]
     */
    fun Player.exitPortals(position: Int? = null): Int {
        val rooms = houseFurnitureRooms
        val ids = houseFurnitureIds
        return ids.indices.count { ids[it] == "exit_portal" && (position == null || rooms[it] == position) }
    }

    fun Player.addHouseFurniture(position: Int, hotspot: String, id: String) {
        set("house_furniture_rooms", houseFurnitureRooms + position)
        set("house_furniture_hotspots", houseFurnitureHotspots + hotspot)
        set("house_furniture_ids", houseFurnitureIds + id)
    }

    /**
     * Displayed items given back when the furniture in the room at [position], or only that built on [hotspot], is removed
     */
    fun Player.returnedItems(position: Int, hotspot: String? = null): List<String> {
        val rooms = houseFurnitureRooms
        val hotspots = houseFurnitureHotspots
        val ids = houseFurnitureIds
        return rooms.indices.filter { rooms[it] == position && (hotspot == null || hotspots[it] == hotspot) }
            .flatMap { Tables.itemListOrNull("house_furniture.${ids[it]}.returns") ?: emptyList() }
    }

    /**
     * Removes the furniture built in the room at [position], or only that built on [hotspot]
     */
    fun Player.removeHouseFurniture(position: Int, hotspot: String? = null) {
        val rooms = houseFurnitureRooms
        val hotspots = houseFurnitureHotspots
        val keep = rooms.indices.filter { rooms[it] != position || (hotspot != null && hotspots[it] != hotspot) }
        val ids = houseFurnitureIds
        // Statues which are removed have to be started again, but are kept when it's their whole room which is removed
        // https://youtu.be/NU0SQKrqsVQ?t=18
        if (hotspot != null && (rooms.indices - keep.toSet()).any { Tables.stringOrNull("house_furniture.${ids[it]}.variant") == "dahmaroc_statue" }) {
            clear("dahmaroc_statue")
        }
        set("house_furniture_rooms", keep.map { rooms[it] })
        set("house_furniture_hotspots", keep.map { hotspots[it] })
        set("house_furniture_ids", keep.map { ids[it] })
    }

    /**
     * Index of the house_portals destination + 1 the portal on [hotspot] in the room at [position] is directed to, 0 when undirected
     */
    fun Player.portalDirection(position: Int, hotspot: String): Int {
        val rooms = portalRooms
        val hotspots = portalHotspots
        val index = rooms.indices.firstOrNull { rooms[it] == position && hotspots[it] == hotspot } ?: return 0
        return portalDirections[index]
    }

    fun Player.directPortal(position: Int, hotspot: String, direction: Int) {
        clearPortals(position, hotspot)
        set("house_portal_rooms", portalRooms + position)
        set("house_portal_hotspots", portalHotspots + hotspot)
        set("house_portal_directions", portalDirections + direction)
    }

    /**
     * Forgets the directions of all the portals in the room at [position], or only the one on [hotspot]
     */
    fun Player.clearPortals(position: Int, hotspot: String? = null) {
        val rooms = portalRooms
        val hotspots = portalHotspots
        val directions = portalDirections
        val keep = rooms.indices.filter { rooms[it] != position || (hotspot != null && hotspots[it] != hotspot) }
        set("house_portal_rooms", keep.map { rooms[it] })
        set("house_portal_hotspots", keep.map { hotspots[it] })
        set("house_portal_directions", keep.map { directions[it] })
    }

    private val Player.portalRooms: List<Int>
        get() = get("house_portal_rooms") ?: emptyList()

    private val Player.portalHotspots: List<String>
        get() = get("house_portal_hotspots") ?: emptyList()

    private val Player.portalDirections: List<Int>
        get() = get("house_portal_directions") ?: emptyList()
}
