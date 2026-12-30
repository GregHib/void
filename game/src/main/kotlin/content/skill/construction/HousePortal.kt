package content.skill.construction

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.nameEntry
import content.entity.player.dialogue.type.statement
import content.quest.instance
import content.quest.joinInstance
import content.skill.construction.House.Companion.arrival
import content.skill.construction.House.Companion.createHouse
import content.skill.construction.House.Companion.houseLoading
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.leaveHouse
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.name

class HousePortal : Script {
    init {
        objectOperate("Enter", "house_portal_*") { (target) ->
            val location = target.id.removePrefix("house_portal_")
            choice {
                option("Go to your house.") {
                    enterOwnHouse(location, buildMode = false)
                }
                option("Go to your house (building mode).") {
                    enterOwnHouse(location, buildMode = true)
                }
                option("Go to a friend's house.") {
                    visitFriend(location)
                }
                option("Never mind.")
            }
        }

        objectOperate("Enter", "exit_portal") {
            leaveHouse()
        }

        objectOperate("Lock", "exit_portal") {
            if (!inOwnHouse()) {
                statement("You can only lock your own house.")
                return@objectOperate
            }
            val locked = !get("house_locked", false)
            set("house_locked", locked)
            if (locked) {
                statement("Your house is now locked to all visitors.")
            } else {
                statement("Visitors can now enter your house.")
            }
        }

        interfaceOption("Cast", "modern_spellbook:teleport_to_house") {
            teleportHome("modern", it.component, xp = Tables.int("spells.teleport_to_house.xp") / 10.0)
        }

        itemOption("Break", "teleport_to_house") {
            teleportHome("tablet", it.item.id)
        }

        teleportLand("modern") {
            if (hasOpen("house_loading")) {
                delay(1)
                close("house_loading")
            }
        }

        teleportLand("tablet") {
            if (hasOpen("house_loading")) {
                delay(3)
                close("house_loading")
            }
        }
    }

    private suspend fun Player.enterOwnHouse(location: String, buildMode: Boolean) {
        val actual = get("house_location", "")
        if (actual != location) {
            message("Your house is in ${actual.toSentenceCase()}.")
            return
        }
        tele(createHouse(buildMode))
        houseLoading()
    }

    /**
     * Teleport into the players own house, or outside its portal if they've chosen to arrive there
     */
    private fun Player.teleportHome(type: String, spell: String, xp: Double = 0.0) {
        if (!contains("house_location")) {
            message("You don't have a house to teleport to.") // TODO proper message
            return
        }
        closeInterfaces()
        Teleport.teleport(this, type, spell, xp = xp, clearInterfaces = false) {
            if (get("house_teleport_arrival", "in_house") == "at_portal") {
                leaveHouse(teleport = false)
                return@teleport Tables.tile("house_locations.${get("house_location", "")}.exit")
            }
            val tile = createHouse(buildMode = false)
            open("house_loading")
            tile
        }
    }

    private suspend fun Player.visitFriend(location: String) {
        val owner = Players.find(nameEntry("Enter name:"))
        if (owner == null) {
            message("That player is offline, or has privacy mode enabled.")
            return
        }
        if (!owner.inOwnHouse()) {
            // https://youtu.be/elFU7Ksjcn0?t=3
            message("They do not seem to be at home.")
            return
        }
        val actual = owner["house_location", ""]
        if (actual != location) {
            message("Their house is in ${actual.toSentenceCase()}.")
            return
        }
        if (owner["house_build_mode", false]) {
            // https://rsprox.net/download/2530
            message("${owner.name} is in building mode at the moment.")
            return
        }
        if (owner["house_locked", false]) {
            message("That player has locked their house.") // TODO proper messages
            return
        }
        val instance = owner.instance() ?: return
        set("instance_logout", true)
        joinInstance(instance)
        tele(arrival(owner, instance))
        houseLoading()
    }
}
