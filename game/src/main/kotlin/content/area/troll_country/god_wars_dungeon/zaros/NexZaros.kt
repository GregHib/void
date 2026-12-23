package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.shout
import content.entity.combat.hit.directHit
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.type.random

class NexZaros : Script {

    init {
        npcAttack("nex", "zaros") {
            cast(this, "nex_zaros", "nex_smoke_travel", "nex_smoke_impact")
        }

        npcCombatPrepare("nex") {
            if (get("nex_phase", "") == "zaros" && !hasClock("nex_curse")) {
                switchCurse(this)
            }
            true
        }

        npcCombatAttack("nex") { (target, damage) ->
            if (transform != "nex_soul_split" || damage <= 0) {
                return@npcCombatAttack
            }
            shoot("soul_split", target, height = 10, endHeight = 10)
            target.gfx("soul_split_impact", 60)
            // TODO amount healed isn't known, this is the same as a player against another player
            directHit((damage * 0.4).toInt(), "healed")
        }

        npcDeath("nex") {
            it.respawn = false
            wrath(this)
        }
    }

    /**
     * Always Soul Split, Deflect Melee then nothing, each lasting 11 to 23 ticks
     * https://youtu.be/K4wxNdm3NK8?t=405
     */
    private fun switchCurse(nex: NPC) {
        // TODO what decides how long each lasts isn't known
        nex.start("nex_curse", random.nextInt(11, 24))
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
                    areaGfx("wrath_splash", tile, delay = nex.shoot("wrath_shoot", tile))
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
