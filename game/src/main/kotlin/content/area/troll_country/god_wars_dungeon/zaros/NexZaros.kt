package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.drainCombat
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.shout
import content.entity.combat.hit.directHit
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.random

class NexZaros : Script {

    init {
        npcAttack("nex", "zaros") {
            // One cast hits for 9, 12, 24, 30, 48, 60 and 119: https://youtu.be/K4wxNdm3NK8?t=443
            cast(this, "nex_zaros", "nex_smoke_travel", "nex_smoke_impact", sameRoll = false)
        }

        npcCombatPrepare("nex") {
            if (get("nex_phase", "") == "zaros" && inc("nex_curse_attacks") % 3 == 1) {
                switchCurse(this)
            }
            true
        }

        npcCombatAttack("nex") { (target, damage) ->
            if (get("nex_phase", "") != "zaros" || damage <= 0 || target !is Player) {
                return@npcCombatAttack
            }
            // Leeches while there's nothing over her head
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            if (transform == "") {
                drainCombat(target)
            }
            if (transform != "nex_soul_split") {
                return@npcCombatAttack
            }
            target.levels.drain(Skill.Prayer, damage / 50)
            shoot("soul_split", target, height = 10, endHeight = 10)
            target.gfx("soul_split_impact", 60)
            // No healing hitsplats: https://youtu.be/K4wxNdm3NK8?t=442
            // TODO amount healed isn't known, this is the same as a player against another player
            levels.restore(Skill.Constitution, (damage * 0.4).toInt())
        }

        npcDeath("nex") {
            it.respawn = false
            wrath(this)
        }
    }

    /**
     * Always Soul Split, Deflect Melee then nothing, for three attacks each
     * https://youtu.be/K4wxNdm3NK8?t=405 and https://runescape.wiki/w/Nex/Strategies?oldid=37233491
     */
    private fun switchCurse(nex: NPC) {
        when (nex.transform) {
            "" -> nex.transform("nex_soul_split")
            "nex_soul_split" -> nex.transform("nex_deflect_melee")
            else -> nex.clearTransform()
        }
    }

    /**
     * https://youtu.be/K4wxNdm3NK8?t=490
     */
    private fun wrath(nex: NPC) {
        nex.transform("nex_wrath")
        shout(nex, "Taste my wrath!", "nex_taste_wrath")
        nex.gfx("wrath")
        val centre = nex.tile.add(1, 1)
        for (x in -4..4 step 2) {
            for (y in -4..4 step 2) {
                val tile = centre.add(x, y)
                if (tile != centre) {
                    areaGfx("wrath_splash", tile, delay = nex.shoot("wrath_shoot", tile, delay = 30))
                }
            }
        }
        World.queue("nex_wrath", 5) {
            for (player in players()) {
                if (player.tile.within(centre, 5)) {
                    // https://runescape.wiki/w/Nex?oldid=4463733
                    player.directHit(random.nextInt(601))
                }
            }
        }
    }
}
