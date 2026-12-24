package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.NexSmoke.Companion.disablePrayers
import content.entity.combat.hit.Damage
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.effect.freeze
import content.entity.effect.stun
import content.entity.effect.toxin.poison
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * https://runescape.wiki/w/Ancient_warrior?oldid=3848522
 * https://runescape.wiki/w/Ancient_ranger?oldid=3816585
 * https://runescape.wiki/w/Ancient_mage?oldid=3805942
 * https://runescape.wiki/w/Blood_reaver?oldid=3843198
 */
class PrisonFollowers : Script {

    init {
        huntPlayer("ancient_warrior", "ancient_prison") { attackUnlessProtected(this, it, "crush_defence", 240) }

        huntPlayer("ancient_ranger", "ancient_prison") { attackUnlessProtected(this, it, "range_defence", 230) }

        // https://runescape.wiki/w/God_Wars_Dungeon?oldid=3902487
        huntPlayer("ancient_mage_god_wars_dungeon", "ancient_prison") { attackUnlessProtected(this, it, "magic_defence", 250) }

        huntPlayer("blood_reaver", "ancient_prison") { attackUnlessProtected(this, it, "magic_defence", 100) }

        // https://youtu.be/Kq5Gg7ZFqs8?t=226 and https://youtu.be/FfSLlmtWO3s?t=88
        npcAttack("ancient_ranger", "binding_arrow") { target ->
            queue("ancient_ranger_bind", 1) {
                if (target is Player && stun(target, 5, delay = false, message = false, gfx = "snare_impact")) {
                    target.message("The arrow binds you to the spot!")
                    disablePrayers(target, 8)
                }
            }
        }

        npcAttack("ancient_warrior", "dust") { target ->
            // Closes in on them in an X every two ticks and hits another two after: https://youtu.be/gtPDvQBBVRg?t=125
            val tile = target.tile
            dust(tile, 2)
            queue("ancient_warrior_dust", 2) {
                dust(tile, 1)
                queue("ancient_warrior_dust", 2) {
                    dust(tile, 0)
                    queue("ancient_warrior_dust", 2) {
                        if (target.tile.within(tile, 1)) {
                            // Commonly over 300: https://runescape.wiki/w/Ancient_warrior?oldid=3825944
                            hit(target, offensiveType = "damage", delay = 0, damage = random.nextInt(200, 403)) // TODO lowest isn't known, 217 and 222 were recorded
                        }
                    }
                }
            }
        }

        npcAttack("blood_reaver", "magic") { target ->
            // Splashes onto those standing next to the target
            for (tile in target.tile.toCuboid(1)) {
                for (player in Players.at(tile)) {
                    if (player != target) {
                        hit(player, offensiveType = "magic", damage = Damage.roll(this, player, "magic", range = 0..146))
                    }
                }
            }
        }

        npcAttack("ancient_mage", "magic") { target ->
            val spell = listOf("smoke", "shadow", "blood", "ice").random(random)
            val delay = shoot("nex_${spell}_travel", target)
            val roll = Damage.roll(this, target, "magic", range = 0..207)
            val damage = hit(target, offensiveType = "magic", delay = delay, damage = roll)
            // The effects go through prayer
            if (roll < 0) {
                return@npcAttack
            }
            target.gfx("${spell}_barrage_impact", delay)
            // TODO how often isn't known, only that it's "small" and hits of 78 and 173 took nothing: https://youtu.be/dLtnzXiovWU?t=29
            if (random.nextInt(4) == 0) {
                target.levels.drain(Skill.Prayer, 1)
            }
            when (spell) {
                "smoke" -> poison(target, 88)
                "shadow" -> target.levels.drain(Skill.Attack, multiplier = 0.15)
                "blood" -> directHit(damage / 4, "healed")
                "ice" -> freeze(target, 8)
            }
        }
    }

    private fun dust(tile: Tile, distance: Int) {
        for (corner in setOf(tile.add(distance, distance), tile.add(distance, -distance), tile.add(-distance, distance), tile.add(-distance, -distance))) {
            areaGfx("descent_of_darkness_impact", corner, rotation = Direction.NORTH_WEST)
        }
    }

    /**
     * They ignore those wearing enough armour against their own style of combat
     */
    private fun attackUnlessProtected(npc: NPC, player: Player, bonus: String, required: Int) {
        if (!Settings["world.npcs.aggression", true] || player[bonus, 0] >= required) {
            return
        }
        if (npc.mode is CombatMovement && npc.target == player) {
            return
        }
        npc.interactPlayer(player, "Attack")
    }
}
