package content.area.kandarin.baxtorian_falls.ancient_cavern

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.skill.slayer.categories
import content.skill.slayer.slayerMaster
import content.skill.slayer.slayerTask
import content.skill.slayer.slayerTaskRemaining
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.chat.cantReach
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class KuradalsDungeon : Script {
    init {
        objTeleportTakeOff("Enter", "kuradal_dungeon_cave") { _, _ ->
            if (inventory.items.any { it.id == "cannon_barrels" || it.id == "cannon_furnace" || it.id == "cannon_stand" || it.id == "cannon_base" }) {
                npc<Neutral>("kuradal", "No cannons are allowed in there.") // TODO proper message
                return@objTeleportTakeOff Teleport.CANCEL
            }
            if (slayerTaskRemaining <= 0 || slayerMaster != "kuradal") {
                npc<Neutral>("kuradal", "Sorry, my dungeon is exclusive only to those who need to go in there.")
                player<Quiz>("Exclusive?")
                npc<Neutral>("kuradal", "Yes, I only allow pupils of Slayer into this dungeon and only if they need to slayer the creatures I've caught inside.")
                player<Quiz>("I see. So what creatures do I need to be assigned to kill; what creatures are inside?")
                npc<Happy>("kuradal", "Well, I took a holiday tour of Gielinor and brought back some 'souvenirs'. Of course, as a Slayer master, 'souvenirs' means hellhounds, greater demons, gargoyles, abyssal demons, airut, dark beasts, and blue, iron, and steel dragons.")
                player<Laugh>("I'd usually keep it simple with a postcard.")
                npc<Quiz>("kuradal", "What was that?")
                player<Unamused>("I said that must have been hard.")
                return@objTeleportTakeOff Teleport.CANCEL
            }
            Teleport.CONTINUE
        }

        objectOperate("Pass", "kuradal_barrier") { (target) ->
            if (target.rotation == 2) { // vertical
                val x = if (tile.x <= target.tile.x) target.tile.x + 1 else target.tile.x
                val y = tile.y.coerceIn(target.tile.y, target.tile.y + 1)
                walkOverDelay(tile.copy(y = y))
                anim("pass_through_barrier")
                exactMoveDelay(Tile(x, y))
            } else if (target.rotation == 3) { // horizontal
                val x = tile.x.coerceIn(target.tile.x, target.tile.x + 1)
                val y = if (tile.y >= target.tile.y) target.tile.y - 1 else target.tile.y
                walkOverDelay(tile.copy(x = x))
                anim("pass_through_barrier")
                exactMoveDelay(Tile(x, y))
            }
        }

        // https://youtu.be/06t9JSw5ybw?t=123
        // TODO the cache also has an animation for falling, the chance is unknown
        objectOperate("Run-across", "kuradal_dungeon_gap") { (target) ->
            if (!has(Skill.Agility, 90)) {
                message("You need 90 Agility to run over this gap.") // https://youtu.be/2lM2j_UrVKk?t=106
                return@objectOperate
            }
            val direction = if (target.tile.y == 5261) Direction.NORTH else Direction.SOUTH
            val start = Tile(1641, if (direction == Direction.NORTH) 5260 else 5268)
            walkToDelay(start)
            face(direction)
            delay()
            anim("wall_run_${direction.name.lowercase()}")
            // Winds up on the ledge before running
            exactMoveDelay(start.addY(direction.delta.y * 8), startDelay = 40, delay = 90, direction = direction)
            exp(Skill.Agility, 6.0)
        }

        objectOperate("Climb-over", "kuradal_dungeon_low_wall") { (target) ->
            climbLowWall(target)
        }

        // Nobody can stand in front of the ends of the wall, so they're climbed from the middle
        objectApproach("Climb-over", "kuradal_dungeon_low_wall_east,kuradal_dungeon_low_wall_west") { (target) ->
            approachRange(1)
            if (!tile.within(target.tile, 1)) {
                cantReach()
                return@objectApproach
            }
            climbLowWall(target)
        }

        canAttack("mound_feldip_hills") { target ->
            if (target.tile in Areas["kuradals_dungeon"] && !target.categories.contains(slayerTask)) {
                message("You're not down here to kill those.") // https://youtu.be/GU7I1GyaNEU?t=4
                false
            } else {
                true
            }
        }
    }

    // https://youtu.be/0shwB-wpujE?t=29
    private suspend fun Player.climbLowWall(target: GameObject) {
        if (!has(Skill.Agility, 86)) {
            message("You need 86 Agility to climb over this wall.") // https://youtu.be/2lM2j_UrVKk?t=106
            return
        }
        val end = if (tile.y < target.tile.y) Tile(1633, 5294) else Tile(1633, 5292)
        val start = if (tile.y < target.tile.y) Tile(1633, 5292) else Tile(1633, 5294)
        val direction = if (tile.y < target.tile.y) Direction.NORTH else Direction.SOUTH
        walkOverDelay(start)
        face(direction)
        delay()
        anim("rocks_pile_climb")
        exactMoveDelay(end, 60, direction = direction)
        exp(Skill.Agility, 6.0)
    }
}
