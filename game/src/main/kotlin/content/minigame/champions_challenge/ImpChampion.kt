package content.minigame.champions_challenge

import content.entity.combat.Combat
import content.entity.gfx.areaGfx
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.random

/**
 * "it will teleport to different areas of the arena" as it is damaged
 * https://runescape.wiki/w/Imp_Champion?oldid=3559216
 */
class ImpChampion : Script {

    init {
        npcCombatDamage("imp_champion") { (_, _, damage) ->
            val player = owner ?: return@npcCombatDamage
            if (damage <= 0 || dead || random.nextInt(TELEPORT_CHANCE) != 0) {
                return@npcCombatDamage
            }
            val tile = Areas["champions_arena_floor"].random(this) ?: return@npcCombatDamage
            areaGfx("imp_puff", this.tile)
            tele(tile.add(player.instanceOffset()))
            areaGfx("imp_puff", this.tile)
            Combat.combat(this, player)
        }
    }

    private companion object {
        private const val TELEPORT_CHANCE = 3 // TODO unverified
    }
}
