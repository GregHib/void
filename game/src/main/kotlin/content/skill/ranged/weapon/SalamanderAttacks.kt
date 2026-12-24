package content.skill.ranged.weapon

import content.entity.combat.hit.hit
import content.skill.melee.weapon.attackType
import content.skill.melee.weapon.weapon
import content.skill.ranged.Ammo
import content.skill.ranged.ammo
import world.gregs.voidps.engine.Script

/**
 * Salamanders can scorch (melee), flare (ranged) or blaze (magic), consuming one tar per attack.
 * A blaze is magic damage but not a spell so it isn't cast through [content.skill.magic.Magic].
 */
class SalamanderAttacks : Script {

    init {
        // The fight style of each of the three attack types
        for (style in listOf("scorch", "range", "blaze")) {
            combatSwing("*_salamander", style) { target ->
                Ammo.remove(this, target, ammo, Ammo.requiredAmount(weapon, false))
                anim("salamander_scorch")
                gfx("salamander_$attackType")
                hit(target, delay = 0)
            }
        }
    }
}
