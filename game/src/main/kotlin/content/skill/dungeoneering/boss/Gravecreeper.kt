package content.skill.dungeoneering.boss

import content.entity.combat.attackers
import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Gravecreeper
 */
class Gravecreeper : Script {
    init {
        npcSpawn("rand_oclt_zombie_#,rand_oclt_zombie_##") {
            tickPuddles()
        }

        npcCombatPrepare("rand_oclt_zombie_#,rand_oclt_zombie_##") { !hasClock("gravecreeper_digging") }

        npcCondition("gravecreeper_can_burn") { !hasClock("gravecreeper_burn") }

        npcAttack("gravecreeper", "burn") { _ ->
            burn()
        }

        npcLevelChanged(Skill.Constitution, "rand_oclt_zombie_#,rand_oclt_zombie_##") { _, from, to ->
            if (hasClock("gravecreeper_digging")) {
                // Hits which were already on their way have no effect
                if (to < from) {
                    levels.set(Skill.Constitution, from)
                }
                return@npcLevelChanged
            }
            val stage = get("gravecreeper_stage", 0)
            if (dead || to <= 0 || stage >= STAGES || to > threshold(this, stage)) {
                return@npcLevelChanged
            }
            val next = (stage until STAGES).last { to <= threshold(this, it) }
            set("gravecreeper_stage", next + 1)
            bury(next)
        }

        // Always buries itself at 1 health before it can be killed
        npcCanDie("rand_oclt_zombie_#,rand_oclt_zombie_##") {
            if (!hasClock("gravecreeper_digging") && get("gravecreeper_stage", 0) < STAGES) {
                levels.set(Skill.Constitution, 1)
            }
            !hasClock("gravecreeper_digging") && get("gravecreeper_stage", 0) >= STAGES
        }

        objectOperate("Cleanse", "tomb_11,tomb_13,tomb_15,tomb_17,tomb_19,tomb_21,tomb_23") { (target) ->
            cleanse(target)
        }

        npcDeath("rand_oclt_zombie_#,rand_oclt_zombie_##") {
            clear("gravecreeper_puddles")
            for (index in TOMBS.indices) {
                restore(this, index)
            }
        }
    }

    /**
     * Digs under a tomb, leaving several others glowing
     */
    private fun NPC.bury(stage: Int) {
        say(listOf("Buuuuury...", "Diiiiig...", "Braaaaains...")[stage])
        start("gravecreeper_digging", RISE_TICKS + 8)
        start("movement_delay", RISE_TICKS + 4)
        mode = PauseMode
        steps.clear()
        for (attacker in attackers) {
            attacker.mode = EmptyMode
        }
        queue("gravecreeper_dig", 2) {
            tele(plinths(this).random(random), clearMode = false)
            anim("gravecreeper_dig")
            areaGfx("gravecreeper_dig", tile)
            // Two tombs the first two times, three the last
            for (index in TOMBS.indices.shuffled(random).take(if (stage == STAGES - 1) 3 else 2)) {
                ignite(this, index)
            }
        }
        queue("gravecreeper_hide", 4) {
            hide = true
        }
        queue("gravecreeper_rise", RISE_TICKS) {
            rise()
        }
    }

    private fun NPC.rise() {
        tele(plinths(this).random(random), clearMode = false)
        hide = false
        mode = PauseMode
        anim("gravecreeper_rise")
        gfx("gravecreeper_splash")
        queue("gravecreeper_scream", 2) {
            scream()
        }
    }

    /**
     * All the tombs which haven't been cleansed explode
     */
    private fun NPC.scream() {
        anim("gravecreeper_scream")
        gfx("gravecreeper_scream")
        for (index in TOMBS.indices) {
            explode(this, index)
        }
        queue("gravecreeper_injure", 2) {
            for (player in dungeonRoomPlayers()) {
                injure(player)
                player.levels.drain(Skill.Defence, multiplier = 0.25) // Guess
                player.levels.drain(Skill.Prayer, 5) // Guess
            }
            stop("gravecreeper_digging")
            mode = EmptyMode
            val player = dungeonRoomPlayers().randomOrNull(random) ?: return@queue
            interactPlayer(player, "Attack")
        }
    }

