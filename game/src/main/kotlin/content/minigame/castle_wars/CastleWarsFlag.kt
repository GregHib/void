package content.minigame.castle_wars

import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class CastleWarsFlag : Script {
    init {
        objectOperate("Capture", "castle_wars_saradomin_banner_stand") {
            capture("saradomin")
        }

        objectOperate("Capture", "castle_wars_zamorak_banner_stand") {
            capture("zamorak")
        }

        objectOperate("Capture", "castle_wars_saradomin_banner_stand_empty") {
            emptyStand("saradomin")
        }

        objectOperate("Capture", "castle_wars_zamorak_banner_stand_empty") {
            emptyStand("zamorak")
        }

        objectOperate("Take", "castle_wars_saradomin_banner") { (target) ->
            CastleWars.takeDroppedFlag(this, "saradomin", target)
        }

        objectOperate("Take", "castle_wars_zamorak_banner") { (target) ->
            CastleWars.takeDroppedFlag(this, "zamorak", target)
        }

        itemOption("Remove", "saradomin_flag", "worn_equipment") {
            CastleWars.dropFlag(this)
        }

        itemOption("Remove", "zamorak_flag", "worn_equipment") {
            CastleWars.dropFlag(this)
        }

        objTeleportTakeOff("Climb-down", "castle_wars_zamorak_spawn_trapdoor") { _, _ ->
            if (equipped(EquipSlot.Cape).id != "zamorak_team_cape") {
                message("You're not allowed into the other team's starting room.")
                Teleport.CANCEL
            } else if (equipped(EquipSlot.Weapon).id == "saradomin_flag") {
                message("You can't take a flag into the starting room.")
                Teleport.CANCEL
            } else {
                Teleport.CONTINUE
            }
        }

        objTeleportTakeOff("Climb-down", "castle_wars_saradomin_spawn_trapdoor") { _, _ ->
            if (equipped(EquipSlot.Cape).id != "saradomin_team_cape") {
                message("You're not allowed into the other team's starting room.")
                Teleport.CANCEL
            } else if (equipped(EquipSlot.Weapon).id == "zamorak_flag") {
                message("You can't take a flag into the starting room.")
                Teleport.CANCEL
            } else {
                Teleport.CONTINUE
            }
        }
    }

    private fun Player.capture(owner: String) {
        val team = CastleWars.playingTeam(this) ?: return
        val enemy = if (team == "saradomin") "zamorak" else "saradomin"
        if (team != owner) {
            if (CastleWars.takeFlag(this, owner)) {
                message("You take the ${owner.toTitleCase()} flag!") // TODO proper message
            }
            return
        }
        if (equipped(EquipSlot.Weapon).id != "${enemy}_flag" && !inventory.contains("${enemy}_flag")) {
            message("${team.toTitleCase()} wants the other team's standard!")
            return
        }
        CastleWars.captureFlag(this, team, enemy)
        message("You capture the ${enemy.toTitleCase()} flag!") // TODO proper message
    }

    private fun Player.emptyStand(owner: String) {
        val team = CastleWars.playingTeam(this) ?: return
        if (team == owner) {
            message("You can't capture a flag until your own has been returned.") // TODO proper message
        } else {
            message("Their standard has already been taken!")
        }
    }
}
