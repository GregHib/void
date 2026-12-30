package content.minigame.champions_challenge

import content.entity.combat.Combat
import content.quest.instanceOffset
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.praying
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The gnome champion of champions, fought in a cage. He slips out of it to attack from behind the bars along with
 * illusions of himself, until the real one is hurt.
 * https://youtu.be/6NzA5xHZ01s?t=120
 * https://runescape.wiki/w/Glophren?oldid=3831685
 */
class Glophren : Script {

    init {
        npcSpawn("glophren") {
            queueVanish(this)
        }

        // Every illusion looks as hurt as he is
        npcSpawn("glophren_illusion") {
            val glophren = NPCs.at(tile.regionLevel).firstOrNull { it.id == "glophren" && it.owner == owner } ?: return@npcSpawn
            levels.set(Skill.Constitution, glophren.levels.get(Skill.Constitution))
        }

        npcCombatDamage("glophren") { (_, _, damage) ->
            val player = owner ?: return@npcCombatDamage
            if (damage > 0 && get("vanished", false)) {
                reappear(this, player)
            }
        }

        npcCombatAttack("glophren") { (target) ->
            if (target !is Player || random.nextInt(PRAYER_CHANCE) != 0) {
                return@npcCombatAttack
            }
            if (target.praying("protect_from_magic") || target.praying("deflect_magic")) {
                target.clear(target.getActivePrayerVarKey())
                target[PrayerConfigs.USING_QUICK_PRAYERS] = false
                target.message("Glophren throws something at your feet! You lose concentration and stop praying.")
            }
        }
    }

    /**
     * Queued as an npc only has one timer, which poison would take
     */
    private fun queueVanish(npc: NPC) {
        npc.queue("glophren_vanish", VANISH_TICKS) {
            val player = owner ?: return@queue
            if (!get("vanished", false) && !dead) {
                vanish(this, player)
            }
            queueVanish(this)
        }
    }

    private fun vanish(npc: NPC, player: Player) {
        val offset = player.instanceOffset()
        val tiles = hidingTiles.map { it.add(offset) }.shuffled(random)
        npc["vanished"] = true
        npc.tele(tiles.first())
        npc.start("movement_delay", -1)
        Combat.combat(npc, player)
        for (tile in tiles.drop(1)) {
            val illusion = NPCs.add("glophren_illusion", tile, ticks = -1, owner = player)
            illusion["in_multi_combat"] = true
            illusion.start("movement_delay", -1)
            Combat.combat(illusion, player)
        }
    }

    private fun reappear(npc: NPC, player: Player) {
        npc.say("Eurgh!")
        npc["vanished"] = false
        npc.stop("movement_delay")
        removeIllusions(player)
        npc.tele(centre.add(player.instanceOffset()))
        Combat.combat(npc, player)
    }

    companion object {
        private const val VANISH_TICKS = 40
        private const val PRAYER_CHANCE = 10 // TODO roughly fits the messages in the video above

        private val centre = Tile(3169, 9766)

        // Behind the middle of each side, and either side of the way in
        private val hidingTiles = listOf(Tile(3169, 9770), Tile(3169, 9762), Tile(3164, 9766), Tile(3174, 9768), Tile(3174, 9764))

        // Counted from the bars in https://youtu.be/prr_7XWge3w?t=364, there are four to a tile
        private val cageX = 3165..3172
        private val cageY = 9763..9769
        private val passage = 3173..3181
        private const val PASSAGE_Y = 9766

        fun start(player: Player, glophren: NPC) {
            player["in_multi_combat"] = true
            glophren["in_multi_combat"] = true
            raiseCage(player)
        }

        fun removeIllusions(player: Player) {
            for (npc in NPCs.at(player.tile.regionLevel).filter { it.id == "glophren_illusion" && it.owner == player }) {
                NPCs.remove(npc)
            }
        }

        private fun raiseCage(player: Player) {
            val offset = player.instanceOffset()
            if (GameObjects.findOrNull(Tile(passage.last, PASSAGE_Y + 1).add(offset), "champions_cage") != null) {
                return
            }
            for (x in cageX) {
                cage(Tile(x, cageY.last + 1).add(offset), Direction.SOUTH)
                cage(Tile(x, cageY.first - 1).add(offset), Direction.NORTH)
            }
            for (y in cageY) {
                cage(Tile(cageX.first - 1, y).add(offset), Direction.EAST)
                if (y != PASSAGE_Y) {
                    cage(Tile(cageX.last, y).add(offset), Direction.EAST)
                }
            }
            for (x in passage) {
                cage(Tile(x, PASSAGE_Y + 1).add(offset), Direction.SOUTH)
                cage(Tile(x, PASSAGE_Y - 1).add(offset), Direction.NORTH)
            }
        }

        /**
         * Bars along the [side] of [tile]
         */
        private fun cage(tile: Tile, side: Direction) {
            val rotation = when (side) {
                Direction.NORTH -> 1
                Direction.EAST -> 2
                else -> 3
            }
            GameObjects.add("champions_cage", tile, ObjectShape.WALL_STRAIGHT, rotation).anim("champions_cage_raise")
        }
    }
}
