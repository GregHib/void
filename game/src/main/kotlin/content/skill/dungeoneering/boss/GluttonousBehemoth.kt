package content.skill.dungeoneering.boss

import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Gluttonous_behemoth
 */
class GluttonousBehemoth : Script {
    init {
        npcSpawn("rand_survival_boss_*") {
            // The carcass is turned with the room
            val rotation: Int = get("room_rotation", 0)
            GameObjects.add("rand_survival_food", dungeonRoomTile(1, 11, 3), rotation = (3 + rotation) % 4)
        }

        // Doesn't fight while going for food
        npcCombatPrepare("rand_survival_boss_*") { !hasClock("behemoth_feeding") }

        npcCombatDamage("rand_survival_boss_*") {
            val health = levels.get(Skill.Constitution)
            if (health <= 0 || health > levels.getMax(Skill.Constitution) / 2) {
                return@npcCombatDamage
            }
            // Only eats once per floor
            if (contains("behemoth_fed") || hasClock("behemoth_feeding") || blocked()) {
                return@npcCombatDamage
            }
            set("behemoth_walk_ticks", 0)
            set("behemoth_meal_ticks", 0)
            feed()
        }
    }

    private fun NPC.feed() {
        start("behemoth_feeding", 2)
        queue("behemoth_feed", 1) {
            step()
        }
    }

    private fun NPC.step() {
        if (dead) {
            return
        }
        val spot = dungeonRoomTile(4, 10, size)
        if (get("behemoth_meal_ticks", 0) == 0) {
            // A player stood in the way stops it reaching the carcass
            if (blocked() || inc("behemoth_walk_ticks") > 20) {
                resume()
                return
            }
            if (tile != spot) {
                walkTo(spot)
                feed()
                return
            }
            anim("gluttonous_behemoth_eat")
            set("behemoth_fed", true)
        }
        mode = PauseMode
        face(dungeonRoomTile(2, 12))
        // Heals were 2.9-3.1% of its health a tick
        val max = levels.getMax(Skill.Constitution)
        directHit(max * random.nextInt(29..31) / 1000, "healed")
        if (inc("behemoth_meal_ticks") >= MEAL_TICKS) {
            clearAnim()
            resume()
            return
        }
        feed()
    }

    /**
     * Whether a player is stood between the boss and the carcass
     */
    private fun NPC.blocked(): Boolean {
        val gap = (10..14).map { dungeonRoomTile(4, it) }
        return dungeonRoomPlayers().any { it.tile in gap }
    }

    private fun NPC.resume() {
        stop("behemoth_feeding")
        mode = PauseMode
        val player = dungeonRoomPlayers().minByOrNull { it.tile.distanceTo(tile, size, size) } ?: return
        interactPlayer(player, "Attack")
    }

    private companion object {
        private const val MEAL_TICKS = 20
    }
}
