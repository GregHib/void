package content.skill.construction

import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.HouseGrid.DUNGEON_LEVEL
import content.skill.construction.HouseGrid.roomLevel
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.houseFurnitureIds
import content.skill.construction.HouseHotspots.houseFurnitureRooms
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.entity.obj.replace

/**
 * Challenge mode brings the monsters in the dungeon to life and hides its traps, PvP challenge mode also lets everyone in the dungeon fight.
 * Nobody loses items by dying and the monsters don't give any combat or slayer experience.
 * https://runescape.wiki/w/Dungeon_(player-owned_house)?oldid=3926141
 */
class HouseChallenge : Script {
    init {
        moved {
            if (contains("house_owner") || contains("house_dungeon")) {
                updateDungeon()
            }
        }

        val guards = "poh_skeleton,poh_guard_dog,poh_hobgoblin,poh_baby_red_dragon,huge_spider,poh_troll,poh_hellhound,rocnar," +
            "poh_demon,poh_kalphite_soldier,tok_xil_construction,poh_dagannoth,poh_steel_dragon,poh_pit_*"
        npcDeath(guards) { death ->
            val name: String = get("house_owner") ?: return@npcDeath
            death.dropItems = false
            death.respawn = false
            Players.findByAccount(name)?.openPit(get("house_room", -1))
        }
    }

    companion object {
        /**
         * Turns on challenge mode, or changes whether players can fight each other when it's already on
         */
        fun Player.startChallenge(pvp: Boolean) {
            val base = houseBase() ?: return
            stopChallenge()
            set("house_challenge_mode", true)
            set("house_pvp_mode", pvp)
            val guards = mutableListOf<NPC>()
            val statues = mutableListOf<GameObject>()
            val rooms = houseFurnitureRooms
            for ((index, furniture) in houseFurnitureIds.withIndex()) {
                val position = rooms[index]
                if (roomLevel(position) != DUNGEON_LEVEL) {
                    continue
                }
                val monster = Tables.npcOrNull("house_guards.$furniture.npc")
                if (monster == null && !furniture.endsWith("_trap") && furniture != "tangle_vine") {
                    continue
                }
                val id = Tables.objList("house_furniture.$furniture.objects").first()
                val objects = roomZone(base, position).toCuboid().mapNotNull { GameObjects.findOrNull(it, id) }
                if (monster == null) {
                    if (!furniture.endsWith("_pit_trap")) {
                        objects.forEach { it.replace("${id}_hidden", collision = false) }
                    }
                    continue
                }
                for (statue in objects) {
                    // The space it was built on would come back otherwise
                    val space = GameObjects.original(statue)
                    statue.remove(collision = false)
                    space?.remove(collision = false)
                    statues.add(statue)
                    val guard = NPCs.add(monster, statue.tile)
                    guard["house_owner"] = accountName
                    guard["house_room"] = position
                    guard["in_multi_combat"] = true
                    guards.add(guard)
                }
                for (door in get<List<GameObject>>("house_pit_doors_$position") ?: emptyList()) {
                    GameObjects.add(pitDoor(door), door.tile, door.shape, door.rotation)
                }
            }
            set("house_guards", guards)
            set("house_guard_statues", statues)
            forEachVisitor { updateDungeon() }
        }

        fun Player.stopChallenge() {
            if (remove<Boolean>("house_challenge_mode") == null) {
                return
            }
            clear("house_pvp_mode")
            for (guard in remove<List<NPC>>("house_guards") ?: emptyList()) {
                if (guard.index != -1 && !guard.dead) {
                    NPCs.remove(guard)
                }
                openPit(guard["house_room", -1])
            }
            for (statue in remove<List<GameObject>>("house_guard_statues") ?: emptyList()) {
                GameObjects.add(statue, collision = false)
            }
            val base = houseBase()
            if (base != null) {
                for (position in houseFurnitureRooms.distinct().filter { roomLevel(it) == DUNGEON_LEVEL }) {
                    for (tile in roomZone(base, position).toCuboid()) {
                        for (trap in GameObjects.at(tile)) {
                            if (trap.id.endsWith("_hidden")) {
                                trap.replace(trap.id.removeSuffix("_hidden"), collision = false)
                            }
                        }
                    }
                }
            }
            forEachVisitor { updateDungeon() }
        }

        /**
         * Whether the room at [position] still has a living monster in it
         */
        fun Player.guarded(position: Int): Boolean {
            val guards: List<NPC> = get("house_guards") ?: return false
            return guards.any { it["house_room", -1] == position && it.index != -1 && !it.dead }
        }

        /**
         * Lets players fight or be attacked by several monsters while in the dungeon, and each other in PvP challenge mode
         */
        fun Player.updateDungeon() {
            val owner = houseOwner()
            val base = houseBase()
            val active = owner != null && base != null && owner["house_challenge_mode", false] && tile.level - base.level == DUNGEON_LEVEL
            if (active) {
                set("house_dungeon", true)
                set("in_multi_combat", true)
            } else if (remove<Boolean>("house_dungeon") != null) {
                clear("in_multi_combat")
            }
            if (active && owner["house_pvp_mode", false]) {
                if (!get("house_dungeon_pvp", false)) {
                    set("house_dungeon_pvp", true)
                    set("in_pvp", true)
                    options.set(1, "Attack")
                }
            } else if (remove<Boolean>("house_dungeon_pvp") != null) {
                clear("in_pvp")
                options.remove("Attack")
            }
        }

        /**
         * Tells everyone in the house about a change to challenge mode
         */
        fun Player.announce(text: String) = forEachVisitor { message(text) }

        /**
         * Removes the doors which keep players inside of the dungeon pit at [position]
         */
        private fun Player.openPit(position: Int) {
            for (door in get<List<GameObject>>("house_pit_doors_$position") ?: return) {
                GameObjects.findOrNull(door.tile, pitDoor(door))?.remove()
            }
        }

        private fun pitDoor(space: GameObject) = if (space.id.endsWith("_left")) "poh_dungeon_ldoor_oak_closed" else "poh_dungeon_rdoor_oak_closed"

        private fun Player.forEachVisitor(block: Player.() -> Unit) {
            for (player in Players) {
                if (player.get<String>("house_owner") == accountName) {
                    block(player)
                }
            }
        }
    }
}
