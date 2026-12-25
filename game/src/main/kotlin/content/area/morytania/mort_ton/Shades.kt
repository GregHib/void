package content.area.morytania.mort_ton

import content.entity.combat.inCombat
import content.entity.effect.clearTransform
import content.entity.effect.transform
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue

/**
 * Shades roam as shadows and rise out of the ground to fight
 */
class Shades : Script {
    init {
        npcCombatDamage(SHADOWS) { (source) ->
            if (rise(this)) {
                source.mode = EmptyMode
                fight(source)
            }
        }

        huntPlayer(SHADOWS, "cowardly") { target ->
            if (!Settings["world.npcs.aggression", true]) {
                return@huntPlayer
            }
            rise(this)
            fight(target)
        }
    }

    private fun NPC.fight(target: Character) {
        mode = PauseMode
        queue("shade_transform", 1) {
            if (target is Player) {
                interactPlayer(target, "Attack")
            }
        }
    }

    companion object {
        private const val SHADOWS = "loar_shadow,*_shadow_shade_catacombs"

        // TODO how long a shade stays risen after a fight is a guess
        private const val RISEN_TICKS = 25

        /**
         * @return false if the [shade] has already risen
         */
        fun rise(shade: NPC): Boolean {
            shade.queue.clear("shade_sink")
            sink(shade)
            if (shade.transform != "") {
                return false
            }
            shade.anim("shade_rise")
            areaSound("shade_appear", shade.tile, radius = 10)
            shade.transform(shade.id.removeSuffix("_shade_catacombs").replace("_shadow", "_shade"))
            return true
        }

        private fun sink(shade: NPC) {
            shade.queue("shade_sink", RISEN_TICKS) {
                if (shade.inCombat) {
                    sink(shade)
                } else {
                    shade.clearTransform()
                }
            }
        }
    }
}
