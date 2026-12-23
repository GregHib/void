package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.MAX_HIT
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.voice
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.gfx.areaGfx
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

class NexShadow : Script {

    init {
        npcAttack("nex", "shadow") {
            // Hurts more the closer you are, nothing past ten tiles
            // https://runescape.wiki/w/Nex?oldid=4463733
            val source = tile.add(1, 1)
            cast(this, "nex_shadow", "nex_shadow_travel", "nex_smoke_impact", players().filter { it.tile.within(source, 10) }, type = "range") { target ->
                MAX_HIT * (11 - target.tile.distanceTo(source).coerceAtLeast(1)) / 10
            }
        }

        npcCombatAttack("nex") { (target, damage, type) ->
            // Everything but the traps
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            if (get("nex_phase", "") == "shadow" && type != "damage" && damage > 0) {
                target.levels.drain(Skill.Prayer, damage / 50) // TODO amount isn't known, this is the same as in her ice phase
            }
        }

        npcAttack("nex", "embrace_darkness") {
            voice("nex_embrace_darkness")
            embrace(this)
        }

        npcAttack("nex", "shadow_traps") {
            voice("nex_fear_the_shadow")
            traps(this)
        }

        exited("nex_chamber") {
            set("godwars_brightness", 255)
        }
    }

    /**
     * Darker the closer to Nex, standing right next to her hurts constantly until you move away
     * https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
     */
    private fun embrace(nex: NPC) {
        for (player in players()) {
            if (player.tile.within(nex.tile.add(1, 1), CLOSE)) {
                player.message("The darkness starts to engulf you!")
            }
        }
        nex["nex_dark_until"] = GameLoop.tick + DARK_TICKS
        nex.queue("nex_darkness", 1) {
            darken(nex)
        }
    }

    private fun darken(nex: NPC) {
        val dark = nex["nex_phase", ""] == "shadow" && GameLoop.tick < nex["nex_dark_until", 0]
        for (player in players()) {
            val distance = player.tile.distanceTo(nex.tile.add(1, 1))
            player["godwars_brightness"] = if (dark) (60 + distance * 10).coerceAtMost(255) else 255
            if (dark && distance <= CLOSE) {
                player.directHit(nex, random.nextInt(10, 51)) // TODO amount of damage isn't known
            }
        }
        if (dark) {
            nex.queue("nex_darkness", 1) {
                darken(nex)
            }
        }
    }

    /**
     * A shadow under everyone which erupts three ticks later
     * https://youtu.be/K4wxNdm3NK8?t=122
     */
    private fun traps(nex: NPC) {
        val tiles = players().map { it.tile }.distinct()
        for (tile in tiles) {
            GameObjects.add("nex_shadow_trap", tile, ticks = 3, collision = false)
        }
        nex.queue("nex_shadow_traps", 3) {
            for (tile in tiles) {
                areaGfx("shadow_barrage_impact", tile)
            }
            for (player in players()) {
                if (player.tile in tiles) {
                    // https://runescape.wiki/w/Nex?oldid=3832207
                    nex.hit(player, offensiveType = "damage", delay = 0, damage = random.nextInt(400, 701))
                }
            }
        }
    }

    private companion object {
        private const val CLOSE = 2

        // The room lightens again after around 17 seconds
        private const val DARK_TICKS = 28
    }
}
