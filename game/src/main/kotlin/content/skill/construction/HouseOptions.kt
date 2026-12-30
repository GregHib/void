package content.skill.construction

import content.skill.construction.House.Companion.expelGuests
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseLoading
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.House.Companion.setBuildMode
import content.skill.construction.HouseChallenge.Companion.stopChallenge
import content.skill.construction.HouseLoader.loadHouse
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseThroneRoom.Companion.releaseCages
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

class HouseOptions : Script {
    init {
        interfaceOption("Open House Options", "options:house") {
            if (!contains("house_owner")) {
                message("You can only do that in a house.")
                return@interfaceOption
            }
            open("house_options")
        }

        interfaceOpened("house_options") {
            set("house_room_count", houseRoomIds.size)
        }

        interfaceOption("Close", "house_options:close") {
            open("options")
        }

        interfaceOption("Building mode on", "house_options:building_mode_on") {
            buildMode(true)
        }

        interfaceOption("Building mode off", "house_options:building_mode_off") {
            buildMode(false)
        }

        interfaceOption("When teleporting, arrive at portal", "house_options:arrive_at_portal") {
            set("house_teleport_arrival", "at_portal")
        }

        interfaceOption("When teleporting, arrive in house", "house_options:arrive_in_house") {
            set("house_teleport_arrival", "in_house")
        }

        interfaceOption("Expel guests", "house_options:expel_guests") {
            if (!inOwnHouse()) {
                message("You do not appear to have a house that's open to guests at the moment.")
                return@interfaceOption
            }
            expelGuests()
        }

        interfaceOption("Leave house", "house_options:leave_house") {
            if (!contains("house_owner")) {
                message("You're not in a house.")
                return@interfaceOption
            }
            leaveHouse()
        }
    }

    private suspend fun Player.buildMode(enabled: Boolean) {
        if (!inOwnHouse()) {
            message("You can only enter building mode in your own house.")
            return
        }
        if (get("house_build_mode", false) == enabled) {
            return
        }
        setBuildMode(enabled)
        message("Building mode is now ${if (enabled) "on" else "off"}.")
        val base = houseBase()
        if (base == null || !inOwnHouse()) {
            return
        }
        if (enabled) {
            stopChallenge()
            releaseCages()
            expelGuests()
        }
        loadHouse(base, enabled)
        houseLoading()
    }
}