    private fun tombTile(boss: NPC, index: Int): Tile = boss.dungeonRoomTile(TOMBS[index][0], TOMBS[index][1])

    private fun plinthTile(boss: NPC, index: Int): Tile = boss.dungeonRoomTile(TOMBS[index][2], TOMBS[index][3])

    private fun plinths(boss: NPC) = TOMBS.indices.map { plinthTile(boss, it) }

    private fun tomb(tile: Tile, burnt: Boolean): GameObject? {
        for (id in 10..22 step 2) {
            return GameObjects.findOrNull(tile, "tomb_${if (burnt) id + 1 else id}") ?: continue
        }
        return null
    }

    private fun plinth(tile: Tile, burnt: Boolean): GameObject? {
        for (id in 1..3) {
            return GameObjects.findOrNull(tile, "gravecreeper_plinth_$id${if (burnt) "_burnt" else ""}") ?: continue
        }
        return null
    }

    private fun ignite(boss: NPC, index: Int) {
        val tile = tombTile(boss, index)
        val tomb = tomb(tile, burnt = false) ?: return
        val burnt = tomb.replace("tomb_${tomb.id.removePrefix("tomb_").toInt() + 1}")
        // Animating on the same tick would play on the old object
        boss.queue("gravecreeper_glow_$index", 1) {
            burnt.anim("gravecreeper_tomb_glow")
        }
        areaGfx("gravecreeper_dig", tile)
        val plinth = plinth(plinthTile(boss, index), burnt = false) ?: return
        plinth.replace("${plinth.id}_burnt")
    }

    private fun restore(boss: NPC, index: Int) {
        val tomb = tomb(tombTile(boss, index), burnt = true)
        tomb?.replace("tomb_${tomb.id.removePrefix("tomb_").toInt() - 1}")
        val plinth = plinth(plinthTile(boss, index), burnt = true) ?: return
        plinth.replace(plinth.id.removeSuffix("_burnt"))
    }

    private fun explode(boss: NPC, index: Int) {
        val tile = tombTile(boss, index)
        val tomb = tomb(tile, burnt = true) ?: return
        tomb.replace("tomb_${tomb.id.removePrefix("tomb_").toInt() - 1}")
        areaGfx("gravecreeper_tomb_explode", tile)
        // The plinth stays covered in liquid for the rest of the fight
        boss.getOrPut("gravecreeper_puddles") { mutableListOf<Tile>() }.add(plinthTile(boss, index))
        val area = boss.dungeonRoomBounds()
        val targets = area.toList()
            .map { Tile(it.x, it.y, boss.tile.level) }
            .filter { it.distanceTo(tile) in 1..4 && !it.solid() }
            .shuffled(random)
            .take(4)
        for (target in targets) {
            val flight = random.nextInt(36..180)
            tile.shoot("gravecreeper_blob", target, delay = 25, flightTime = flight)
            boss.queue("gravecreeper_blob", (25 + flight) / 30) {
                splash(this, target)
            }
        }
    }

    private fun splash(boss: NPC, tile: Tile) {
        areaGfx("gravecreeper_splash", tile)
        val splashes = Direction.cardinal.map { tile.add(it) }.filter { !it.solid() }.shuffled(random).take(random.nextInt(1..3))
        for (splash in splashes) {
            tile.shoot("gravecreeper_blob", splash, delay = 0, flightTime = 20, curve = 38)
            areaGfx("gravecreeper_splash", splash, delay = 20)
        }
        for (player in boss.dungeonRoomPlayers()) {
            if (player.tile == tile || player.tile in splashes) {
                player.damage(random.nextInt(0..Damage.npcMaximum(boss, "range", 0) / 4), source = boss) // Guess
            }
        }
    }

    /**
     * Surrounds itself with liquid which stops the protection prayers of anyone nearby
     */
    private fun NPC.burn() {
        start("gravecreeper_burn", 20) // Guess
        set("gravecreeper_burn_tile", tile)
        set("gravecreeper_burn_splashes", 4)
        for (player in dungeonRoomPlayers()) {
            if (player.tile.distanceTo(tile) <= 1) {
                injure(player)
            }
        }
    }

