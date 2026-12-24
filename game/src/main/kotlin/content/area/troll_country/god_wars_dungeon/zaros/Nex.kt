package content.area.troll_country.god_wars_dungeon.zaros

import content.entity.combat.hit.Damage
import content.entity.combat.hit.Hit
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.effect.transform
import content.entity.proj.shoot
import content.skill.prayer.Prayer
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.midi
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.map.Overlap
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Nex as she was released in January 2011, before the drop changes of the 21st of February.
 * Order and timing of everything she does is measured from recordings of her release week:
 * https://youtu.be/K4wxNdm3NK8 (10th of January, unedited) and https://youtu.be/xPP02AVuXxM (14th)
 * https://runescape.wiki/w/Nex?oldid=3832207
 */
class Nex : Script {

    init {
        entered("nex_chamber") {
            if (!World.containsQueue("nex_wake")) {
                wake(0)
            }
        }

        npcSpawn("nex") {
            mode = PauseMode
            this["nex_phase"] = "intro"
            softTimers.start("nex_fight")
        }

        npcTimerStart("nex_fight") { 1 }

        npcTimerTick("nex_fight") {
            if (players().isEmpty()) {
                leave(this)
                return@npcTimerTick Timer.CONTINUE
            }
            if (get("nex_phase", "") == "intro") {
                intro(this)
            } else if (!dead) {
                engageMage(this)
                fight(this)
            }
            Timer.CONTINUE
        }

        npcTimerStop("nex_fight") { death ->
            // An npc only has one timer, take it back from anything else which starts such as a javelin's bleed
            if (!death && !dead) {
                queue("nex_fight", 1) {
                    softTimers.start("nex_fight")
                }
            }
        }

        npcDespawn("nex") {
            for (npc in NPCs.at(tile.regionLevel).filter { it.id in mages || it["nex_summoned", false] }) {
                NPCs.remove(npc)
            }
            if (dead) {
                // Two kills in a row were both two minutes apart, although a year after release
                // https://youtu.be/1BXeQORK6pg?t=210
                wake(200)
            }
        }

        for (phase in phases) {
            npcCondition("nex_$phase") { get("nex_phase", "") == phase }
        }

        npcCondition("nex_special") { contains("next_attack") }

        npcCombatPrepare("nex") {
            if (get("nex_phase", "") == "intro" || hasClock("nex_busy")) {
                return@npcCombatPrepare false
            }
            clear("next_attack")
            if (!hasClock("nex_special_delay")) {
                val (special, delay) = nextSpecial(this)
                if (special != null) {
                    set("next_attack", special)
                    set("nex_last_special", special)
                    start("nex_special_delay", delay)
                }
            }
            true
        }

        npcLevelChanged(Skill.Constitution, "nex") { _, _, to ->
            val index = phases.indexOf(get("nex_phase", ""))
            if (index == -1 || index > 3 || get("nex_barrier", false) || to > 24000 - index * 6000) {
                return@npcLevelChanged
            }
            set("nex_barrier", true)
            val mage = mages[index]
            shout(this, "${mage.replaceFirstChar { it.uppercase() }}, don't fail me!", "nex_${voiceId(mage)}_dont_fail")
            NPCs.findOrNull(tile.regionLevel, mage)?.set("nex_exposed", true)
        }

        npcDeath("fumus,umbra,cruor,glacies") {
            it.respawn = false
            val nex = NPCs.findOrNull(tile.regionLevel, "nex") ?: return@npcDeath
            if (!nex.dead) {
                startPhase(nex, phases[mages.indexOf(id) + 1])
            }
        }
    }

    private fun wake(ticks: Int) {
        World.queue("nex_wake", ticks) {
            if (players().isNotEmpty() && NPCs.findOrNull(centre.regionLevel, "nex") == null) {
                NPCs.add("nex", centre)
            }
        }
    }

    private fun leave(nex: NPC) {
        World.queue("nex_leave") {
            // Someone could have entered since
            if (players().isEmpty()) {
                NPCs.remove(nex)
            }
        }
    }

    private fun intro(nex: NPC) {
        val tick = nex.inc("nex_intro")
        when (tick) {
            1 -> {
                nex.anim("nex_awaken")
                nex.gfx("nex_awaken")
                shout(nex, "AT LAST!", "nex_at_last")
            }
            6, 11, 16, 21 -> {
                val index = (tick - 6) / 5
                val mage = NPCs.add(mages[index], corners[index])
                nex.face(mage)
                nex.anim("nex_cast_multi")
                shout(nex, "${mages[index].replaceFirstChar { it.uppercase() }}!", "nex_${voiceId(mages[index])}")
                mage.face(nex)
                mage.shoot("proj_leech_defence", nex)
            }
            24 -> startPhase(nex, "smoke")
        }
    }

