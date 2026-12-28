package content.skill.dungeoneering

import com.github.michaelbull.logging.InlineLogger
import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.dungeonMembers
import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.entity.combat.killer
import content.entity.world.music.playTrack
import content.skill.slayer.categories
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.area.Rectangle

class DungeonDeaths : Script {
    init {
        playerDeath { onDeath ->
            if (!inDungeoneering) {
                return@playerDeath
            }
            val map = dungeonMap ?: return@playerDeath
            val room = map.start()
            val tile = map.tile(room)
            onDeath.teleport = tile.add(8, 6)
            inc("dungeon_deaths")
            for (member in dungeonMembers) {
                if (member != this) {
                    // https://youtu.be/ouT__1cWTTU?t=557
                    message("$name was killed.")
                }
            }
        }

        npcDeath {
            val player = killer as? Player ?: return@npcDeath
            if (!player.inDungeoneering) {
                return@npcDeath
            }
            val map = player.dungeonMap ?: return@npcDeath
            val room = map.room(tile) ?: return@npcDeath
            room.monsters--
        }

        npcDeath {
            if (!categories.contains("dungeoneering_boss")) {
                return@npcDeath
            }
            val bosses = dungeonRoomBounds().toZones(0).flatMap { zone -> NPCs.at(zone) }
            if (bosses.any { npc -> npc != this && npc.categories.contains("dungeoneering_boss") && !npc.dead }) {
                return@npcDeath
            }
            // TODO boss killed jingle
            completeBossRoom(dungeonRoomBounds())
            // TODO rewards (based on combat?)
            // https://youtu.be/nSob5r5-UtE?t=563
            // You received item:

            // https://youtu.be/2aX5poT8Fnk?t=496
            // <username> received item:
            val killer = killer as? Player ?: return@npcDeath
            val map = killer.dungeonMap ?: return@npcDeath
            killer.playTrack(DungeonMusic.combatTrack(map.theme))
        }
    }

    companion object {
        private val logger = InlineLogger()

        /**
         * Unlocks the exit in a boss room
         * @param room The bounds of the boss room, see [dungeonRoomBounds]
         */
        fun completeBossRoom(room: Rectangle) {
            for (tile in Rectangle(room.minX - 1, room.minY - 1, room.maxX + 1, room.maxY + 1)) {
                val door = GameObjects.getLayer(tile, ObjectLayer.GROUND) ?: continue
                if (door.id.startsWith("rand_dungeon_end_trapdoor_locked_")) {
                    door.replace(door.id.replace("_locked_", "_unlocked_"))
                    return
                }
            }
            logger.warn { "Unable to find dungeon exit in boss room $room" }
        }
    }
}