    private fun injure(player: Player) {
        player.message("You've been injured and can't use protection prayers!")
        // Disables protection prayers for a few seconds
        player.softTimers.start("sever")
    }

    private fun NPC.tickPuddles() {
        queue("gravecreeper_puddles", 2) {
            if (dead) {
                return@queue
            }
            val puddles = get<List<Tile>>("gravecreeper_puddles")?.toMutableList() ?: mutableListOf()
            val splashes = get("gravecreeper_burn_splashes", 0)
            if (splashes > 0) {
                set("gravecreeper_burn_splashes", splashes - 1)
                puddles.add(get("gravecreeper_burn_tile", tile))
            }
            for (puddle in puddles) {
                areaGfx("gravecreeper_puddle", puddle)
            }
            for (player in dungeonRoomPlayers()) {
                if (puddles.none { player.tile.distanceTo(it) <= 1 }) {
                    continue
                }
                val max = Damage.npcMaximum(this, "range", 0)
                player.damage(random.nextInt(max / 4..max / 2), source = this) // Guess
                player.levels.drain(Skill.Prayer, 2) // Guess
            }
            tickPuddles()
        }
    }

    private fun Player.cleanse(target: GameObject) {
        val boss = gravecreeper() ?: return
        val index = TOMBS.indices.firstOrNull { tombTile(boss, it) == target.tile } ?: return
        anim("altar_pray") // Guess
        message("Blessing the grave costs you prayer points, but the evil retreats.")
        if (levels.get(Skill.Prayer) > 0) {
            levels.drain(Skill.Prayer, 5) // Guess
        } else {
            damage(100) // Guess
        }
        areaGfx("power_of_light_impact", plinthTile(boss, index))
        restore(boss, index)
    }

    private fun Player.gravecreeper(): NPC? {
        for (zone in dungeonRoomBounds().toZones(tile.level)) {
            return NPCs.at(zone).firstOrNull { it.def["combat_def", ""] == "gravecreeper" && !it.dead } ?: continue
        }
        return null
    }

    private fun Tile.solid() = Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

    companion object {
        private const val STAGES = 3
        private const val RISE_TICKS = 10

        /**
         * Each tomb and the stone in front of it: tomb x, tomb y, plinth x, plinth y
         */
        private val TOMBS = listOf(
            intArrayOf(2, 9, 3, 9),
            intArrayOf(2, 13, 3, 12),
            intArrayOf(7, 7, 6, 6),
            intArrayOf(13, 13, 12, 12),
            intArrayOf(2, 6, 3, 6),
            intArrayOf(6, 2, 6, 3),
            intArrayOf(9, 13, 9, 12),
            intArrayOf(7, 8, 6, 9),
            intArrayOf(8, 7, 9, 6),
            intArrayOf(13, 2, 12, 3),
            intArrayOf(13, 9, 12, 9),
            intArrayOf(6, 13, 6, 12),
            intArrayOf(9, 2, 9, 3),
            intArrayOf(13, 6, 12, 6),
            intArrayOf(2, 2, 3, 3),
            intArrayOf(8, 8, 9, 9),
        )

        /**
         * The boss can't be taken past the health it next buries itself at, or be hurt while it's underground
         */
        fun damage(boss: NPC, damage: Int): Int {
            if (damage <= 0) {
                return damage
            }
            if (boss.hasClock("gravecreeper_digging")) {
                return 0
            }
            val stage = boss["gravecreeper_stage", 0]
            if (stage >= STAGES) {
                return damage
            }
            return damage.coerceAtMost((boss.levels.get(Skill.Constitution) - threshold(boss, stage)).coerceAtLeast(0))
        }

        /**
         * Recorded at 66%, 33% and 1 health
         */
        private fun threshold(boss: NPC, stage: Int): Int {
            val max = boss.levels.getMax(Skill.Constitution)
            return when (stage) {
                0 -> max * 66 / 100
                1 -> max * 33 / 100
                else -> 1
            }
        }
    }
}
