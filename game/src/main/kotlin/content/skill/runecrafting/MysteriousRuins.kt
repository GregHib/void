package content.skill.runecrafting

import content.entity.obj.ObjectTeleports
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.equals

class MysteriousRuins(val teleports: ObjectTeleports) : Script {

    val omni = listOf("air", "mind", "water", "earth", "fire", "body", "cosmic", "law", "nature", "chaos", "death", "blood")

    init {
        playerSpawn {
            if (equipped(EquipSlot.Hat).id.endsWith("_tiara") || equipped(EquipSlot.Weapon).id == "omni_talisman_staff") {
                updateAltarVars(this)
            }
        }

        itemAdded("*_tiara", "worn_equipment", EquipSlot.Hat) {
            updateAltarVars(this)
        }

        itemRemoved("*_tiara", "worn_equipment", EquipSlot.Hat) {
            updateAltarVars(this)
        }

        itemAdded("omni_talisman_staff", "worn_equipment", EquipSlot.Weapon) {
            updateAltarVars(this)
        }

        itemRemoved("omni_talisman_staff", "worn_equipment", EquipSlot.Weapon) {
            updateAltarVars(this)
        }

        itemOnObjectOperate("*_talisman", "*_altar_ruins") { (target, item) ->
            val type = item.id.removeSuffix("_talisman")
            if (target.id != "${type}_altar_ruins" && type != "omni") {
                // TODO proper message
                return@itemOnObjectOperate
            }
            message("You hold the ${item.id.toSentenceCase()} towards the mysterious ruins.")
            anim("climb_down")
            delay(2)
            val def = teleports.get("${target.id}_enter", "Enter").single()
            teleports.teleport(this, target, def)
        }

        objTeleportTakeOff("Enter", "*_altar_ruins*") { _, _ ->
            clearAnim()
            sound("teleport")
            message("You feel a powerful force talk hold of you...")
            Teleport.CONTINUE
        }

        objTeleportTakeOff("Enter", "*_altar_portal") { target, option ->
            if (get("gop_playing", false)) {
                quitGreatOrbProject()
                return@objTeleportTakeOff Teleport.CANCEL
            }
            if (target.id == "chaos_altar_portal" && !hasClock("chaos_altar_skip")) {
                statement("Warning! This portal will teleport you into the Wilderness.")
                choice("Are you sure you wish to use this portal?") {
                    option("Yes, I'm brave.") {
                        start("chaos_altar_skip", 1)
                        teleports.teleport(this, target, option, target.def(this))
                    }
                    option("Eeep! The Wilderness... No thank you.") {
                        message("You decide not to use this portal.")
                    }
                }
                return@objTeleportTakeOff Teleport.CANCEL
            }
            clearAnim()
            sound("teleport")
            message("You step through the portal...", ChatType.Filter)
            return@objTeleportTakeOff Teleport.CONTINUE
        }

        objTeleportTakeOff("Climb-down", "chaos_altar_ladder_down") { target, _ ->
            if (target.tile.equals(2259, 4845, 1)) {
                message("The ladder is broken, I can't climb it.")
                return@objTeleportTakeOff Teleport.CANCEL
            }
            return@objTeleportTakeOff Teleport.CONTINUE
        }

        objTeleportTakeOff("Climb-up", "chaos_altar_ladder_up") { target, _ ->
            if (target.tile.equals(2259, 4845)) {
                message("The ladder is broken, I can't climb it.")
                return@objTeleportTakeOff Teleport.CANCEL
            }
            return@objTeleportTakeOff Teleport.CONTINUE
        }
    }

    private suspend fun Player.quitGreatOrbProject() {
        statement("You will quit the game and be teleported back to the guild if you leave through this portal.")
        choice {
            option("Leave anyway.") {
                clear("gop_team")
            }
            option("Stay.") {
                message("You decide to stay in the temple.", ChatType.Filter)
            }
        }
    }

    fun updateAltarVars(player: Player) {
        val tiara = player.equipped(EquipSlot.Hat).id.removeSuffix("_tiara")
        val staff = player.equipped(EquipSlot.Weapon).id
        for (type in omni) {
            player["${type}_altar_ruins"] = type == tiara || tiara == "omni" || staff == "omni_talisman_staff"
        }
    }
}
