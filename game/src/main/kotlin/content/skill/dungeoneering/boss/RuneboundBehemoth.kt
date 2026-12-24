package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.Hit
import content.entity.combat.hit.damage
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.prayer.protectMagic
import content.skill.prayer.protectRange
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Runebound_behemoth
 */
class RuneboundBehemoth : Script {
    init {
        npcCombatPrepare("rand_oclt_runed_behemoth_*") {
            if (!contains("runebound_behemoth_engaged")) {
                set("runebound_behemoth_engaged", true)
                start("runebound_behemoth_orbs_cooldown", 40) // Guess
            }
            for (player in dungeonRoomPlayers()) {
                player.softTimers.startIfAbsent("runebound_behemoth_trample")
            }
            true
        }

        npcCondition("runebound_behemoth_no_protect_range") { target -> !target.protectRange() }

        npcCondition("runebound_behemoth_no_protect_magic") { target -> !target.protectMagic() }

        // The special can only be used while all of the crystals are active
        npcCondition("runebound_behemoth_orbs_ready") {
            !hasClock("runebound_behemoth_orbs_cooldown") && transformId.contains("me1ma1ra1")
        }

        npcAttack("runebound_behemoth", "orbs") {
            orbs()
        }

        objectOperate("Deactivate", "runebound_*_crystal") { (target) ->
            val style = target.id.removePrefix("runebound_").removeSuffix("_crystal")
            // TODO sound
            target.replace("${target.id}_inactive", ticks = CRYSTAL_TICKS)
            val boss = behemoth() ?: return@objectOperate
            boss.disableProtection(style)
        }

        timerStart("runebound_behemoth_trample") { 1 }

        timerTick("runebound_behemoth_trample", ::trample)

        timerStop("runebound_behemoth_trample") {
            clear("runebound_behemoth_under")
        }
    }

    private fun NPC.disableProtection(style: String) {
        // Crystals used during the special have no effect
        if (hasClock("runebound_behemoth_casting")) {
            return
        }
        val flag = when (style) {
            "melee" -> "me"
            "magic" -> "ma"
            else -> "ra"
        }
        transform(transformId.replace("${flag}1", "${flag}0"))
        queue("runebound_behemoth_protect_$style", PROTECTION_TICKS) {
            if (!dead) {
                transform(transformId.replace("${flag}0", "${flag}1"))
            }
        }
    }

    /**
     * Charges up then throws a number of orbs which all land at once
     */
    private fun NPC.orbs() {
        start("runebound_behemoth_orbs_cooldown", 28)
        start("runebound_behemoth_casting", 6)
        start("movement_delay", 6)
        transform(transformId.replace("me0", "me1").replace("ma0", "ma1").replace("ra0", "ra1"))
        queue("runebound_behemoth_orbs_shout", 1) {
            say("Raaaaaaaaaaaaaawwwwwwwwr!")
            anim("runebound_behemoth_orbs_hold")
            gfx("runebound_behemoth_orbs_hold")
        }
        queue("runebound_behemoth_orbs_throw", 2) {
            anim("runebound_behemoth_orbs_hold")
            gfx("runebound_behemoth_orbs_hold")
            val tiles = orbTiles()
            for (tile in tiles) {
                shoot("runebound_behemoth_orb_travel", tile, delay = 30, flightTime = 90, height = 100, endHeight = 0, curve = 0)
            }
            queue("runebound_behemoth_orbs_land", 4) {
                land(tiles)
            }
        }
        queue("runebound_behemoth_orbs_end", 3) {
            anim("runebound_behemoth_orbs_end")
            gfx("runebound_behemoth_orbs_end")
        }
    }

    /**
     * Recorded orbs all landed within two tiles of the player
     */
    private fun NPC.orbTiles(): Set<Tile> {
        val room = dungeonRoomBounds()
        val players = dungeonRoomPlayers().shuffled(random)
        val choices = players.map { player ->
            player.tile.toCuboid(2).toList().filter { it in room && !under(it) && !it.solid() }.shuffled(random)
        }
        val tiles = mutableSetOf<Tile>()
        for (i in 0 until 25) {
            for (choice in choices) {
                if (tiles.size < ORBS) {
                    tiles.add(choice.getOrNull(i) ?: continue)
                }
            }
        }
        return tiles
    }

    private fun NPC.land(tiles: Set<Tile>) {
        val max = Damage.npcMaximum(this, "magic", 0)
        for (tile in tiles) {
            areaGfx("bulwark_beast_magic_impact", tile)
        }
        // TODO sound
        for (player in dungeonRoomPlayers()) {
            for (tile in tiles) {
                if (player.tile.distanceTo(tile) <= 2) { // Guess
                    // Typeless so protection prayers don't help
                    player.damage(random.nextInt(max / 2..max), source = this) // Guess
                }
            }
        }
    }

    /**
     * Players who stand underneath for too long are thrown out
     */
    private fun trample(player: Player): Int {
        val boss = player.behemoth()
        if (player.dead || boss == null) {
            return Timer.CANCEL
        }
        if (!boss.under(player.tile)) {
            player.clear("runebound_behemoth_under")
            return Timer.CONTINUE
        }
        if (player.inc("runebound_behemoth_under") < 2) {
            return Timer.CONTINUE
        }
        player.clear("runebound_behemoth_under")
        boss.anim("runebound_behemoth_trample")
        player.message("The beast tramples you.")
        player.damage(random.nextInt(0..Damage.npcMaximum(boss, "crush", 0)), source = boss) // Guess
        val exit = player.dungeonRoomBounds().toList()
            .filter { !boss.under(it) && !it.solid() }
            .minByOrNull { it.distanceTo(player.tile) } ?: return Timer.CONTINUE
        player.anim("behemoth_trample_thrown")
        player.exactMove(exit, delay = 40, direction = player.tile.delta(exit).toDirection())
        return Timer.CONTINUE
    }

    private fun NPC.under(tile: Tile) = tile in this.tile.toCuboid(size, size)

    private fun Player.behemoth(): NPC? {
        for (zone in dungeonRoomBounds().toZones(tile.level)) {
            return NPCs.at(zone).firstOrNull { it.id.startsWith("rand_oclt_runed_behemoth_") && !it.dead } ?: continue
        }
        return null
    }

    private fun Tile.solid() = Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

    companion object {
        private const val PROTECTION_TICKS = 20
        private const val CRYSTAL_TICKS = 39
        private const val ORBS = 5

        /**
         * Each active protection prayer completely blocks its combat style
         */
        fun damage(behemoth: NPC, damage: Int, type: String): Int {
            if (damage <= 0) {
                return damage
            }
            val id = behemoth.transformId
            val blocked = when {
                Hit.meleeType(type) -> id.contains("me1")
                type == "range" -> id.contains("ra1")
                type == "magic" -> id.contains("ma1")
                else -> false
            }
            return if (blocked) 0 else damage
        }
    }
}
