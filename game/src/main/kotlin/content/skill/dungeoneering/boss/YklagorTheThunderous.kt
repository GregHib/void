package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs
import kotlin.math.sign
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Yk%27Lagor_the_Thunderous
 */
class YklagorTheThunderous : Script {
    init {
        // Digits so that the mages (rand_oclt_demon_mage_*) aren't matched
        npcSpawn("rand_oclt_demon_#,rand_oclt_demon_1#") {
            // Stays in the centre of the room for the whole fight
            start("movement_delay", Int.MAX_VALUE)
            spawnMages()
            channel()
        }

        canAttack("rand_oclt_demon_#,rand_oclt_demon_1#") { target ->
            val free = target["yklagor_free", false]
            if (!free) {
                message("Yk'Lagor is currently impervious to attacks!")
            }
            free
        }

        npcDeath("rand_oclt_demon_#,rand_oclt_demon_1#") {
            // TODO death gfx, the recorded one (3785) isn't in the cache
            for (mage in mages()) {
                NPCs.remove(mage)
            }
        }

        npcSpawn("rand_oclt_demon_mage_*") {
            start("movement_delay", Int.MAX_VALUE)
        }

        npcDeath("rand_oclt_demon_mage_*") {
            it.dropItems = false
            it.respawn = false
            if (mages().isEmpty()) {
                boss()?.release()
            }
        }

        npcCondition("yklagor_melee") { ready() }

        npcCondition("yklagor_magic") {
            val players = dungeonRoomPlayers()
            ready() && !hasClock("yklagor_magic_delay") && players.none { adjacent(it) } && (players.isEmpty() || players.any { !hidden(it) })
        }

        npcAttack("yklagor_the_thunderous", "magic", handler = ::fire)
    }

    private fun NPC.ready() = get("yklagor_free", false) && !hasClock("yklagor_casting")

    private fun NPC.adjacent(player: Player) = player.tile.distanceTo(tile, size, size) <= 1

    private fun NPC.spawnMages() {
        val positions = listOf(7 to 4, 3 to 8, 4 to 11, 7 to 12, 10 to 5, 10 to 11, 11 to 8, 4 to 5)
        val centre = tile.add(size / 2, size / 2)
        for ((index, position) in positions.shuffled(random).withIndex()) {
            val mage = NPCs.add("rand_oclt_demon_mage_${index + 1}", dungeonRoomTile(position.first, position.second))
            mage.face(centre)
            mage["in_multi_combat"] = true
        }
    }

    private fun NPC.mages(): List<NPC> = dungeonRoomBounds().toZones(tile.level)
        .flatMap { zone -> NPCs.at(zone) }
        .filter { it.id.startsWith("rand_oclt_demon_mage_") && !it.dead }

    private fun NPC.boss(): NPC? = dungeonRoomBounds().toZones(tile.level)
        .flatMap { zone -> NPCs.at(zone) }
        .firstOrNull { it.id.startsWith("rand_oclt_demon_") && !it.id.startsWith("rand_oclt_demon_mage_") && !it.dead }

    /**
     * The mages drain the demons power to keep him bound
     */
    private fun NPC.channel() {
        queue("yklagor_channel", 5) {
            val mages = mages()
            if (dead || mages.isEmpty()) {
                return@queue
            }
            for (mage in mages) {
                val distance = mage.tile.distanceTo(tile, size, size)
                shoot("water_bolt_impact", mage, delay = 55, flightTime = 11 + 10 * distance, height = 35, endHeight = 26, curve = 3)
                mage.anim("make_tablet")
            }
            val pulse = inc("yklagor_pulse")
            if (pulse % 4 == 0) {
                mages.random(random).say(
                    listOf(
                        "Mah zodas'bakh me'ah.",
                        "Your soul belongs to us!",
                        "So much power!",
                        "Vestri vita est nostri.",
                        "You do not belong here.",
                        "There is no escape!",
                        "You've outlived your use!",
                        "We will break you!",
                    ).random(random),
                )
            } else if (random.nextInt(8) == 0) { // Guess
                say("RELEASE ME!")
            }
            channel()
        }
    }

    private fun NPC.release() {
        // TODO bound and breaking free anims and gfx, the recorded ones (19564, 19565, 3797, 3798) aren't in the cache
        say("My turn!")
        queue("yklagor_release", 11) {
            say("You dare steal my power?")
            anim("yklagor_magic")
            set("yklagor_free", true)
            pullShout(6)
        }
    }

