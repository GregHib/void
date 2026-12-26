package content.minigame.barbarian_assault

import content.entity.combat.Combat
import content.entity.combat.hit.Hit
import content.entity.combat.hit.damage
import content.entity.effect.stunned
import content.skill.melee.weapon.attackStyle
import content.skill.ranged.ammo
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Only an Attacker can hurt fighters and rangers, and only with the style, arrow or spell they are weak to at the time
 * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Attacker
 */
class PenanceAttackers : Script {
    init {
        canAttack("penance_fighter_wave_*,penance_ranger_wave_*") { target ->
            val wave = penanceWave ?: return@canAttack false
            when {
                wave.role(this) != "attacker" -> {
                    message("These Penance are immune to your attacks.") // https://youtu.be/sUtUvVA_Ugw?t=348
                    false
                }
                // "Prevents the team members from killing the Penance", https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
                target.stunned -> false
                else -> true
            }
        }

        canAttack("penance_queen") {
            message("The Queen is immune to your attacks!") // https://youtu.be/lKBgGIH7EnI?t=149
            false
        }

        combatAttack { (target, _, type, _, spell) ->
            val wave = penanceWave ?: return@combatAttack
            if (target !is NPC || !called(target) || type != "range" && type != "magic" && !Hit.meleeType(type)) {
                return@combatAttack
            }
            if (weakTo(this, wave, type, spell)) {
                return@combatAttack
            }
            wave.score(this, "wrong_attacks")
            damage(WRONG_DAMAGE)
            message("That's the wrong attack style!") // TODO proper message
        }

        // Turns on whoever attacks it, even in the middle of a fight with somebody else
        npcCombatDamage("penance_fighter_wave_*,penance_ranger_wave_*") { (source, type) ->
            if (source is Player && !dead && !stunned && (type == "range" || type == "magic" || Hit.meleeType(type))) {
                Combat.combat(this, source)
            }
        }
    }

    companion object {
        private const val WRONG_DAMAGE = 20
        private const val DAMAGE_PER_LEVEL = 10

        private fun called(target: NPC) = target.id.startsWith("penance_fighter_wave_") || target.id.startsWith("penance_ranger_wave_")

        /**
         * "Ice and other Ancient Magic will not deal any damage whatsoever", and "arrows of the corresponding type must be
         * equipped for any damage to be dealt" even by weapons which don't fire them, such as throwing knives:
         * https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
         */
        private fun weakTo(player: Player, wave: PenanceWave, type: String, spell: String): Boolean {
            val call = "barbarian_assault_calls.${wave.calls["attacker"]}"
            return when (type) {
                "magic" -> spell.startsWith("${Tables.string("$call.element")}_")
                "range" -> {
                    // The last arrow has already left the quiver by the time it's counted
                    val arrow = Tables.item("$call.arrow")
                    player.ammo == arrow || player.equipped(EquipSlot.Ammo).id == arrow
                }
                else -> player.attackStyle == wave.calls["attacker"]
            }
        }

        /**
         * Nothing for the wrong style, otherwise the Attacker's level is added on top even if the blow didn't land:
         * "4 hits all have minimums of 50 when used by a Level 5 Attacker"
         */
        fun damage(player: Player, damage: Int, type: String, spell: String): Int {
            val wave = player.penanceWave ?: return 0
            if (type != "range" && type != "magic" && !Hit.meleeType(type)) {
                // Cannons and dragonfire have no style to match
                return 0
            }
            if (!weakTo(player, wave, type, spell)) {
                return 0
            }
            return damage.coerceAtLeast(0) + player.assaultLevel("attacker") * DAMAGE_PER_LEVEL
        }
    }
}
