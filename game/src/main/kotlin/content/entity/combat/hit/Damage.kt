package content.entity.combat.hit

import com.github.michaelbull.logging.InlineLogger
import content.entity.combat.Bonus
import content.entity.combat.Target
import content.entity.player.combat.special.specialAttack
import content.entity.player.effect.Dragonfire
import content.entity.player.equip.Equipment
import content.skill.magic.spell.Spell
import content.skill.magic.spell.spell
import content.skill.melee.armour.barrows.BarrowsArmour
import content.skill.melee.weapon.Weapon
import content.skill.prayer.Prayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random
import kotlin.math.floor
import kotlin.ranges.IntRange

object Damage {
    private val logger = InlineLogger()
    internal fun absorbed(source: Character, target: Character, type: String, damage: Int): Int {
        if (damage <= 200 || type == "instant_kill" || source["insta_kill", false] || !Settings["combat.damageSoak", true]) {
            return 0
        }
        val percent = target["absorb_$type", 0] / 100.0
        return floor((damage - 200) * percent).toInt()
    }

    /**
     * Rolls a real hit against [target] without modifiers
     * @return damage or -1 if unsuccessful
     */
    fun roll(
        source: Character,
        target: Character,
        offensiveType: String,
        weapon: Item = Item.EMPTY,
        spell: String = "",
        special: Boolean = false,
        defensiveType: String = offensiveType,
        range: IntRange? = null,
        skipAccuracyRoll: Boolean = false,
    ): Int {
        val success = Hit.success(source, target, offensiveType, weapon, special, defensiveType)
        if (offensiveType != "dragonfire" && !success && !skipAccuracyRoll) {
            return -1
        }
        val baseMaxHit = maximum(source, target, offensiveType, weapon, spell, success, range)
        source["max_hit"] = baseMaxHit
        val minimum = minimum(source, offensiveType, range)
        source["min_hit"] = minimum
        val player = when {
            source is Player && source["debug", false] -> source
            target is Player && target["debug", false] -> target
            else -> null
        }
        if (player != null) {
            val message = "Base maximum hit: $baseMaxHit ($offensiveType, ${if (weapon.isEmpty()) "unarmed" else weapon.id})"
            player.message(message)
            logger.debug { message }
        }
        return random.nextInt(minimum, baseMaxHit + 1)
    }

    /**
     * An npc's max hit for [offense], melee styles fall back to its general "max_hit_melee"
     */
    fun npcMaximum(npc: NPC, offense: String, default: Int): Int {
        val max: Int? = npc.def.getOrNull("max_hit_$offense")
        if (max != null) {
            return max
        }
        if (offense == "stab" || offense == "slash" || offense == "crush") {
            return npc.def["max_hit_melee", default]
        }
        return default
    }

    /**
     * Calculates the base maximum damage before modifications are applied
     * @param target only applicable for "dragonfire" [type]
     * @param success only applicable for "dragonfire" type
     */
    fun maximum(source: Character, target: Character, type: String, weapon: Item, spell: String = "", success: Boolean = false, range: IntRange? = null): Int = when {
        type == "dragonfire" -> Dragonfire.maxHit(source, target, success || source is NPC && spell != "")
        source is NPC -> npcMaximum(source, type, range?.last ?: 0)
        type == "magic" && weapon.id.startsWith("saradomin_sword") -> 160
        type == "magic" && spell == "magic_dart" -> effectiveLevel(source, Skill.Magic) + 100
        type == "magic" -> {
            var damage = Tables.intOrNull("spells.$spell.max_hit") ?: 0
            if (damage == -1) {
                damage = 0
            }
            if (source is Player && spell.endsWith("_bolt") && source.equipped(EquipSlot.Hands).id == "chaos_gauntlets") {
                damage += 30
            }
            damage
        }
        else -> {
            val skill = when (type) {
                "range" -> Skill.Ranged
                "blaze" -> Skill.Magic
                else -> Skill.Strength
            }
            val strengthBonus = Weapon.strengthBonus(source, type, weapon)
            5 + (effectiveLevel(source, skill) * strengthBonus) / 64
        }
    }

    /**
     * Calculates the minimum damage before modifications are applied
     */
    private fun minimum(source: Character, type: String, range: IntRange? = null): Int = when {
        source is NPC -> range?.first ?: source.def["min_hit_$type", 0]
        else -> 0
    }

    private fun effectiveLevel(character: Character, skill: Skill): Int {
        var level = character.levels.get(skill)
        if (skill != Skill.Magic) {
            level = Prayer.effectiveLevelModifier(character, skill, false, level)
        }
        if (skill != Skill.Magic) {
            level += Bonus.stance(character, skill)
        }
        level = Equipment.voidEffectiveLevelModifier(skill, character, level)
        if (character["debug", false]) {
            val message = "Damage effective level: $level (${skill.name.lowercase()})"
            character.message(message)
            logger.debug { message }
        }
        return level
    }

    /**
     * Applies modifiers to a [maximum]
     */
    fun modify(source: Character, target: Character, type: String, baseMaxHit: Int, weapon: Item, spell: String, special: Boolean = false): Int {
        var damage = baseMaxHit

        damage = Spell.damageModifiers(source, type, weapon, spell, damage)

        damage = Bonus.slayerModifier(source, target, type, damage, damage = true)

        damage = Weapon.weaponDamageModifiers(source, target, type, weapon, special, damage) // after here

        damage = Equipment.damageModifiers(source, target, type, damage)

        damage = Weapon.specialDamageModifiers(weapon, special, damage)

        damage = Prayer.damageModifiers(source, target, type, weapon, special, damage)

        damage = Target.damageModifiers(source, target, type, weapon, damage)

        damage = BarrowsArmour.damageModifiers(source, target, weapon, damage)

        damage = Equipment.shieldDamageReductionModifiers(source, target, type, damage)

        damage = Target.damageLimitModifiers(source, target, damage, type, weapon, spell)

        if (source["debug", false]) {
            val strengthBonus = Weapon.strengthBonus(source, type, weapon)
            val style = if (type == "magic") {
                source.spell
            } else if (weapon.isEmpty()) {
                "unarmed"
            } else {
                weapon.id
            }
            val spec = if ((source as? Player)?.specialAttack == true) "special" else ""
            val message = "Max damage: $damage (${listOf(type, "$strengthBonus str", style, spec).joinToString(", ")})"
            source.message(message)
            logger.debug { message }
        }
        if (target["god_mode", false]) {
            return 0
        } else if (source["insta_kill", false]) {
            return 10_000
        }
        return damage
    }
}

/**
 * Damages player closing any interfaces they have open
 */
fun Character.damage(damage: Int, delay: Int = 0, type: String = "damage", source: Character = this) {
    if (this is Player) {
        strongQueue("hit", delay) {
            directHit(damage, type, source = source)
        }
    } else {
        queue("hit", delay) {
            directHit(damage, type, source = source)
        }
    }
}
