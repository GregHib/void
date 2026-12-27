package content.minigame.castle_wars

import content.minigame.castle_wars.CastleWars.Companion.lanthus
import content.minigame.castle_wars.CastleWars.Companion.playingList
import content.minigame.castle_wars.CastleWars.Companion.playingTeam
import content.minigame.castle_wars.CastleWars.Companion.updateStatus
import content.minigame.castle_wars.CastleWarsFlag.Companion.TAKE_FROM_MINUTES
import net.pearx.kasechange.toTitleCase
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.engine.map.collision.Collisions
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

        entered("castle_wars_saradomin_castle") {
            if (tile != Tile(2426, 3087) && tile != Tile(2427, 3087)) {
                returnOwnFlag("saradomin")
            }
        }

        entered("castle_wars_zamorak_castle") {
            if (tile != Tile(2372, 3120) && tile != Tile(2373, 3120)) {
                returnOwnFlag("zamorak")
            }
        }

        moved { from ->
            val team = playingTeam(this) ?: return@moved
            val excluded = setOf(Tile(2372, 3120), Tile(2373, 3120), Tile(2426, 3087), Tile(2427, 3087))
            if (tile in excluded) {
                return@moved
            }
            if (from in excluded && tile in Areas["castle_wars_${team}_castle"]) {
                returnOwnFlag(team)
                return@moved
            }
            if (tile in CATAPULT_TILES.getValue(team) && from !in CATAPULT_TILES.getValue(team)) {
                returnOwnFlag(team)
            }
        }

        levelChanged(Skill.Constitution) { _, from, to ->
            // Levels are only restored once the death sequence has finished
            if (dead && from <= 0 && to > 0) {
                dropFlag(this, died = true)
            }
        }

        // Catches every other way a flag can leave its carrier's hands, such as bots changing gear, so it and its hints never go stale
        slotChanged("worn_equipment", EquipSlot.Weapon) { change ->
            val id = change.fromItem.id
            if (id != change.item.id && id.endsWith("_flag")) {
                lostFlag(this, id.removeSuffix("_flag"))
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
            if (equipped(EquipSlot.Cape).id != "zamorak_cloak_castle_wars") {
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
            if (equipped(EquipSlot.Cape).id != "saradomin_cloak_castle_wars") {
                message("You're not allowed into the other team's starting room.")
                Teleport.CANCEL
            } else if (equipped(EquipSlot.Weapon).id == "zamorak_flag") {
                message("You can't take a flag into the starting room.")
                Teleport.CANCEL
            } else {
                Teleport.CONTINUE
            }
        }

        objTeleportTakeOff("Climb-up", "castle_wars_stairs_04_bottom_red_mirror") { _, _ ->
            if (equipped(EquipSlot.Cape).id == "saradomin_cloak_castle_wars" && equipped(EquipSlot.Weapon).id == "saradomin_flag") {
                // youtu.be/WI5Sfkid7sQ?t=203
                message("Saradomin won't let you take his standard towards the enemy.")
                Teleport.CANCEL
            } else {
                Teleport.CONTINUE
            }
        }

        objTeleportTakeOff("Climb-up", "castle_wars_stairs_04_bottom_blue_mirror") { _, _ ->
            if (equipped(EquipSlot.Cape).id == "zamorak_cloak_castle_wars" && equipped(EquipSlot.Weapon).id == "zamorak_flag") {
                // youtu.be/WI5Sfkid7sQ?t=203
                message("Zamorak won't let you take his standard towards the enemy.")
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
        if (!holdFlag(flag)) {
            return
        }
        releaseFlag(target, enemy)
        if (!target.equipment.remove(EquipSlot.Weapon.index, flag)) {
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
     * Entering their own castle with their own team's flag returns it to its stand
     */
    private fun Player.returnOwnFlag(owner: String) {
        if (playingTeam(this) != owner) {
            return
        }
        val flag = "${owner}_flag"
        releaseFlag(this, owner)
        if (!equipment.remove(EquipSlot.Weapon.index, flag) && !inventory.remove(flag)) {
            return
        }
        returnFlag(owner)
        message("You return your team's flag to its stand.") // TODO proper message
    }

    /**
     * [player] picks [owner]s flag up off of the floor.
     * Their own team's flag is carried until they bring it inside their castle, where it's returned.
     * It's returned straight away if they're already inside, or if it's lying beside their own catapult.
     */
    fun takeDroppedFlag(player: Player, owner: String, flag: GameObject) {
        val team = playingTeam(player) ?: return
        if (droppedFlag(owner) != flag) {
            return
        }
        if (team == owner && (player.tile in Areas["castle_wars_${team}_castle"] || flag.tile in CATAPULT_TILES.getValue(team))) {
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

        /**
         * Stops [player] being [team]'s flag carrier, before the flag is taken out of their hands,
         * so the change isn't mistaken for the flag being lost
         */
        private fun releaseFlag(player: Player, team: String) {
            if (lanthus().get<Player>("castle_wars_${team}_flag_carrier") === player) {
                lanthus().clear("castle_wars_${team}_flag_carrier")
            }
        }

        /**
         * A flag taken out of [player]'s hands by anything other than a drop, capture, return or hand over
         */
        private fun lostFlag(player: Player, team: String) {
            if (lanthus().get<Player>("castle_wars_${team}_flag_carrier") !== player) {
                return
            }
            lanthus().clear("castle_wars_${team}_flag_carrier")
            placeFlag(player, team, died = false)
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
         * There's a hint on a teammate carrying the enemy flag (the player themselves included), and on the tiles where flags were dropped.
         * Enemies, and anyone carrying their own team's flag, have to be searched for.
         */
        internal fun Player.showFlagHint(team: String) {
            clearFlagHint()
            val enemy = if (team == "saradomin") "zamorak" else "saradomin"
            val carrier: Player? = lanthus()["castle_wars_${enemy}_flag_carrier"]
            if (carrier != null && playingTeam(carrier) == team) {
                markHint(carrier, arrow = HintArrow.OUTLINE)
            }
            droppedFlag(team)?.let { markHint(it.tile, arrow = HintArrow.OUTLINE) }
            droppedFlag(enemy)?.let { markHint(it.tile, arrow = HintArrow.OUTLINE, direction = Direction.NORTH) }
        }

        private fun droppedFlag(team: String): GameObject? = lanthus()["castle_wars_${team}_dropped_flag"]

        internal fun removeDroppedFlag(team: String) {
            val flag: GameObject = lanthus().remove("castle_wars_${team}_dropped_flag") ?: return
            val tile = flag.tile
            GameObjects.remove(flag, collision = false)
            Collisions.remove(flag.x, flag.y, flag.level, FLAG_COLLISION)
            val barricade = NPCs.at(tile).firstOrNull { it.id.startsWith("castle_wars_barricade_") }
            if (barricade != null) {
                Collisions.add(tile.x, tile.y, tile.level, barricade.collisionFlag)
            }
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
            releaseFlag(player, enemy)
            if (!player.equipment.remove(EquipSlot.Weapon.index, "${enemy}_flag") && !player.inventory.remove("${enemy}_flag")) {
                return
            }
            returnFlag(enemy)
            updateStatus("castle_wars_${team}_score", CastleWars.status("castle_wars_${team}_score") as Int + 1)
            player.inc("castle_wars_flags_captured")
            player.inc("castle_wars_total_captures")
        }

        /**
         * Puts the flag [player] is holding, if any, on the floor.
         * The flag is instead returned when on the stepping stones, or if they [died] holding it under the rocks,
         * or died beside the enemy catapult with their own team's flag.
         * Flags can't be left on the rocks so are moved to the closest side, and it is returned if the other flag is already on the same tile.
         */
        fun dropFlag(player: Player, died: Boolean = false) {
            for (team in TEAMS) {
                if (player.equipped(EquipSlot.Weapon).id != "${team}_flag") {
                    continue
                }
                releaseFlag(player, team)
                if (!player.equipment.remove(EquipSlot.Weapon.index, "${team}_flag")) {
                    continue
                }
                placeFlag(player, team, died)
            }
        }

        private fun placeFlag(player: Player, team: String, died: Boolean) {
            val playing = playingTeam(player)
            if (playing == null) {
                // Nobody could pick it back up
                returnFlag(team)
                return
            }
            val tile = player.tile
            val other = TEAMS.first { it != team }
            val besideEnemyCatapult = playing == team && tile in CATAPULT_TILES.getValue(other)
            if (steppingStones(tile) || died && (collapsedRocks(tile) || besideEnemyCatapult)) {
                returnFlag(team)
                return
            }
            val dropTile = if (rocks(tile)) closestSide(tile) else tile
            // https://youtu.be/WI5Sfkid7sQ?t=360
            if (droppedFlag(other)?.tile == dropTile) {
                returnFlag(team)
                return
            }
            val flag = GameObjects.add("castle_wars_${team}_banner", dropTile(dropTile), collision = false)
            // The flag object itself has no collision so it's added separately to stop players walking through it
            Collisions.add(flag.x, flag.y, flag.level, FLAG_COLLISION)
            lanthus()["castle_wars_${team}_dropped_flag"] = flag
            updateStatus("castle_wars_${team}_flag", "dropped")
            refreshFlagHints()
        }

        private fun steppingStones(tile: Tile) = STONES.any { tile in Areas[it] }

        private fun rocks(tile: Tile) = ROCKS.keys.any { tile in Areas[it] }

        /**
         * Whether [tile] is under rocks which are still in the way, as opposed to ones which have been mined away
         */
        private fun collapsedRocks(tile: Tile): Boolean {
            val area = ROCKS.keys.map { Areas[it] }.firstOrNull { tile in it } ?: return false
            val rocks = area.asSequence().mapNotNull { GameObjects.getLayer(it, ObjectLayer.GROUND) }.firstOrNull { it.id.startsWith("castle_wars_blocked_tunnel_") } ?: return false
            return !rocks.id.endsWith("_3")
        }

        /**
         * The tile at whichever end of the tunnel is closest to [tile], beside the cave wall.
         * North and south tunnels run north to south so the flag moves one tile in y, west and east tunnels move it one tile in x.
         */
        private fun closestSide(tile: Tile): Tile {
            val (name, vertical) = ROCKS.entries.firstOrNull { tile in Areas[it.key] } ?: return tile
            val start = Areas[name].first()
            return if (vertical) {
                tile.addY(if (tile.y == start.y) -1 else 1)
            } else {
                tile.addX(if (tile.x == start.x) -1 else 1)
            }
        }

        /**
         * [tile], or the closest tile to it where a flag won't replace another object
         */
        private fun dropTile(tile: Tile): Tile = Spiral.spiral(tile, 2).asSequence().firstOrNull { GameObjects.getLayer(it, ObjectLayer.GROUND) == null } ?: tile

        private const val FLAG_COLLISION = CollisionFlag.OBJECT or CollisionFlag.OBJECT_ROUTE_BLOCKER
        private val STONES = listOf("castle_wars_stones_south_west", "castle_wars_stones_north_east")

        // Whether each tunnel runs north to south
        private val ROCKS = mapOf(
            "castle_wars_rocks_north" to true,
            "castle_wars_rocks_south" to true,
            "castle_wars_rocks_west" to false,
            "castle_wars_rocks_east" to false,
        )

        // The tiles beside each team's catapult
        private val CATAPULT_TILES = mapOf(
            "saradomin" to setOf(
                Tile(2424, 3089), Tile(2423, 3089), Tile(2422, 3089), Tile(2421, 3089),
                Tile(2420, 3089), Tile(2419, 3089), Tile(2418, 3089), Tile(2417, 3089),
                Tile(2417, 3090), Tile(2416, 3090), Tile(2416, 3091), Tile(2415, 3091),
                Tile(2414, 3091), Tile(2412, 3089), Tile(2412, 3088), Tile(2412, 3087),
                Tile(2413, 3087), Tile(2413, 3086)
            ),
            "zamorak" to setOf(
                Tile(2375, 3118), Tile(2376, 3118), Tile(2377, 3118), Tile(2378, 3118),
                Tile(2379, 3118), Tile(2380, 3118), Tile(2381, 3118), Tile(2382, 3118),
                Tile(2382, 3117), Tile(2383, 3117), Tile(2383, 3116), Tile(2384, 3116),
                Tile(2385, 3116), Tile(2387, 3118), Tile(2387, 3119), Tile(2387, 3120),
                Tile(2386, 3120), Tile(2386, 3121)
            ),
        )
    }
}
