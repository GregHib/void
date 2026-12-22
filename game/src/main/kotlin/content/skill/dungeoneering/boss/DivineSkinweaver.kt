package content.skill.dungeoneering.boss

import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.skill.dungeoneering.DungeonDeaths.Companion.completeBossRoom
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * https://runescape.wiki/w/Divine_skinweaver
 * She isn't fought: skeletons are killed to weaken the tunnels they come from, which can then be blocked
 */
class DivineSkinweaver : Script {
    init {
        npcSpawn("divine_skinweaver_dungeoneering") {
            softTimers.start("divine_skinweaver")
        }

        npcTimerStart("divine_skinweaver") { CYCLE }

        npcTimerTick("divine_skinweaver") {
            cycle()
            Timer.CONTINUE
        }

        npcDeath("rand_skeleton_*") {
            skinweaver()?.inc("skinweaver_kills")
        }

        objectOperate("Block", "skinweaver_tunnel_1,skinweaver_tunnel_2,skinweaver_tunnel_3") { (target) ->
            block(target)
        }

        npcOperate("Talk-To", "divine_skinweaver_dungeoneering") { (skinweaver) ->
            talk(skinweaver)
        }
    }

    private fun NPC.cycle() {
        val players = dungeonRoomPlayers()
        if (players.isEmpty()) {
            return
        }
        for (player in players) {
            heal(player)
        }
        // The first skeleton appears a cycle after the players arrive
        if (inc("skinweaver_cycle") == 1 || get("skinweaver_sealed", false)) {
            return
        }
        weaken(players)
        spawn(players)
    }

    private fun NPC.heal(player: Player) {
        val maximum = player.levels.getMax(Skill.Constitution)
        if (player.tile.distanceTo(tile) !in 1..HEAL_RANGE || player.levels.get(Skill.Constitution) >= maximum) {
            player.clear("skinweaver_heal_streak")
            return
        }
        // Heals grew by 1/15th of maximum health each consecutive time: 800, 1600, 2400
        val streak = player.inc("skinweaver_heal_streak")
        anim("skinweaver_heal")
        gfx("skinweaver_heal_cast")
        areaGfx("skinweaver_heal", player.tile, delay = 60)
        player.directHit(this, maximum * streak / 15, "healed")
    }

    private fun NPC.weaken(players: List<Player>) {
        if (!get("skinweaver_weakened", false)) {
            // https://runescape.wiki/w/Divine_skinweaver
            if (get("skinweaver_kills", 0) < KILLS_PER_TUNNEL) {
                return
            }
            set("skinweaver_weakened", true)
        }
        val line = listOf(
            "Can you sense that? The tunnel has weakened.",
            "Churra! Bring down the tunnel while you can.",
            "Ride the wind and smite the tunnel, brah!",
            "We have little time. Tear down their tunnels!",
            "The tunnel will soon collapse. Bring it down!",
        ).random(random)
        speak(players, line)
        for ((x, y, _, _, type) in tunnels) {
            val tile = dungeonRoomTile(x, y)
            if (GameObjects.findOrNull(tile, "skinweaver_tunnel_$type") != null) {
                areaGfx("falling_rocks", tile)
            }
        }
    }

    private fun NPC.spawn(players: List<Player>) {
        // Five were alive at most with one player, the increase for parties is a Guess
        if (skeletons().size >= MAX_SKELETONS + players.size - 1) {
            return
        }
        val open = openTunnels()
        if (open.isEmpty()) {
            return
        }
        val (_, _, x, y) = open.random(random)
        val skeleton = NPCs.add(skeleton(players.sumOf { it.combatLevel } / players.size), dungeonRoomTile(x, y))
        skeleton["in_multi_combat"] = true
        // TODO spawn animation, the recorded one isn't in this revision
        skeleton.interactPlayer(players.random(random), "Attack")
    }

    /**
     * One of the three strongest of a random style which isn't above the party's [average] combat level
     */
    private fun skeleton(average: Int): String {
        val ids = when (random.nextInt(3)) {
            0 -> (1..10).map { "rand_skeleton_melee_lvl${it}_1" }
            1 -> (1..12).map { "rand_skeleton_ranged_$it" }
            else -> (1..12).map { "rand_skeleton_mage_$it" }
        }
        // Guess
        return ids.filter { NPCDefinitions.get(it).combat <= average }.takeLast(3).randomOrNull(random) ?: ids.first()
    }

    private fun NPC.openTunnels(): List<IntArray> = tunnels.filter { (x, y, _, _, type) ->
        GameObjects.findOrNull(dungeonRoomTile(x, y), "skinweaver_tunnel_$type") != null
    }

    private fun NPC.skeletons(): List<NPC> = dungeonRoomBounds()
        .toZones(tile.level)
        .flatMap { NPCs.at(it) }
        .filter { it.id.startsWith("rand_skeleton_") && !it.dead }

    private fun Character.skinweaver(): NPC? = dungeonRoomBounds()
        .toZones(tile.level)
        .flatMap { NPCs.at(it) }
        .firstOrNull { it.id == "divine_skinweaver_dungeoneering" }

    private fun Player.block(tunnel: GameObject) {
        val skinweaver = skinweaver() ?: return
        if (!skinweaver["skinweaver_weakened", false]) {
            message("The portal is fully powered and shocks you with a large burst of energy.")
            damage(levels.getMax(Skill.Constitution) / 4)
            return
        }
        skinweaver.clear("skinweaver_weakened")
        skinweaver.clear("skinweaver_kills")
        anim("disarm_locked_door")
        areaGfx("skinweaver_tunnel_collapse", tunnel.tile)
        tunnel.replace("${tunnel.id}_blocked")
        // TODO sounds
        if (skinweaver.openTunnels().isEmpty()) {
            skinweaver["skinweaver_sealed"] = true
        }
    }

    private fun talk(skinweaver: NPC) {
        val players = skinweaver.dungeonRoomPlayers()
        if (!skinweaver["skinweaver_complete", false]) {
            if (!skinweaver["skinweaver_sealed", false] || skinweaver.skeletons().isNotEmpty()) {
                skinweaver.speak(players, "Chat later and kill the skeletons now, brah.")
                return
            }
            skinweaver["skinweaver_complete"] = true
            completeBossRoom(skinweaver.dungeonRoomBounds())
        }
        skinweaver.speak(players, "I see little danger in this room, so move on to the next with my thanks.")
    }

    private fun NPC.speak(players: List<Player>, text: String) {
        say(text)
        for (player in players) {
            player.message("Divine skinweaver: <col=647828>$text")
        }
    }

    /**
     * The x, y of each tunnel, the x, y skeletons come out at, and the type of tunnel
     */
    private val tunnels = listOf(
        intArrayOf(0, 10, 1, 10, 1),
        intArrayOf(15, 9, 14, 9, 1),
        intArrayOf(5, 15, 5, 14, 2),
        intArrayOf(15, 5, 14, 5, 2),
        intArrayOf(11, 15, 11, 14, 3),
    )

    companion object {
        private const val CYCLE = 5
        private const val KILLS_PER_TUNNEL = 4
        private const val MAX_SKELETONS = 5
        private const val HEAL_RANGE = 4 // Guess
    }
}
