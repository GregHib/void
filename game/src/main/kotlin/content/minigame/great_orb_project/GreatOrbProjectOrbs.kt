package content.minigame.great_orb_project

import content.entity.player.equip.Equipping
import content.entity.proj.shoot
import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_END
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactNpc
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Yellow and green orbs which are moved with wands and absorbed by the altar when beside it.
 */
class GreatOrbProjectOrbs : Script {
    init {
        npcDefaultMode("yellow_orb,green_orb") { EmptyMode }

        itemAdded("yellow_attractor,green_attractor", "worn_equipment") {
            set("gop_wand", "attractor")
        }

        itemAdded("yellow_repeller,green_repeller", "worn_equipment") {
            set("gop_wand", "repeller")
        }

        npcApproach("Attract", "yellow_orb,green_orb") { (target) ->
            move(target, attract = true)
        }

        npcApproach("Repel", "yellow_orb,green_orb") { (target) ->
            move(target, attract = false)
        }

        npcApproach("Change-wand", "yellow_orb,green_orb") { (target) ->
            changeWand(target)
        }

        npcMoved("yellow_orb,green_orb") {
            absorb()
        }
    }

    private suspend fun Player.changeWand(orb: NPC) {
        val team = get("gop_team", "")
        val attract = equipped(EquipSlot.Weapon).id == "${team}_repeller"
        val index = inventory.indexOf(if (attract) "${team}_attractor" else "${team}_repeller")
        if (index == -1) {
            return
        }
        Equipping.equip(this, inventory[index], index)
        message("Swapping wands.")
        delay(1)
        interactNpc(orb, if (attract) "Attract" else "Repel")
    }

    /**
     * Orbs of a player's own colour are moved until interrupted, opposing orbs only once per click
     */
    private suspend fun Player.move(orb: NPC, attract: Boolean) {
        val interact = mode as? Interact ?: return
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        val team = get("gop_team", "")
        val colour = orb.id.removeSuffix("_orb")
        if (orb !in game.orbs) {
            return
        }
        steps.clear()
        if (colour != team) {
            if (game.clock >= ROUND_END - UNRESPONSIVE_TICKS) {
                message("The $colour orbs have stopped responding to $team wands.")
                return
            }
            pulse(game, orb, attract)
            GreatOrbProject.addActivity(this, OPPONENT_ACTIVITY)
            return
        }
        pulse(game, orb, attract)
        while (true) {
            // Starts from further away than the wands carry on working at
            if (interact.arrived(RANGE)) {
                interact.launched = true
            } else {
                interact.recalculate()
                interact.updateRange(RANGE, update = false)
            }
            pause(1)
            if (mode != interact || orb !in game.orbs || orb.contains("gop_absorbed")) {
                return
            }
            if (interact.arrived(RANGE)) {
                pulse(game, orb, attract)
            }
        }
    }

    private fun Player.pulse(game: GreatOrbProjectGame, orb: NPC, attract: Boolean) {
        if (orb.contains("gop_absorbed")) {
            return
        }
        val team = get("gop_team", "")
        set("gop_contributed_${game.current.rowId}", true)
        GreatOrbProject.addActivity(this, ACTIVITY)
        val level = levels.get(Skill.Runecrafting)
        val wand = Tables.get("great_orb_project_wands").rows().last { it.int("level") <= level }
        val front = tile.add(tile.directionTo(orb.tile))
        if (attract) {
            anim(wand.string("attract_anim"))
            gfx("${wand.string("attract_gfx")}_$team")
            orb.tile.shoot("gop_${team}_projectile", front, delay = 0, flightTime = 45, height = 31, endHeight = 31, curve = 0, width = 0)
        } else {
            anim(wand.string("repel_anim"))
            gfx("${wand.string("repel_gfx")}_$team")
            front.shoot("gop_${team}_projectile", orb, delay = 0, flightTime = 45, height = 31, endHeight = 35, curve = 0, offset = 44, width = 0)
        }
        val dx = tile.x - orb.tile.x
        val dy = tile.y - orb.tile.y
        val distance = max(abs(dx), abs(dy))
        // Attracted orbs stop beside the player
        val tiles = wand.int("tiles")
        val steps = if (attract) min(tiles, distance - 1) else -tiles
        if (distance == 0 || steps == 0) {
            return
        }
        // Three tiles every two ticks is a walk and a run
        orb.running = tiles > 3 || (tiles == 3 && GameLoop.tick % 2 == 0)
        orb.walkTo(orb.tile.add(dx * steps / distance, dy * steps / distance))
    }

    private fun NPC.absorb() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        if (contains("gop_absorbed") || this !in game.orbs || game.altarDistance(tile) > 1) {
            return
        }
        set("gop_absorbed", true)
        steps.clear()
        mode = EmptyMode
        queue("gop_absorb", 2) {
            if (this@absorb !in game.orbs) {
                return@queue
            }
            anim("rcguild_orb_despawn")
            val colour = id.removeSuffix("_orb")
            if (colour == "yellow") {
                game.yellowScore++
            } else {
                game.greenScore++
            }
            set("gop_scored", true)
            game.spawnOrb(colour)
            delay(2)
            if (game.orbs.remove(this@absorb)) {
                NPCs.remove(this@absorb)
            }
        }
    }

    companion object {
        private const val RANGE = 7
        private const val UNRESPONSIVE_TICKS = 50
        private const val ACTIVITY = 15
        private const val OPPONENT_ACTIVITY = 75
    }
}
