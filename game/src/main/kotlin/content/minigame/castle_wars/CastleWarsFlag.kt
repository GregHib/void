package content.minigame.castle_wars

import content.minigame.castle_wars.CastleWars.Companion.lanthus
import content.minigame.castle_wars.CastleWars.Companion.playingList
import content.minigame.castle_wars.CastleWars.Companion.playingTeam
import content.minigame.castle_wars.CastleWars.Companion.updateStatus
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintArrow
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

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
            takeDroppedFlag(this, "saradomin", target)
        }

        objectOperate("Take", "castle_wars_zamorak_banner") { (target) ->
            takeDroppedFlag(this, "zamorak", target)
        }

        moved {
            if (equipped(EquipSlot.Weapon).id.endsWith("_flag")) {
                refreshFlagHints()
            }
        }

        playerOperate("Take-from") { (target) ->
            takeFromTeammate(target)
        }

        itemOption("Remove", "saradomin_flag", "worn_equipment") {
            dropFlag(this)
        }

        itemOption("Remove", "zamorak_flag", "worn_equipment") {
            dropFlag(this)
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
        val team = playingTeam(this) ?: return
        val enemy = if (team == "saradomin") "zamorak" else "saradomin"
        if (team != owner) {
            if (takeFlag(this, owner)) {
                message("You take the ${owner.toTitleCase()} flag!") // TODO proper message
            }
            return
        }
        if (equipped(EquipSlot.Weapon).id != "${enemy}_flag" && !inventory.contains("${enemy}_flag")) {
            message("${team.toTitleCase()} wants the other team's standard!")
            return
        }
        captureFlag(this, team, enemy)
        message("You capture the ${enemy.toTitleCase()} flag!") // TODO proper message
    }

    /**
     * Teammates can take a flag from a carrier who has held it for more than [TAKE_FROM_MINUTES] minutes
     */
    private fun Player.takeFromTeammate(target: Player) {
        val team = playingTeam(this) ?: return
        if (playingTeam(target) != team) {
            return
        }
        val enemy = if (team == "saradomin") "zamorak" else "saradomin"
        val flag = "${enemy}_flag"
        if (target.equipped(EquipSlot.Weapon).id != flag) {
            message("They don't have the enemy flag.")
            return
        }
        if (GameLoop.tick - target["castle_wars_flag_tick", GameLoop.tick] <= TimeUnit.MINUTES.toTicks(TAKE_FROM_MINUTES)) {
            message("You can't take from them yet.")
            return
        }
        if (!holdFlag(flag) || !target.equipment.remove(EquipSlot.Weapon.index, flag)) {
            return
        }
        // TODO "Your enemies won't let you take from them."
        carry(this, enemy)
        message("You take the ${enemy.toTitleCase()} flag from ${target.name}!") // TODO proper message
        target.message("$name takes the ${enemy.toTitleCase()} flag from you!") // TODO proper message
    }

    private fun Player.emptyStand(owner: String) {
        val team = playingTeam(this) ?: return
        if (team == owner) {
            if (returnFlagToCapture) {
                message("You can't capture a flag until your own has been returned.") // TODO proper message
            } else {
                capture(owner)
            }
        } else {
            // https://youtu.be/jpxVDaLInOQ?t=469
            message("Their flag has already been taken.")
        }
    }

    /**
     * [player] picks [owner]s flag up off of the floor, returning it if it's their own team's
     */
    fun takeDroppedFlag(player: Player, owner: String, flag: GameObject) {
        val team = playingTeam(player) ?: return
        if (droppedFlag(owner) != flag) {
            return
        }
        if (team == owner) {
            returnFlag(owner)
            player.message("You return your team's flag to its stand.") // TODO proper message
            return
        }
        if (!player.holdFlag("${owner}_flag")) {
            return
        }
        removeDroppedFlag(owner)
        carry(player, owner)
    }

    companion object {
        private const val TAKE_FROM_MINUTES = 3
        private val returnFlagToCapture by Settings.bool("castleWars.returnFlagToCapture", false)
        private val TEAMS = listOf("saradomin", "zamorak")

        private fun standTile(team: String) = if (team == "saradomin") Tile(2429, 3074, 3) else Tile(2370, 3133, 3)

        /**
         * Takes [team]'s flag off of its stand and into [player]'s hands
         */
        fun takeFlag(player: Player, team: String): Boolean {
            val stand = GameObjects.at(standTile(team)).firstOrNull { it.id == "castle_wars_${team}_banner_stand" } ?: return false
            if (!player.holdFlag("${team}_flag")) {
                return false
            }
            GameObjects.replace(stand, "castle_wars_${team}_banner_stand_empty")
            carry(player, team)
            return true
        }

        /**
         * Wield [flag], moving any weapon and shield into the inventory
         */
        private fun Player.holdFlag(flag: String): Boolean {
            val slots = listOf(EquipSlot.Weapon, EquipSlot.Shield).filter { equipment[it.index].isNotEmpty() && equipment[it.index].id != flag }
            val carried = inventory.contains(flag)
            if (inventory.spaces + (if (carried) 1 else 0) < slots.size) {
                message("You don't have enough free inventory space to do that.")
                return false
            }
            if (carried && !inventory.remove(flag)) {
                return false
            }
            for (slot in slots) {
                equipment.move(slot.index, inventory)
            }
            return equipment.transaction { set(EquipSlot.Weapon.index, Item(flag)) }
        }

        private fun carry(player: Player, team: String) {
            lanthus()["castle_wars_${team}_flag_carrier"] = player
            player["castle_wars_flag_tick"] = GameLoop.tick
            updateStatus("castle_wars_${team}_flag", "taken")
            refreshFlagHints()
        }

        /**
         * Points everyone in the game to wherever each flag has been taken or dropped
         */
        private fun refreshFlagHints() {
            for (team in TEAMS) {
                for (player in playingList(team)) {
                    player.showFlagHint(team)
                }
            }
        }

        internal fun Player.clearFlagHint() {
            clearHint(HintType.PLAYER)
            clearHint(HintType.TILE)
            clearHint(HintType.NORTH)
        }

        /**
         * Hints for both flags from the point of view of a member of [team].
         * The team's own flag has a hint on whoever took it, or where it was dropped.
         * The enemy flag has a hint on whoever is carrying it (the player themselves included), or on the tile where it was dropped.
         */
        internal fun Player.showFlagHint(team: String) {
            clearFlagHint()
            val carrier: Player? = lanthus()["castle_wars_${team}_flag_carrier"]
            if (carrier != null) {
                markHint(carrier, arrow = HintArrow.OUTLINE)
            } else {
                droppedFlag(team)?.let { markHint(it.tile, arrow = HintArrow.OUTLINE) }
            }
            val enemy = if (team == "saradomin") "zamorak" else "saradomin"
            val enemyCarrier: Player? = lanthus()["castle_wars_${enemy}_flag_carrier"]
            if (enemyCarrier != null && carrier == null) {
                // Only one player can be hinted at a time so the carrier falls back to a tile hint when the team's own flag is also taken
                markHint(enemyCarrier, arrow = HintArrow.OUTLINE)
                return
            }
            val tile = enemyCarrier?.tile ?: droppedFlag(enemy)?.tile ?: return
            markHint(tile, arrow = HintArrow.OUTLINE, direction = Direction.NORTH)
        }

        private fun droppedFlag(team: String): GameObject? = lanthus()["castle_wars_${team}_dropped_flag"]

        internal fun removeDroppedFlag(team: String) {
            val flag: GameObject = lanthus().remove("castle_wars_${team}_dropped_flag") ?: return
            GameObjects.remove(flag, collision = false)
        }

        /**
         * Puts [team]'s flag back on its stand
         */
        fun returnFlag(team: String) {
            removeDroppedFlag(team)
            lanthus().clear("castle_wars_${team}_flag_carrier")
            val empty = GameObjects.at(standTile(team)).firstOrNull { it.id == "castle_wars_${team}_banner_stand_empty" }
            if (empty != null) {
                GameObjects.replace(empty, "castle_wars_${team}_banner_stand")
            }
            updateStatus("castle_wars_${team}_flag", "safe")
            refreshFlagHints()
        }

        /**
         * [player] scores a point for [team] by bringing back the [enemy]s flag
         */
        fun captureFlag(player: Player, team: String, enemy: String) {
            if (!player.equipment.remove(EquipSlot.Weapon.index, "${enemy}_flag") && !player.inventory.remove("${enemy}_flag")) {
                return
            }
            returnFlag(enemy)
            updateStatus("castle_wars_${team}_score", CastleWars.status("castle_wars_${team}_score") as Int + 1)
            player.inc("castle_wars_flags_captured")
            player.inc("castle_wars_total_captures")
        }

        /**
         * Puts the flag [player] is holding, if any, on the floor
         */
        fun dropFlag(player: Player) {
            for (team in listOf("saradomin", "zamorak")) {
                if (!player.equipment.remove(EquipSlot.Weapon.index, "${team}_flag") || playingTeam(player) == null) {
                    continue
                }
                lanthus().clear("castle_wars_${team}_flag_carrier")
                lanthus()["castle_wars_${team}_dropped_flag"] = GameObjects.add("castle_wars_${team}_banner", dropTile(player.tile), collision = false)
                updateStatus("castle_wars_${team}_flag", "dropped")
                refreshFlagHints()
            }
        }

        /**
         * [tile], or the closest tile to it where a flag won't replace another object
         */
        private fun dropTile(tile: Tile): Tile = Spiral.spiral(tile, 2).asSequence().firstOrNull { GameObjects.getLayer(it, ObjectLayer.GROUND) == null } ?: tile
    }
}
