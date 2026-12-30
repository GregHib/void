package content.minigame.champions_challenge

import content.entity.effect.transform
import world.gregs.voidps.engine.Script

/**
 * "like her counterparts, she can be set on fire using Magic. Be warned, as this will increase her combat level!"
 * https://runescape.wiki/w/Mummy_Champion?oldid=3818900
 */
class MummyChampion : Script {

    init {
        npcCombatDamage("champion_mummy", "magic") { (_, _, damage, _, spell) ->
            if (damage > 0 && spell.startsWith("fire_") && !transformed) {
                transform("champion_mummy_alight")
            }
        }

        npcDeath("champion_mummy") {
            transform("champion_mummy_ash")
        }
    }
}
