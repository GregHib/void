package content.skill.construction

import content.entity.combat.hit.directHit
import content.skill.construction.House.Companion.houseBase
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.HouseGrid.roomPosition
import content.skill.construction.HouseGrid.roomZone
import content.skill.construction.HouseHotspots.houseFurniture
import content.skill.construction.HouseRooms.houseRoom
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.random

/**
 * Oubliettes hold the players dropped into them from the throne room, or caught by a teleport trap, in a cage.
 * Flame pits and tentacle pools hurt anyone inside them while challenge mode is on, spikes only hurt when landing on them.
 * https://runescape.wiki/w/Oubliette?oldid=3920857
 */
class HouseOubliette : Script {
    init {
        moved {
            if (contains("house_owner") && !softTimers.contains("oubliette") && floor() != null) {
                softTimers.start("oubliette")
            }
        }

        timerStart("oubliette") {
            if (floor() == "tentacle_pool") {
                renderEmote("swim")
            }
            2
        }

        timerTick("oubliette") {
            val floor = floor() ?: return@timerTick Timer.CANCEL
            if (houseOwner()?.get("house_challenge_mode", false) != true) {
                return@timerTick Timer.CONTINUE
            }
            when (floor) {
                // https://runescape.wiki/w/Flame_pit?oldid=4298947
                "flame_pit" -> directHit(random.nextInt(12, 37))
                // https://runescape.wiki/w/Tentacle_pool?oldid=4299066
                "tentacle_pool" -> if (random.nextInt(3) == 0) { // Guessed
                    val tentacle = NPCs.add("poh_tentacle", tile, ticks = 3)
                    tentacle.anim("tentacle_monster_attack")
                    areaSound("poh_tentacle_hit", tile)
                    directHit(random.nextInt(0, 41))
                }
            }
            Timer.CONTINUE
        }

        timerStop("oubliette") {
            clearRenderEmote()
        }
    }

    /**
     * The harmful floor the player is currently in
     */
    private fun Player.floor(): String? {
        val base = houseBase() ?: return null
        val owner = houseOwner() ?: return null
        val position = roomPosition(base, tile.zone) ?: return null
        val corner = tile.zone.tile
        if (owner.houseRoom(position) != "oubliette" || tile.x - corner.x !in 2..5 || tile.y - corner.y !in 2..5) {
            return null
        }
        return owner.houseFurniture(position, "oubliette_floor").takeIf { it == "flame_pit" || it == "tentacle_pool" }
    }

    companion object {
        /**
         * Drops the player into the middle of the oubliette at [position] in [owner]'s house
         */
        fun Player.fallIntoOubliette(owner: Player, base: Zone, position: Int) {
            val floor = owner.houseFurniture(position, "oubliette_floor")
            tele(roomZone(base, position).tile.add(3 + random.nextInt(2), 3 + random.nextInt(2)))
            anim(if (floor == "tentacle_pool") "human_fall_from_sky_water" else "human_fall_from_sky")
            sound(
                when (floor) {
                    "spikes" -> "poh_pitfall_land_spikes"
                    "flame_pit" -> "poh_pitfall_land_fire"
                    "tentacle_pool" -> "poh_pitfall_land_water"
                    else -> "poh_pitfall_land_floor"
                },
            )
            if (floor == "spikes") {
                directHit(random.nextInt(50, 151)) // Guessed
            }
        }
    }
}
