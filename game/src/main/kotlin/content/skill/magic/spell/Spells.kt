package content.skill.magic.spell

import content.area.wilderness.inMultiCombat
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hitDelayTicks
import content.entity.effect.freeze
import content.entity.effect.frozen
import content.skill.melee.weapon.multiTargets
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.map.spiral
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.CLIENT_TICKS
import world.gregs.voidps.type.random
import kotlin.random.nextInt

class Spells(private val lineOfSight: LineValidator) : Script {

    init {
        combatDamage(handler = ::damage)
        npcCombatDamage(handler = ::damage)

        combatAttack("magic") { attack ->
            val (target, damage, type, weapon, spell, _, delay) = attack
            if (!target.inMultiCombat) {
                return@combatAttack
            }
            if (spell.endsWith("_burst") || spell.endsWith("_barrage")) {
                val allowed = mutableListOf<Character>()
                for (tile in target.tile.spiral(1)) {
                    val characters = if (target is Player) Players.at(tile) else NPCs.at(tile)
                    for (targ in characters) {
                        if (targ == target || targ == this || !targ.inMultiCombat || targ.dead) continue
                        if (lineOfSight.hasLineOfSight(target, targ)) {
                            allowed.add(targ)
                        }
                    }
                }
                target["multi_allowed"] = allowed
                return@combatAttack
            }
        }
    }

    fun damage(character: Character, it: CombatDamage) {
        val spell = it.spell
        if (spell.isBlank()) {
            return
        }
        if (character.contains("multi_gfx_done")) {
            character.clear("multi_gfx_done")
            character.clear("just_frozen")
            return
        }
        if (it.damage > 0) {
            val useOrb = spell.startsWith("ice_") && !character.contains("just_frozen")
            if (useOrb) {
                character.gfx("ice_barrage_orb")
                character.sound("ice_barrage_impact")
                it.source.sound("ice_barrage_impact")
            } else {
                character.gfx("${spell}_impact")
                character.sound("${spell}_impact")
                it.source.sound("${spell}_impact")
            }
            character.clear("just_frozen")
        } else {
            character.gfx("spell_splash")
            character.sound("spell_splash")
            it.source.sound("spell_splash")
        }
    }
}
