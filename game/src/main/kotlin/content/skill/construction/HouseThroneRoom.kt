package content.skill.construction

import content.entity.player.dialogue.type.choice
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.construction.House.Companion.leaveHouse
import content.skill.construction.HouseChallenge.Companion.announce
import content.skill.construction.HouseChallenge.Companion.startChallenge
import content.skill.construction.HouseChallenge.Companion.stopChallenge
import content.skill.construction.HouseFurniture.Companion.pick
import content.skill.construction.HouseGrid.roomBelow
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseHotspots.houseFurnitureHotspots
import content.skill.construction.HouseHotspots.houseFurnitureRooms
import content.skill.construction.HouseHotspots.portalDirection
import content.skill.construction.HouseOubliette.Companion.fallIntoOubliette
import content.skill.construction.HouseRooms.houseRoom
import content.skill.construction.HouseRooms.houseRoomIds
import content.skill.construction.HouseRooms.houseRoomPositions
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

/**
 * Throne room levers trigger the trap built on the floor in front of the throne and let the owner turn on challenge mode.
 * Anybody can pull the lever, which either catches everyone stood on the middle of the floor or lets them back out.
 * https://runescape.wiki/w/Throne_room?oldid=3567199
 */
class HouseThroneRoom : Script {
    private val levers = "oak_lever,teak_lever,mahogany_lever"
    private val trapFloors = listOf("throne_room_floor_space", "throne_room_floor_space_2", "throne_room_floor_space_3", "throne_room_floor_space_4", "throne_room_floor_space_5", "throne_room_floor_space_6")

    init {
        objectOperate("Pull", levers) { (target) ->
            val base = houseBase() ?: return@objectOperate
            val owner = houseOwner() ?: return@objectOperate
            if (owner["house_build_mode", false]) {
                message("You can't do that in building mode.") // TODO proper message
                return@objectOperate
            }
            val position = roomPosition(base, target.tile.zone) ?: return@objectOperate
            pull(target)
            if (owner.contains("house_cage_$position")) {
                owner.release(position)
                return@objectOperate
            }
            val middle = roomZone(base, position).tile.add(3, 3)
            when (trapFloors.firstNotNullOfOrNull { owner.houseFurniture(position, it) }) {
                "steel_cage_2" -> owner.cage(position, middle, "throne_room_steel_cage")
                "trapdoor_4" -> drop(owner, base, position, owner.victims(middle))
                "lesser_magic_cage" -> {
                    owner.cage(position, middle, "throne_room_magic_circle")
                    judge(owner, base, position, greater = false)
                }
                "greater_magic_cage" -> {
                    owner.cage(position, middle, "throne_room_greater_magic_circle")
                    judge(owner, base, position, greater = true)
                }
                else -> message("There is no fiendish mechanism for the lever to activate.")
            }
        }

        objectOperate("Challenge-mode", levers) { (target) ->
            if (!inOwnHouse()) {
                message("You can only do that in your own house.")
                return@objectOperate
            }
            if (get("house_build_mode", false)) {
                message("You can't do that in building mode.") // TODO proper message
                return@objectOperate
            }
            if (get("house_challenge_mode", false)) {
                pull(target)
                announce("Challenge mode is off.") // TODO proper message
                stopChallenge()
                return@objectOperate
            }
            choice("Which mode would you like?") {
                // https://youtu.be/kLYcT26KFRE?t=73
                option("Challenge mode") {
                    pull(target)
                    startChallenge(pvp = false)
                    announce("Challenge mode is on.") // TODO proper message
                }
                option("PvP challenge mode") {
                    pull(target)
                    startChallenge(pvp = true)
                    announce("PvP Challenge mode is on.")
                }
                option("Cancel")
            }
        }
    }

    private fun Player.pull(lever: GameObject) {
        face(lever)
        anim("pull_throne_room_lever")
        lever.anim("throne_room_lever_pulled")
    }

    /**
     * Everyone in this players house standing on the four tiles from [middle]
     */
    private fun Player.victims(middle: Tile): List<Player> = Players.filter {
        it.get<String>("house_owner") == accountName && it.tile.level == middle.level && it.tile.x - middle.x in 0..1 && it.tile.y - middle.y in 0..1
    }

