package content.skill.hunter

import content.skill.constitution.drink.jujuActive
import world.gregs.voidps.engine.Script

/**
 * Every trap set under the effects of a scentless potion is as good as smoked
 * https://runescape.wiki/w/Scentless_potion?oldid=3861365
 */
class ScentlessTraps : Script {
    init {
        npcSpawn("hunting_*_trap_npc,hunting_imptrap_npc,marasamaw_trap_npc") {
            if (owner?.jujuActive("scentless") == true) {
                set("smoked", true)
            }
        }
    }
}
