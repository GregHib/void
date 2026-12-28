package content.skill.dungeoneering.boss

import content.entity.combat.hit.Hit
import content.entity.effect.transform
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * https://runescape.wiki/w/Skeletal_trio
 */
class SkeletalTrio : Script {
    init {
        npcSpawn("rand_trio_*") {
            changePrayers()
        }
    }

    /**
     * All three spawn together so re-roll their protection prayers on the same tick, which can
     * result in the same prayer as before
     */
    private fun NPC.changePrayers() {
        queue("skeletal_trio_prayer", PRAYER_TICKS) {
            if (dead) {
                return@queue
            }
            // rand_trio_<style>_<prayer>_<level>
            val parts = transformId.split("_")
            val prayer = listOf("melee", "range", "magic").random(random)
            transform("rand_trio_${parts[2]}_${prayer}_${parts[4]}")
            changePrayers()
        }
    }

    companion object {
        private const val PRAYER_TICKS = 15

        /**
         * The protection prayer completely blocks its combat style
         */
        fun damage(skeleton: NPC, damage: Int, type: String): Int {
            if (damage <= 0) {
                return damage
            }
            val blocked = when (skeleton.transformId.split("_").getOrNull(3)) {
                "melee" -> Hit.meleeType(type)
                "range" -> type == "range"
                "magic" -> type == "magic"
                else -> false
            }
            return if (blocked) 0 else damage
        }
    }
}
