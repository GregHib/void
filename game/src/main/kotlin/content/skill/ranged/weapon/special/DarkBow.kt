package content.skill.ranged.weapon.special

import content.entity.combat.hit.hit
import content.entity.player.combat.special.SpecialAttack
import content.entity.player.combat.special.specialAttack
import content.entity.proj.shoot
import content.skill.melee.weapon.weapon
import content.skill.ranged.Ammo
import content.skill.ranged.ammo
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.distanceTo

class DarkBow : Script {

    init {
        specialAttack("descent_of_darkness") { target, _ ->
            val ammo = Ammo.graphic(ammo)
            val dragon = ammo == "dragon_arrow"
            anim("bow_accurate")
            gfx("${ammo}_double_shot")
            sound("dark_bow_special")
            sound("descent_of_${if (dragon) "dragons" else "darkness"}")

            val time1 = shoot("descent_of_arrow", target, true)
            shoot("arrow_smoke", target, true)
            if (dragon) {
                shoot("descent_of_dragons_head", target, true)
            }

            val time2 = shoot("descent_of_arrow", target, false)
            shoot("arrow_smoke_2", target, false)
            if (dragon) {
                shoot("descent_of_dragons_head", target, false)
            }
            hit(target, delay = time1)
            hit(target, delay = time2)
        }

        combatDamage("range", handler = ::damage)
        npcCombatDamage(style = "range", handler = ::damage)

        combatSwing("dark_bow*", "range") { target ->
            val required = Ammo.requiredAmount(weapon, specialAttack)
            if (specialAttack && SpecialAttack.drain(this)) {
                val id: String = weapon.def.getOrNull("special") ?: return@combatSwing
                CombatApi.special(this, target, id)
                Ammo.remove(this, target, ammo, required)
                return@combatSwing
            }
            anim("bow_accurate")
            val ammo = Ammo.graphic(ammo)
            gfx("${ammo}_double_shot")
            val time1 = shoot(ammo, target, true)
            val time2 = shoot(ammo, target, false)
            hit(target, delay = time1)
            hit(target, delay = time2)
            Ammo.remove(this, target, this.ammo, required)
        }
    }

    fun damage(character: Character, it: CombatDamage) {
        if (!it.weapon.id.startsWith("dark_bow") || !it.special) {
            return
        }
        val (source) = it
        source.sound("descent_of_darkness")
        source.sound("descent_of_darkness", delay = 20)
        character.gfx("descent_of_${if (Ammo.graphic(source.ammo) == "dragon_arrow") "dragons" else "darkness"}_impact")
    }

    fun Player.shoot(id: String, target: Character, high: Boolean): Int {
        val distance = tile.distanceTo(target)
        return shoot(id = id, delay = 41, target = target, height = if (high) 43 else 40, flightTime = (if (high) 14 else 5) + distance * 10, curve = if (high) 25 else 5)
    }
}