    /**
     * Traps everyone on the [middle] of the throne room at [position] in a cage until the lever is pulled again or they leave the house
     */
    private fun Player.cage(position: Int, middle: Tile, id: String) {
        val cage = if (id == "throne_room_steel_cage") {
            // Each corner faces a different way
            listOf(middle to 1, middle.addX(1) to 0, middle.addY(1) to 2, middle.add(1, 1) to 3).map { (tile, rotation) -> GameObjects.add(id, tile, rotation = rotation, collision = false) }
        } else {
            listOf(GameObjects.add(id, middle, collision = false))
        }
        if (id == "throne_room_steel_cage") {
            cage.forEach { it.anim("cage_throneroom_fall") }
        }
        areaSound("poh_dropcage", middle)
        set("house_cage_$position", cage)
        for (victim in victims(middle)) {
            victim.steps.clear()
            victim["house_caged"] = position
            victim.start("movement_delay", -1)
            victim.message("You've been trapped in a cage!") // TODO proper message
        }
    }

    /**
     * Drops [victims] into the oubliette below the throne room at [position], if there is one
     */
    private fun Player.drop(owner: Player, base: Zone, position: Int, victims: List<Player>) {
        val below = roomBelow(position)
        if (owner.houseRoom(below) != "oubliette") {
            message("There is no oubliette below to drop anyone into.") // TODO proper message
            return
        }
        for (victim in victims) {
            victim.fallIntoOubliette(owner, base, below)
        }
    }

    /**
     * Pick what happens to the prisoners of a magic cage, greater cages can also send guests somewhere else.
     * They're kept inside until the lever is next pulled when nothing is picked.
     * https://runescape.wiki/w/Greater_magic_cage?oldid=4305446
     */
    private suspend fun Player.judge(owner: Player, base: Zone, position: Int, greater: Boolean) {
        if (owner.prisoners(position).isEmpty()) {
            owner.release(position)
            return
        }
        choice("What would you like to do with your prisoners?") {
            // TODO proper message
            option("Release") {
                owner.release(position)
            }
            option("Drop into oubliette") {
                val prisoners = owner.prisoners(position)
                owner.release(position)
                drop(owner, base, position, prisoners)
            }
            if (greater) {
                option("Expel from house") {
                    val prisoners = owner.prisoners(position) - owner
                    owner.release(position)
                    prisoners.forEach { it.leaveHouse() }
                }
                option("Teleport to...") {
                    teleport(owner, position)
                }
            }
        }
    }

    /**
     * Teleports prisoners to one of the destinations of the portals in the house
     */
    private suspend fun Player.teleport(owner: Player, position: Int) {
        val rows = Tables.get("house_portals").rows()
        val rooms = owner.houseFurnitureRooms
        val destinations = owner.houseFurnitureHotspots.mapIndexedNotNull { index, hotspot -> rows.getOrNull(owner.portalDirection(rooms[index], hotspot) - 1) }.distinct()
        if (destinations.isEmpty()) {
            message("There are no portals in this house to send them through.") // TODO proper message
            return
        }
        val index = pick(destinations.map { it.string("name") })
        val spell = destinations.getOrNull(index)?.string("spell") ?: return
        val prisoners = owner.prisoners(position) - owner
        owner.release(position)
        for (prisoner in prisoners) {
            prisoner.leaveHouse(teleport = false)
            prisoner.tele(Areas[spell].random(prisoner) ?: continue)
        }
    }

    companion object {
        /**
         * Lets everyone out of the cages in this players throne rooms, before the house is left or changed
         */
        fun Player.releaseCages() {
            for ((index, room) in houseRoomIds.withIndex()) {
                if (room == "throne_room") {
                    release(houseRoomPositions[index])
                }
            }
        }

        private fun Player.prisoners(position: Int): List<Player> = Players.filter { it.get<String>("house_owner") == accountName && it.get<Int>("house_caged") == position }

        private fun Player.release(position: Int) {
            for (prisoner in prisoners(position)) {
                prisoner.clear("house_caged")
                prisoner.stop("movement_delay")
            }
            for (cage in remove<List<GameObject>>("house_cage_$position") ?: return) {
                cage.remove(collision = false)
            }
        }
    }
}
