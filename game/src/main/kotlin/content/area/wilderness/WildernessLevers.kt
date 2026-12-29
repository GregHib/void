package content.area.wilderness

import content.entity.obj.ObjectTeleports
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.minigame.bounty_hunter.restrictedToBountyWorld
import content.skill.magic.book.modern.teleBlocked
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Levers can't be pulled while teleblocked unless a forinthry bracelet is worn.
 */
fun Player.leverTeleportBlocked(): Boolean {
    if (teleBlocked && !equipped(EquipSlot.Hands).id.startsWith("forinthry_bracelet")) {
        message("A magical force has stopped you from teleporting.")
        return true
    }
    return false
}

class WildernessLevers(val teleports: ObjectTeleports) : Script {

    init {
        objTeleportTakeOff("Pull", "lever_*") { target, option ->
            if (leverTeleportBlocked()) {
                return@objTeleportTakeOff Teleport.CANCEL
            }
            if (restrictedToBountyWorld && target.def(this).stringId == "lever_deserted_keep") {
                message("You can't leave the Wilderness that way on a Bounty World.") // TODO proper message
                return@objTeleportTakeOff Teleport.CANCEL
            }
            if (target.def(this).stringId == "lever_ardougne_edgeville" && get("wilderness_lever_warning", true)) {
                statement("Warning! Pulling the lever will teleport you deep into the Wilderness.")
                choice("Are you sure you wish to pull it?") {
                    option("Yes I'm brave.") {
                        pullLever(target)
                    }
                    option("Eeep! The Wilderness... No thank you.")
                    option("Yes please, don't show this message again.") {
                        set("wilderness_lever_warning", false)
                        pullLever(target)
                    }
                }
                return@objTeleportTakeOff Teleport.CANCEL
            }
            pullLever(this)
            val definition = teleports.get("Pull")[target.tile.id]!!
            val tile = teleports.teleportTile(this, definition)
            anim("teleport_modern")
            sound("teleport")
            gfx("teleport_modern")
            delay(3)
            tele(tile)
            Teleport.land(this, target, option)
            return@objTeleportTakeOff Teleport.CANCEL
        }

        objTeleportLand("Pull", "lever_*") { target, _ ->
            sound("teleport_land")
            gfx("teleport_land_modern")
            anim("teleport_land_modern")
            val message: String = target.def(this).getOrNull("land_message") ?: return@objTeleportLand
            message(message, ChatType.Filter)
        }
    }

    fun pullLever(player: Player) {
        player.message("You pull the lever...", ChatType.Filter)
        player.anim("pull_lever")
        player.start("movement_delay", 3)
    }

    suspend fun Player.pullLever(target: GameObject) {
        pullLever(this)
        delay(2)
        anim("teleport_modern")
        sound("teleport")
        gfx("teleport_modern")
        val definition = teleports.get("Pull")[target.tile.id]!!
        teleports.teleportContinue(this, definition, target, delay = 3)
    }
}