    private fun NPC.pullShout(delay: Int) {
        queue("yklagor_pull_shout", delay) {
            if (dead) {
                return@queue
            }
            say("Come closer!")
            start("yklagor_casting", 8)
            queue("yklagor_pull", 5) {
                pull()
                slamShout(25) // Guess
            }
        }
    }

    private fun NPC.pull() {
        if (dead) {
            return
        }
        anim("yklagor_death_grip")
        for (player in dungeonRoomPlayers()) {
            if (hidden(player)) {
                continue
            }
            player.message("Yk'Lagor sees you and pulls you closer, energising him.")
            player.anim("yklagor_death_grip_player")
            player.gfx("yklagor_death_grip_player")
            player.exactMove(beside(player.tile), 30)
            player.start("movement_delay", 4) // Guess
            player.message("You're stunned.")
            player.levels.set(Skill.Prayer, 0)
            player.message("You've been injured and can't use protection prayers!")
            // Heals 15% for each player
            directHit(levels.getMax(Skill.Constitution) * 15 / 100, "healed")
        }
    }

    /**
     * The closest tile to [from] which can be attacked from with melee
     */
    private fun NPC.beside(from: Tile): Tile {
        val x = from.x.coerceIn(tile.x - 1, tile.x + size)
        var y = from.y.coerceIn(tile.y - 1, tile.y + size)
        if ((x < tile.x || x >= tile.x + size) && (y < tile.y || y >= tile.y + size)) {
            y = y.coerceIn(tile.y, tile.y + size - 1)
        }
        return Tile(x, y, from.level)
    }

    private fun NPC.slamShout(delay: Int) {
        queue("yklagor_slam_shout", delay) {
            if (dead) {
                return@queue
            }
            say("This is...")
            start("yklagor_casting", 8)
            queue("yklagor_slam_charge", 1) {
                say("This is...")
                anim("yklagor_dark_eruption", delay = 50)
            }
            queue("yklagor_slam", 5) {
                say("TRUE POWER!")
                cracks()
            }
            queue("yklagor_slam_land", 6) {
                slam()
                pullShout(25) // Guess
            }
        }
    }

    private fun NPC.cracks() {
        for ((x, y) in listOf(5 to 6, 7 to 5, 5 to 10, 4 to 8, 7 to 11, 9 to 6, 9 to 10, 10 to 8)) {
            areaGfx("bork_minion_aid", dungeonRoomTile(x, y), height = 5)
        }
        for ((x, y) in listOf(3 to 4, 7 to 2, 3 to 12, 1 to 8, 7 to 14, 11 to 4, 11 to 12, 13 to 8)) {
            areaGfx("bork_minion_aid", dungeonRoomTile(x, y), delay = 10, height = 5)
        }
    }

    private fun NPC.slam() {
        if (dead) {
            return
        }
        val max = Damage.npcMaximum(this, "crush", 0)
        for (player in dungeonRoomPlayers()) {
            if (!hidden(player)) {
                player.damage(random.nextInt(max * 3..max * 4), source = this) // Guess
            }
        }
    }

    /**
     * Whether the player is on the far side of one of the four pillars
     */
    private fun NPC.hidden(player: Player): Boolean {
        val centre = tile.add(size / 2, size / 2)
        return listOf(2 to 6, 2 to 9, 13 to 6, 13 to 9).any { (x, y) ->
            val pillar = dungeonRoomTile(x, y)
            val dx = pillar.x - centre.x
            val dy = pillar.y - centre.y
            if (abs(dx) > abs(dy)) {
                (player.tile.x - pillar.x) * dx.sign > 0 && abs(player.tile.y - pillar.y) <= 1
            } else {
                (player.tile.y - pillar.y) * dy.sign > 0 && abs(player.tile.x - pillar.x) <= 1
            }
        }
    }

    /**
     * Fire hits everyone in the room if anyone is in sight, draining prayer and ignoring protection prayers
     */
    private fun fire(boss: NPC, target: Character) {
        if (!boss.hasClock("yklagor_magic_delay")) {
            boss.start("yklagor_magic_delay", 6)
            if (random.nextInt(5) == 0) { // Guess
                boss.say("Fear my wrath!")
            }
        }
        target.damage(random.nextInt(0..Damage.npcMaximum(boss, "magic", 0)), delay = 3, source = boss)
        if (target is Player) {
            target.levels.drain(Skill.Prayer, multiplier = 0.05) // Guess
        }
    }
}
