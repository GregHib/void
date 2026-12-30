package content.minigame.great_orb_project

import content.entity.player.equip.Equipping
import content.entity.proj.shoot
import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_END
import content.minigame.great_orb_project.GreatOrbProjectGame.Companion.ALTAR_SIZE
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactNpc
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Yellow and green orbs which are moved with wands and absorbed by the altar when beside it.
 */
class GreatOrbProjectOrbs : Script {
    init {
        npcDefaultMode("yellow_orb,green_orb") { EmptyMode }

        itemAdded("*_attractor", "worn_equipment") {
            set("gop_wand", "attractor")
        }

        itemAdded("*_repeller", "worn_equipment") {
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
        val game = GreatOrbProject.game(this) ?: return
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
        anim("rcguild_player_attract_ready")
        val front = tile.add(tile.directionTo(orb.tile))
        if (attract) {
            gfx("gop_attract_$team")
            orb.tile.shoot("gop_${team}_projectile", front, delay = 0, flightTime = 45, height = 31, endHeight = 31, curve = 0)
        } else {
            gfx("gop_repell_$team")
            front.shoot("gop_${team}_projectile", orb, delay = 0, flightTime = 45, height = 31, endHeight = 35, curve = 0)
        }
        val dx = tile.x - orb.tile.x
        val dy = tile.y - orb.tile.y
        val distance = max(abs(dx), abs(dy))
        // Attracted orbs stop beside the player
        val steps = if (attract) min(ORB_STEPS, distance - 1) else -ORB_STEPS
        if (distance == 0 || steps == 0) {
            return
        }
        orb.walkTo(orb.tile.add(dx * steps / distance, dy * steps / distance))
    }

    private fun NPC.absorb() {
        val game = get<GreatOrbProjectGame>("gop_game") ?: return
        if (contains("gop_absorbed") || this !in game.orbs || altarDistance(game, tile) > 1) {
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
            GreatOrbProjectOverlay.updateScore(game)
            spawn(game, colour)
            delay(2)
            if (game.orbs.remove(this@absorb)) {
                NPCs.remove(this@absorb)
            }
        }
    }

    companion object {
        private const val RANGE = 7
        private const val ORB_STEPS = 2
        private const val SPAWN_DISTANCE = 3
        private const val UNRESPONSIVE_TICKS = 50
        private const val ACTIVITY = 15
        private const val OPPONENT_ACTIVITY = 75

        fun spawn(game: GreatOrbProjectGame, colour: String) {
            val tile = spawnTile(game) ?: return
            val orb = NPCs.add("${colour}_orb", tile)
            orb["gop_game"] = game
            orb.anim("rcguild_orb_spawn")
            game.orbs.add(orb)
        }

        private fun spawnTile(game: GreatOrbProjectGame): Tile? {
            val area = Areas["great_orb_project_${game.current.rowId}"]
            repeat(100) {
                val tile = area.random() ?: return null
                if (altarDistance(game, tile) >= SPAWN_DISTANCE && game.orbs.none { it.tile == tile }) {
                    return tile
                }
            }
            return null
        }

        fun altarDistance(game: GreatOrbProjectGame, tile: Tile) = tile.distanceTo(game.current.tile("altar"), ALTAR_SIZE, ALTAR_SIZE)
    }
}
