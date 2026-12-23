package content.skill.construction

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.HouseFurniture.Companion.pick
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.directPortal
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseHotspots.portalDirection
import content.skill.construction.HouseLoader.furnishRoom
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import content.skill.magic.spell.SpellRunes
import content.skill.summoning.follower
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

/**
 * Portal chamber portals are directed to a teleport destination by the centrepiece, costing a hundred casts worth of runes.
 * https://oldschool.runescape.wiki/w/Portal_chamber
 */
class HousePortalChamber : Script {
    private val runeMultiplier = 100
    private val scryLocations = listOf("Varrock", "Camelot", "Falador", "Entrance portal")

    init {
        objectOperate("Enter", "teak_portal_*,mahogany_portal_*,marble_portal_*") { (target) ->
            val spell = Tables.stringOrNull("house_portals.${target.id.substringAfter("_portal_")}.spell") ?: return@objectOperate
            Teleport.teleport(this, spell, "modern")
        }

        objectOperate("Scry", "scrying_pool") {
            if (follower != null) {
                message("You cannot scry while you have a follower.")
                return@objectOperate
            }
            val owner = houseOwner() ?: return@objectOperate
            val index = choice(scryLocations, "Observe which location?")
            if (index == -1) {
                return@objectOperate
            }
            val destination = when (index) {
                1 -> Tile(3162, 3468)
                2 -> Areas["camelot_teleport"].random(this)
                3 -> Areas["falador_teleport"].random(this)
                else -> Tables.tileOrNull("house_locations.${owner["house_location", ""]}.exit")
            } ?: return@objectOperate
            scry(destination)
            statement("You view ${scryLocations[index - 1]}...")
            endScry()
        }

        objectOperate("Direct-portal", "teleport_focus,greater_teleport_focus,scrying_pool") { (target) ->
            val base = houseBase() ?: return@objectOperate
            if (!inOwnHouse()) {
                message("Only the house owner can do that.")
                return@objectOperate
            }
            val position = roomPosition(base, target.tile.zone) ?: return@objectOperate
            val portals = portalSpaces.filter { houseFurniture(position, it) != null }
            if (portals.isEmpty()) {
                // https://rsprox.net/download/2853
                statement("You should build a portal frame first.")
                return@objectOperate
            }
            // https://youtu.be/mBbgDe9Ps3k?t=31
            statement("To direct a portal you need enough runes for <col=800000>100</col> castings of that<br>teleport spell.<br><col=000000>(Combination runes and staffs cannot be used.)")
            val destinations = Tables.get("house_portals").rows()
            val names = portals.mapIndexed { index, space -> "${index + 1}: ${destinations.getOrNull(portalDirection(position, space) - 1)?.string("name") ?: "Nowhere"}" }
            val portal = choice(names + "Cancel", "Redirect which portal?")
            if (portal !in 1..portals.size) {
                return@objectOperate
            }
            val index = pick(destinations.map { it.string("name") }, title = "Select a destination")
            if (index == -1) {
                return@objectOperate
            }
            direct(base, position, portals[portal - 1], destinations[index], index + 1)
        }
    }

    /**
     * Watches [destination] through the scrying pool by standing there unseen until the player next walks.
     * The house and the tile to return to are kept while away, unless the owner leaves the house in the meantime.
     */
    private fun Player.scry(destination: Tile) {
        set("scrying_return", tile)
        appearance.hidden = true // TODO hide the player from themselves
        flagAppearance()
        tele(destination, clearInterfaces = false)
        open("poh_scrying_pool")
        walkTrigger { endScry() }
    }

    private fun Player.endScry() {
        val back = stopScrying() ?: return
        if (get<String>("house_owner") == null) {
            return
        }
        if (houseOwner() == null) {
            leaveHouse()
            return
        }
        tele(back)
    }

    /**
     * Directs the portal on [hotspot] in the room at [position] to [destination]
     */
    private suspend fun Player.direct(base: Zone, position: Int, hotspot: String, destination: RowDefinition, direction: Int) {
        if (houseBase() != base || houseFurniture(position, hotspot) == null) {
            return
        }
        if (portalDirection(position, hotspot) == direction) {
            // https://rsprox.net/download/2852
            statement("That portal already leads there.")
            return
        }
        val quest = destination.stringOrNull("quest")
        if (quest != null && !questCompleted(quest)) {
            message("You need to have completed the ${quest.toTitleCase()} quest to direct a portal there.") // TODO proper message
            return
        }
        // You see one adventurer in the area.
        // You see 20 adventurers in the area.
        val book = destination.string("spellbook")
        val spell = destination.string("spell")
        val level = SpellRunes.magicLevel(book, spell) ?: return
        if (!has(Skill.Magic, level, message = true)) {
            return
        }
        val runes = SpellRunes.requiredItems(book, spell)?.map { (id, amount) -> Item(id, amount * runeMultiplier) } ?: return
        if (!inventory.remove(runes)) {
            statement("You do not have enough runes. To create a portal you need enough<br>runes for <col=800000>$runeMultiplier</col> castings of that teleport spell.<br><col=000000>(Combination runes and staffs cannot be used.)")
            return
        }
        directPortal(position, hotspot, direction)
        GameObjects.reset(roomZone(base, position))
        furnishRoom(base, position, get("house_build_mode", false))
    }

    companion object {
        private val portalSpaces = listOf("portal_chamber_portal_space", "portal_chamber_portal_space_2", "portal_chamber_portal_space_3")

        /**
         * Moves directions saved when every portal chamber shared them into each of the players portal chambers
         */
        fun Player.movePortals() {
            for ((index, variable) in listOf("house_portal", "house_portal_2", "house_portal_3").withIndex()) {
                val direction: Int = remove(variable) ?: continue
                for ((room, id) in houseRoomIds.withIndex()) {
                    if (id == "portal_chamber" && direction > 0) {
                        directPortal(houseRoomPositions[room], portalSpaces[index], direction)
                    }
                }
            }
        }

        /**
         * Stops scrying through a scrying pool, returning the tile the player was standing on in the house or null if they weren't scrying
         */
        fun Player.stopScrying(): Tile? {
            val back: Tile = remove("scrying_return") ?: return null
            appearance.hidden = false
            flagAppearance()
            walkTrigger = null
            close("poh_scrying_pool")
            return back
        }
    }
}
