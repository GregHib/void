package content.skill.dungeoneering.boss

import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * https://runescape.wiki/w/Warped_Gulega
 */
class WarpedGulega : Script {
    init {
        npcAttack("warped_gulega", "melee") { target ->
            areaGfx("warped_gulega_tentacle", target.tile)
        }

        npcAttack("warped_gulega", "tentacles", handler = ::tentacles)
    }

    /**
     * Four tentacles close in on the target's tile, anyone still stood there at the end is left on 1 life point
     */
    private fun tentacles(boss: NPC, target: Character) {
        val centre = target.tile
        surround(boss, centre, 2)
        boss.queue("warped_gulega_tentacles_close", 2) {
            lash(boss)
            surround(boss, centre, 1)
        }
        boss.queue("warped_gulega_tentacles_strike", 4) {
            lash(boss)
            strike(boss, centre)
        }
    }

    private fun lash(boss: NPC) {
        boss.anim("warped_gulega_melee")
        boss.gfx("warped_gulega_tentacle_cast")
    }

    private fun surround(boss: NPC, centre: Tile, distance: Int) {
        val room = boss.dungeonRoomBounds()
        for (direction in Direction.ordinal) {
            val tile = centre.add(direction.delta.x * distance, direction.delta.y * distance)
            if (tile in room) {
                areaGfx("warped_gulega_tentacle", tile)
            }
        }
    }

    private fun strike(boss: NPC, centre: Tile) {
        areaGfx("warped_gulega_tentacle", centre)
        for (player in boss.dungeonRoomPlayers()) {
            val damage = player.levels.get(Skill.Constitution) - 1
            if (player.tile == centre && damage > 0) {
                player.directHit(damage, type = "instant_kill", source = boss) // Ignores soaking
            }
        }
        // Gives a moment to recover before the next attack
        boss.start("action_delay", 5) // Guess
    }
}
