package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.busy
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.voice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.colourOverlay
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

class NexBlood : Script {

    init {
        npcAttack("nex", "blood") { target ->
            // Splashes onto those standing next to the target
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            cast(this, target, "nex_blood", "nex_blood_travel", "blood_barrage_impact", players().filter { it.tile.within(target.tile, 1) }, falloff = 0.5)
        }

        npcCombatAttack("nex") { (_, damage, _, _, spell) ->
            if ((spell == "nex_blood" || spell == "nex_sacrifice") && damage > 0) {
                // No healing hitsplats: https://youtu.be/K4wxNdm3NK8?t=226
                // TODO amount healed isn't known, only that it's far less than all of the damage as her health bar doesn't move while she's shielded
                // https://youtu.be/gel29lC0ngg?t=712 and https://youtu.be/dLtnzXiovWU?t=437
                // This is the same as blood barrage
                levels.restore(Skill.Constitution, damage / 4)
            }
        }

        npcAttack("nex", "siphon") {
            voice("nex_siphon")
            siphon(this)
        }

        npcDeath("blood_reaver") {
            // Also those which are already collapsing
            if (contains("nex_summoned")) {
                it.respawn = false
            }
        }

        npcAttack("nex", "blood_sacrifice") { target ->
            voice("nex_blood_sacrifice")
            sacrifice(this, target as Player)
        }
    }

    /**
     * Any damage heals her for the next eight ticks
     * https://youtu.be/K4wxNdm3NK8?t=220
     */
    private fun siphon(nex: NPC) {
        busy(nex, 8)
        // The last reavers collapse and what life they had left returns to her, only her health bar shows it
        // https://youtu.be/K4wxNdm3NK8?t=251 and https://runescape.wiki/w/Nex?oldid=4463733
        for (reaver in NPCs.at(nex.tile.regionLevel).filter { it.id == "blood_reaver" && it["nex_summoned", false] && !it.dead }) {
            nex.levels.restore(Skill.Constitution, reaver.levels.get(Skill.Constitution))
            reaver["nex_summoned"] = false
            reaver.mode = EmptyMode
            reaver.steps.clear()
            reaver.start("movement_delay", 3)
            reaver.anim("blood_reaver_death")
            reaver.queue("nex_reaver_death", 2) {
                NPCs.remove(reaver)
            }
        }
        nex["nex_siphoning"] = true
        nex.queue("nex_siphon_end", 8) {
            nex["nex_siphoning"] = false
        }
        // They come in pairs away from her, on a rare occasion not at all and never once she has called on Cruor
        // https://runescape.wiki/w/Nex?oldid=3832207
        // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
        if (nex["nex_barrier", false] || random.nextInt(10) == 0) {
            return
        }
        val tile = Areas["nex_chamber"].random(size = 2) ?: return
        repeat(2) {
            val reaver = NPCs.add("blood_reaver", tile.toCuboid(2).random(size = 2) ?: tile)
            reaver["nex_summoned"] = true
            reaver.gfx("summon_familiar_size_2")
            reaver.interactPlayer(players().random(random), "Attack")
        }
    }

    /**
     * The target glows for as long as they have to get away
     * https://youtu.be/K4wxNdm3NK8?t=234
     */
    private fun sacrifice(nex: NPC, target: Player) {
        // https://youtu.be/vpDWORQvtDE?t=222
        target.message("<dark_red>Nex has marked you for sacrifice, RUN!")
        target.colourOverlay(RED, 0, 180)
        target.softTimers.start("colour_overlay")
        nex.queue("nex_blood_sacrifice", 5) {
            // Escaped by getting out of reach of her spells
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            if (target.dead || target.tile !in Areas["nex_chamber"]) {
                return@queue
            }
            if (!target.tile.within(nex.tile.add(1, 1), 8)) {
                // https://youtu.be/y4epeQ8o96E?t=271
                target.message("You managed to run far enough from Nex to avoid her sacrifice attack!")
                return@queue
            }
            target.message("You didn't make it far enough in time - Nex fires a punishing attack!")
            nex.anim("nex_cast_multi")
            // e.g. 18, 9 and 1: https://youtu.be/K4wxNdm3NK8?t=239
            cast(nex, target, "nex_sacrifice", "nex_blood_travel", "blood_barrage_impact", falloff = 0.5)
            for (player in players()) {
                player.levels.set(Skill.Prayer, player.levels.get(Skill.Prayer) / 2)
            }
        }
    }

    private companion object {
        // Strength 100, lightness 60, saturation 7, hue 0
        private const val RED = 0x643C0700
    }
}