    private fun startPhase(nex: NPC, phase: String) {
        nex["nex_phase"] = phase
        nex["nex_barrier"] = false
        nex.clear("nex_last_special")
        nex.stop("nex_special_delay")
        // Her drained levels go back to normal after every phase
        // https://web.archive.org/web/20110220195550/http://forum.tip.it:80/topic/287441-nex/page__st__80
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)) {
            nex.levels.clear(skill)
        }
        val index = phases.indexOf(phase)
        shout(nex, phaseShouts[index], phaseVoices[index])
        if (phase == "zaros") {
            nex.anim("nex_power_of_zaros")
            nex.gfx("nex_power_of_zaros")
            nex.levels.restore(Skill.Constitution, 6000)
            turmoil(nex)
            // She doesn't use specials in her final phase
            return
        }
        NPCs.findOrNull(nex.tile.regionLevel, mages[index])?.shoot("proj_leech_defence", nex)
        nex.start("action_delay", 4)
    }

    /**
     * TODO how strong hers is isn't known: https://runescape.wiki/w/Nex?oldid=4212202
     * Against that page it lowers nobody's levels, their stat adjustments stay the same as before it: https://youtu.be/YUDNyOg2_rs?t=392
     * The same as a player's, the share taken from her target's levels is added in [Prayer]
     * https://runescape.wiki/w/Turmoil?oldid=3909040
     */
    private fun turmoil(nex: NPC) {
        nex["turmoil"] = true
        nex.levels.boost(Skill.Attack, multiplier = 0.15, maximum = 100)
        nex.levels.boost(Skill.Strength, multiplier = 0.23, maximum = 100)
        nex.levels.boost(Skill.Defence, multiplier = 0.15, maximum = 100)
    }

    private fun fighting(npc: NPC) = npc.mode is CombatMovement || npc.mode is Interact

    /**
     * The mage she called on attacks anyone close by
     */
    private fun engageMage(nex: NPC) {
        if (!nex["nex_barrier", false]) {
            return
        }
        val mage = NPCs.findOrNull(nex.tile.regionLevel, mages[phases.indexOf(nex["nex_phase", ""])]) ?: return
        if (mage.dead || fighting(mage)) {
            return
        }
        val target = players().filter { it.tile.within(mage.tile, 12) }.randomOrNull(random) ?: return
        mage.interactPlayer(target, "Attack")
    }

    /**
     * Keeps her on a target in the chamber, flying to it if it's far away or she can't attack it
     */
    private fun fight(nex: NPC) {
        if (nex.hasClock("nex_busy")) {
            return
        }
        var target = target(nex)
        if (target == null || target.dead || target.tile !in Areas["nex_chamber"]) {
            target = furthest(nex)
            nex.interactPlayer(target, "Attack")
        }
        // Flies if she's stood over or can't see who she's after for eight ticks
        // https://oldschool.runescape.wiki/w/Nex/Strategies
        if ((nex.mode as? CombatMovement)?.inAttackRange() == true) {
            nex.clear("nex_stuck")
        } else {
            nex.inc("nex_stuck")
        }
        if (nex.tile.distanceTo(target.tile) <= 8 && nex["nex_stuck", 0] < 8 || nex.hasClock("nex_fly_delay")) {
            return
        }
        val tile = target.tile.toCuboid(3).filter { canLand(it) && !under(it, target) }.randomOrNull(random) ?: return
        nex.start("nex_fly_delay", 4)
        nex.clear("nex_stuck")
        nex.steps.clear()
        nex.anim("nex_fly")
        nex.exactMove(tile, delay = 30)
        // Moving clears who she was after
        nex.interactPlayer(target, "Attack")
    }

    /**
     * Who she's attacking or on her way to
     */
    private fun target(nex: NPC) = when (val mode = nex.mode) {
        is CombatMovement -> mode.target
        is Interact -> mode.target
        else -> null
    } as? Player

    /**
     * She goes for whoever is furthest away, then whoever has the least magic defence
     * https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
     */
    private fun furthest(nex: NPC) = players().maxWith(
        compareBy<Player> { it.tile.distanceTo(nex.tile.add(1, 1)) }
            .thenByDescending { Hit.rating(nex, it, "magic", Item.EMPTY, special = false, offense = false) },
    )

    private fun under(tile: Tile, target: Player) = Overlap.isUnder(tile, 3, target.tile, target.size)

    private fun canLand(tile: Tile) = tile in Areas["nex_chamber"] && tile.toCuboid(3, 3).all { clear(it) }

    /**
     * Specials are used about every seven attacks and mostly alternate
     */
    private fun nextSpecial(nex: NPC): Pair<String?, Int> {
        val last = nex["nex_last_special", ""]
        return when (nex["nex_phase", ""]) {
            "smoke" -> if (last != "virus") {
                "virus" to 26
            } else if (random.nextBoolean()) {
                "no_escape" to 26
            } else {
                "drag" to 26
            }
            // One every four attacks, taking turns
            // https://youtu.be/gel29lC0ngg?t=161
            "shadow" -> if (last != "embrace_darkness") "embrace_darkness" to 14 else "shadow_traps" to 14
            "blood" -> if (last != "siphon") "siphon" to 26 else "blood_sacrifice" to 26
            "ice" -> if (last != "containment") "containment" to 14 else "ice_prison" to 34
            else -> null to 0
        }
    }

    companion object {
        private val centre = Tile(2924, 5202)
        private val combatSkills = listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)
        private const val BLOCKED = CollisionFlag.FLOOR or CollisionFlag.OBJECT or CollisionFlag.BLOCK_PLAYERS

        // The ice statues have a wall on every side
        private const val WALLS = CollisionFlag.WALL_NORTH or CollisionFlag.WALL_EAST or CollisionFlag.WALL_SOUTH or CollisionFlag.WALL_WEST
        private val phases = listOf("smoke", "shadow", "blood", "ice", "zaros")
        private val phaseShouts = listOf("Fill my soul with smoke!", "Darken my shadow!", "Flood my lungs with blood!", "Infuse me with the power of ice!", "NOW, THE POWER OF ZAROS!")
        private val phaseVoices = listOf("nex_fill_smoke", "nex_darken", "nex_flood_blood", "nex_infuse_me_ice", "nex_power_of_zaros")
        private val mages = listOf("fumus", "umbra", "cruor", "glacies")

        // The only tile which can be stood on in the middle of each alcove
        private val corners = listOf(Tile(2913, 5216), Tile(2937, 5216), Tile(2937, 5191), Tile(2913, 5191))

        private fun voiceId(mage: String) = if (mage == "cruor") "crour" else mage

        fun players(): List<Player> {
            val area = Areas["nex_chamber"]
            return area.toZones(0).flatMap { Players.at(it) }.filter { it.tile in area && !it.dead }
        }

        fun clear(tile: Tile) = !Collisions.check(tile, BLOCKED) && Collisions[tile.x, tile.y, tile.level] and WALLS != WALLS

        fun drainCombat(player: Player) {
            for (skill in combatSkills) {
                player.levels.drain(skill, 2)
            }
        }

        fun shout(nex: NPC, text: String, voice: String) {
            nex.say(text)
            voice(voice)
        }

        fun voice(voice: String) {
            for (player in players()) {
                player.midi(voice)
            }
        }

        /**
         * Stop attacking and moving for a number of [ticks], she can still be attacked
         */
        fun busy(nex: NPC, ticks: Int) {
            nex.mode = EmptyMode
            nex.steps.clear()
            nex.start("movement_delay", ticks)
            nex.start("nex_busy", ticks)
        }

        /**
         * One roll for everyone, those praying take three quarters e.g. 171 and 128: https://youtu.be/K4wxNdm3NK8?t=37
         * The [primary] target is hit first and whoever is hit after them takes [falloff] of the hit before
         * The rest go by map zone, east to west then north to south, e.g. 149 in the furthest north and 12 and 9 in the
         * furthest south: https://youtu.be/K4wxNdm3NK8?t=443 and https://youtu.be/gel29lC0ngg?t=1137
         */
        fun cast(nex: NPC, primary: Character, spell: String, projectile: String, impact: String, targets: List<Player> = players(), type: String = "magic", falloff: Double = 1.0, divide: (Player) -> Int = { 1 }) {
            var roll = random.nextInt(MAX_HIT + 1)
            val order = compareBy<Player> { it != primary }.thenByDescending { it.tile.zone.x }.thenByDescending { it.tile.zone.y }
            for (target in targets.sortedWith(order)) {
                val damage = roll / divide(target)
                val delay = nex.shoot(projectile, target)
                target.gfx(impact, delay)
                nex.hit(target, offensiveType = type, delay = delay, spell = spell, damage = Damage.roll(nex, target, type, range = damage..damage))
                roll = (roll * falloff).toInt()
            }
            nex["max_hit"] = MAX_HIT
        }

        const val MAX_HIT = 333

        /**
         * Limits [damage] from [source] to Nex or one of her mages
         */
        fun damage(source: Character, target: NPC, damage: Int, type: String): Int {
            if (target.id != "nex") {
                if (target["nex_exposed", false]) {
                    return damage
                }
                target.gfx("surok_shield")
                return 0
            }
            if (target.transform == "nex_deflect_melee" && Hit.meleeType(type)) {
                // Nothing gets through as she's protecting from melee, part of it is dealt back instead
                // https://runescape.wiki/w/Nex/Strategies?oldid=37233491
                val blocked = target["protected_damage", 0].coerceAtMost(500)
                if (blocked > 0) {
                    // https://runescape.wiki/w/Deflect_Melee?oldid=3844956
                    // https://github.com/roe69/osrs-boss-simulator/blob/main/docs/bosses/nex.md
                    source.directHit(blocked / 10, "deflect", source = target)
                }
                return 0
            }
            if (target["nex_phase", "intro"] == "intro" || target["nex_barrier", false] || damage <= 0) {
                return damage.coerceAtMost(0)
            }
            val capped = damage.coerceAtMost(500)
            if (target["nex_siphoning", false]) {
                target.directHit(source, capped, "healed")
                return 0
            }
            return capped
        }
    }
}
