package content.minigame.barbarian_assault

import content.entity.combat.Combat
import content.entity.combat.attacking
import content.entity.combat.hit.hit
import content.entity.proj.shoot
import content.entity.world.music.playTrack
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.move.Movement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Comes up through the trapdoor on the last wave and lays the eggs which are her undoing
 * https://runescape.wiki/w/Penance_Queen?oldid=5083451
 */
class PenanceQueen : Script {
    init {
        npcAfterDeath("penance_queen") {
            penanceWave?.queenDead = true
        }
    }

    companion object {
        // "25 ticks after all monsters are killed, or 4 minutes after the wave starts, whichever comes first"
        // https://oldschool.runescape.wiki/w/Penance_Queen
        private const val APPEAR_TICKS = 25
        private const val EMERGE_TICKS = 2 // https://youtu.be/Gpn5DnxYqlo?t=540
        private const val FIRST_ATTACK = 9 // https://youtu.be/Gpn5DnxYqlo?t=547

        // Every nine seconds without fail, with other attacks four ticks apart in between
        // https://youtu.be/Cg4dLFlDTc4?t=713, https://youtu.be/lKBgGIH7EnI?t=256
        private const val VOLLEY_TICKS = 15
        private const val ATTACK_TICKS = 4
        private const val VOLLEY_CHANCE = 3 // Four of the twelve in between seen hit everybody as well
        private const val LAY_TICKS = 10 // https://youtu.be/lKBgGIH7EnI?t=266
        private const val LAY_DISTANCE = 3
        private const val SPAWN_TICKS = 10
        private const val SPAWN_LIMIT = 4
        private const val STEP_CHANCE = 50 // She stands still for most of the fight, how often she moves is a guess
        private const val ROAM = 2
        private val TRAPDOOR = Tile(29, 30)

        fun spawn(wave: PenanceWave): List<NPC> = wave.queen?.get<List<NPC>>("queen_spawn") ?: emptyList()

        /**
         * Everything else is dead, so she is on her way
         */
        fun cleared(wave: PenanceWave) {
            wave.queenDue = minOf(wave.queenDue, wave.ticks + APPEAR_TICKS)
        }

        fun tick(wave: PenanceWave) {
            if (!wave.queenWave) {
                return
            }
            val queen = wave.queen
            if (queen == null) {
                if (wave.ticks == wave.queenDue) {
                    open(wave)
                } else if (wave.ticks >= wave.queenDue + EMERGE_TICKS) {
                    appear(wave)
                }
                return
            }
            if (queen.dead) {
                return
            }
            val age = queen.inc("penance_age")
            if (age % LAY_TICKS == 0) {
                lay(queen)
            }
            if (age % SPAWN_TICKS == SPAWN_TICKS / 2) {
                spawn(queen, wave)
            }
            provoke(wave)
            if (age % VOLLEY_TICKS == 0) {
                volley(queen, wave)
            } else if (age >= queen["penance_attack_due", FIRST_ATTACK]) {
                attack(queen, wave)
            } else {
                if (random.nextInt(STEP_CHANCE) == 0) {
                    queen.mode = Movement(queen)
                    queen.steps.queueStep(wave.tile(TRAPDOOR).toCuboid(ROAM).random())
                }
                return
            }
            queen["penance_attack_due"] = age + ATTACK_TICKS
        }

        private fun open(wave: PenanceWave) {
            for (x in 27..34) {
                for (y in 28..35) {
                    GameObjects.getLayer(wave.tile(Tile(x, y)), ObjectLayer.GROUND_DECORATION)?.anim("penance_queen_trapdoor_open")
                }
            }
            // "The Horn of Glory is blocked by rubble and cannot be used for the rest of the round"
            // https://runescape.wiki/w/Horn_of_Glory?oldid=3559075
            GameObjects.findOrNull(wave.tile(Tile(49, 20)), "horn_of_glory")?.replace("horn_of_glory_rubble")
            for (player in wave.players) {
                player.jingle("barbarian_assault_penance_queen_appear")
                player.playTrack("pirates_of_penance")
                // https://youtu.be/sUtUvVA_Ugw?t=412
                player.message("The Queen has arrived and you can no longer use the horn of glory!")
            }
            areaSound("penance_queen_trapdoor", wave.tile(TRAPDOOR), radius = 15)
        }

        private fun appear(wave: PenanceWave) {
            val queen = NPCs.add("penance_queen", wave.tile(TRAPDOOR))
            queen["penance_wave"] = wave
            queen["in_multi_combat"] = true
            // "Each egg causes 300-400 life points" with nothing absorbed
            queen["absorb_cannon"] = 0
            queen.anim("penance_queen_appear")
            wave.queen = queen
        }

        /**
         * "It spawns near/under the Queen" https://oldschool.runescape.wiki/w/Yellow_egg, on any side of her
         */
        private fun lay(queen: NPC) {
            val corner = queen.tile.add(-LAY_DISTANCE, -LAY_DISTANCE)
            val tile = corner.toCuboid(queen.size + LAY_DISTANCE * 2, queen.size + LAY_DISTANCE * 2).random(extraFlag = CollisionFlag.OBJECT) ?: return
            FloorItems.add(tile, "yellow_egg")
            areaSound("penance_queen_lay_egg", tile, radius = 10)
        }

        /**
         * "Spawns will spawn every 6 seconds to a maximum of four" https://oldschool.runescape.wiki/w/Queen_spawn
         */
        private fun spawn(queen: NPC, wave: PenanceWave) {
            val alive = spawn(wave).filter { !it.dead && it.index != -1 }
            if (alive.size >= SPAWN_LIMIT) {
                queen["queen_spawn"] = alive
                return
            }
            val tile = Tile(queen.tile.x - 1, queen.tile.y - 1, queen.tile.level).toCuboid(queen.size + 2, queen.size + 2).random() ?: return
            val npc = NPCs.add("queen_spawn", tile)
            npc["in_multi_combat"] = true
            areaSound("queen_spawn_appear", tile)
            queen["queen_spawn"] = alive + npc
        }

        private fun provoke(wave: PenanceWave) {
            for (npc in spawn(wave)) {
                if (npc.dead || npc.index == -1 || npc.attacking) {
                    continue
                }
                Combat.combat(npc, nearest(npc, wave) ?: return)
            }
        }

        private fun nearest(npc: NPC, wave: PenanceWave): Player? = wave.players
            .filter { wave.alive(it) }
            .minByOrNull { it.tile.distanceTo(npc.tile, npc.size, npc.size) }

        private fun near(queen: NPC, player: Player) = player.tile.distanceTo(queen.tile, queen.size, queen.size) <= 1

        /**
         * Claws at anyone next to her, otherwise goes for whoever is closest and now and then everybody
         */
        private fun attack(queen: NPC, wave: PenanceWave) {
            val near = wave.players.filter { wave.alive(it) && near(queen, it) }.randomOrNull(random)
            if (near != null) {
                queen.face(near)
                queen.anim("penance_queen_attack")
                areaSound("penance_queen_attack", queen.tile, radius = 10)
                queen.hit(near, offensiveType = "crush")
                return
            }
            if (random.nextInt(VOLLEY_CHANCE) == 0) {
                volley(queen, wave)
                return
            }
            shoot(queen, listOf(nearest(queen, wave) ?: return))
        }

        /**
         * "Simultaneously strikes all players fighting her" https://oldschool.runescape.wiki/w/Penance_Queen
         */
        private fun volley(queen: NPC, wave: PenanceWave) = shoot(queen, wave.players.filter { wave.alive(it) })

        private fun shoot(queen: NPC, targets: List<Player>) {
            queen.face(targets.firstOrNull() ?: return)
            queen.anim("penance_queen_attack_range")
            queen.gfx("penance_queen_attack_range")
            areaSound("penance_queen_range", queen.tile, radius = 15)
            for (player in targets) {
                val time = queen.shoot("penance_queen_travel", player)
                queen.hit(player, offensiveType = "range", delay = time)
                player.gfx("penance_queen_impact", delay = time)
            }
        }
    }
}
