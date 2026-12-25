package content.minigame.barrows

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

class BarrowsBrothers : Script {
    init {
        val brothers = "ahrim_the_blighted,dharok_the_wretched,guthan_the_infested,karil_the_tainted,torag_the_corrupted,verac_the_defiled"
        npcCombatAttack(brothers) {
            refreshDespawn()
        }

        npcCombatDamage(brothers) { (_, type) ->
            if (type != "poison") {
                refreshDespawn()
            }
        }

        npcDespawn(brothers) {
            clearHinted()
            val player = owner ?: return@npcDespawn
            val variable = "${id.substringBefore("_the_")}_spawn"
            if (player.get<Int>(variable) == index) {
                player.clear(variable)
            }
        }
    }

    private fun NPC.refreshDespawn() {
        if (!dead && !hide && lifecycle < 0) {
            despawn(IDLE_TICKS)
        }
    }

    companion object {
        internal val IDLE_TICKS = TimeUnit.SECONDS.toTicks(60)
    }
}
