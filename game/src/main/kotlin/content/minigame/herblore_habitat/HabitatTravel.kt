package content.minigame.herblore_habitat

import content.entity.combat.hit.damage
import content.entity.gfx.areaGfx
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class HabitatTravel : Script {

    init {
        // Chances and damage https://runescape.wiki/w/Vine_(jade_vine_maze,_Agility_obstacle)#Success_chance
        // https://runescape.wiki/w/Juju_teleport_spiritbag?oldid=3871053
        itemOption("Teleport", "juju_teleport_spiritbag") {
            teleport("juju_teleport_spiritbag")
        }

        itemOption("Teleport", "witchdoctor_mask", "*") {
            teleport("witchdoctor_mask")
        }

        teleportRemoveItems("spirit_tree") { item ->
            item != "juju_teleport_spiritbag" || inventory.remove(item)
        }

        objectOperate("Climb", "habitat_climbable_vine") { (target) ->
            climbFence(target)
        }

        objectOperate("Climb-up", "habitat_vine_ground_climb_up") { (target) ->
            // https://runescape.wiki/w/Transcript:Vine_(Herblore_Habitat)
            if (levels.getMax(Skill.Agility) < 55) {
                message("You need at least level 55 Agility to climb on to this vine.")
                return@objectOperate
            }
            anim("habitat_vine_climb")
            delay(2)
            clearAnim()
            tele(target.tile.add(inwards(target)).copy(level = 1))
        }

        objectOperate("Climb-down", "habitat_vine_ground_climb_down") { (target) ->
            anim("habitat_vine_climb")
            delay(2)
            clearAnim()
            tele(target.tile.add(inwards(target).inverse()).copy(level = 0))
        }

        objectOperate("Climb-up", "habitat_vine_top_climb_up") { (target) ->
            anim("climb_up")
            delay(2)
            if (!Level.success(levels.get(Skill.Agility), 155..308)) {
                message("You slip and fail.")
                damage(40)
                exp(Skill.Agility, 1.0)
                return@objectOperate
            }
            tele(target.tile.copy(level = 2))
            exp(Skill.Agility, 10.0)
        }

        objectOperate("Climb-down", "habitat_vine_top_climb_down") { (target) ->
            anim("climb_down")
            delay(2)
            tele(target.tile.add(inwards(target).inverse()).copy(level = 1))
            if (Level.success(levels.get(Skill.Agility), 168..320)) {
                exp(Skill.Agility, 10.0)
            } else {
                message("You slip and fail.")
                damage(20)
                exp(Skill.Agility, 1.0)
            }
        }

        objectOperate("Cross", "habitat_vine_cross") { (target) ->
            val east = target.tile.x < MIDDLE
            val end = Tile(if (east) 2972 else 2967, target.tile.y, 2)
            walkToDelay(Tile(if (east) 2967 else 2972, target.tile.y, 2))
            // Known only from after a patch in 2017 made it easier TODO chance before then
            // https://runescape.wiki/w/Vine_(Herblore_Habitat)#Success_chance
            if (!Level.success(levels.get(Skill.Agility), 64..256)) {
                fallIn(east)
                return@objectOperate
            }
            anim("habitat_vine_cross")
            exactMoveDelay(end, delay = 114, direction = if (east) Direction.EAST else Direction.WEST)
            exp(Skill.Agility, 10.0)
        }
    }

    /**
     * Swims north of the vine and back to the side it was crossed from
     * https://youtu.be/dDj1rH0wstI?t=212
     */
    private suspend fun Player.fallIn(east: Boolean) {
        val river = Tile(if (east) 2968 else 2969, 2904)
        walkOverDelay(river.copy(y = 2903, level = 2))
        message("You lose your footing and fall into the water.")
        anim(if (east) "fall_off_log_left" else "fall_off_log_right")
        delay()
        clearAnim()
        tele(river)
        renderEmote("swim")
        sound("water_splash")
        delay()
        // The client has to be down on the river to see it
        areaGfx("big_splash", river)
        walkOverDelay(river.copy(y = 2907))
        walkOverDelay(Tile(if (east) 2966 else 2971, 2907))
        clearRenderEmote()
        exp(Skill.Agility, 1.0)
        message("You scramble out of the water before the sharks take an interest.")
    }

    private fun Player.teleport(item: String) {
        if (delayed) {
            return
        }
        Teleport.teleport(this, Areas["herblore_habitat_teleport"].random(this) ?: return, "spirit_tree", spell = item)
    }

    /**
     * Fences run east to west between the camps
     */
    private suspend fun Player.climbFence(fence: GameObject) {
        val x = tile.x.coerceIn(fence.tile.x, fence.tile.x + 2)
        val north = tile.y <= fence.tile.y
        val start = Tile(x, fence.tile.y + if (north) -1 else 1)
        if (tile != start) {
            walkToDelay(start)
        }
        face(if (north) Direction.NORTH else Direction.SOUTH)
        // The animation itself carries the player over
        anim("habitat_vine_climb")
        delay(2)
        clearAnim()
        tele(x, fence.tile.y + if (north) 1 else -1)
    }

    private fun inwards(vine: GameObject) = if (vine.tile.x < MIDDLE) Direction.EAST else Direction.WEST

    private companion object {
        /** Between the southern camp and the island */
        private const val MIDDLE = 2970
    }
}
