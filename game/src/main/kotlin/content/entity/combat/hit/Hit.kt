package content.entity.combat.hit

import com.github.michaelbull.logging.InlineLogger
import content.entity.combat.Bonus
import content.entity.player.combat.special.specialAttack
import content.entity.player.equip.Equipment
import content.skill.magic.spell.spell
import content.skill.melee.weapon.Weapon
import content.skill.melee.weapon.weapon
import content.skill.prayer.Prayer
import content.skill.summoning.familiarDefenceMultiplier
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatAttack
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.CLIENT_TICKS
import world.gregs.voidps.type.random
import kotlin.math.floor

object Hit {
    private val logger = InlineLogger()

    /**
     * Some creatures can't be hurt by vengeance or deflect curses
     * https://runescape.wiki/w/Deflection_curses?oldid=3844954
     */
    fun blocksReflect(creature: Character, target: Character): Boolean {
        if (creature !is NPC || !creature.def["immune_deflect", false]) {
            return false
        }
        target.message("You are unable to reflect damage back to this creature.")
        return true
    }

    /**
     * @return true if [chance] of hitting was successful
     */
    fun success(source: Character, target: Character, offensiveType: String, weapon: Item, special: Boolean, defensiveType: String = offensiveType): Boolean = random.nextDouble() < chance(source, target, offensiveType, weapon, special, defensiveType)

    /**
     * @return chance between 0.0 and 1.0 of hitting [target]
     */
    fun chance(
        source: Character,
        target: Character,
        offensiveType: String,
        weapon: Item,
        special: Boolean = false,
        defenceType: String = offensiveType,
    ): Double {
        val offensiveRating = rating(source, target, offensiveType, weapon, special, true)
        val defensiveRating = rating(source, target, defenceType, weapon, special, false)
        var chance = if (offensiveRating > defensiveRating) {
            1.0 - (defensiveRating + 2.0) / (2.0 * (offensiveRating + 1.0))
        } else {
            offensiveRating / (2.0 * (defensiveRating + 1.0))
        }
        if (Weapon.guaranteedChance(source, target, offensiveType, weapon, special)) {
            chance = 1.0
        }
        chance = Weapon.chinchompaChance(source, target, offensiveType, weapon, chance)
        if (Weapon.invalidateChance(source, target, offensiveType, weapon, special)) {
            chance = 0.0
        }
        val player = if (source is Player && source["debug", false]) {
            source
        } else if (target is Player && target["debug", false]) {
            target
        } else {
            null
        }
        if (player != null) {
            val style = if (offensiveType == "magic") {
                source.spell
            } else if (weapon.isEmpty()) {
                "unarmed"
            } else {
                weapon.id
            }
            val spec = if (source is Player && source.specialAttack) ", special" else ""
            val message = "Hit chance: $chance ($offensiveType, $style$spec)"
            player.message(message)
            logger.debug { message }
        }
        return chance
    }

    /**
     * Calculates an offensive or defensive rating for [source] against [target]
     */
    internal fun rating(source: Character, target: Character, type: String, weapon: Item, special: Boolean, offense: Boolean): Int {
        val skill = when {
            !offense && type == "magic" && target is NPC -> Skill.Magic
            !offense -> Skill.Defence
            type == "range" -> Skill.Ranged
            type == "magic" || type == "blaze" || type == "dragonfire" -> Skill.Magic
            else -> Skill.Attack
        }
        Prayer.setTurmoilTarget(source, target)
        val level = effectiveLevel(if (offense) source else target, skill, type, offense)
        val equipmentBonus = Equipment.bonus(source, target, type, offense)
        var rating = level * (equipmentBonus + 64)

        if (offense) {
            rating = Bonus.slayerModifier(source, target, type, rating, damage = false)
            rating = Weapon.specialRatingModifiers(source, type, weapon, special, rating)
        } else if (target is Player) {
            // Iron/steel titan and wolpertinger passives make their owner harder to hit.
            rating = (rating * target.familiarDefenceMultiplier(type, meleeType(type))).toInt()
        }
        if (source["debug", false]) {
            val message = "${if (offense) "Offensive" else "Defensive"} rating: $rating ($type)"
            source.message(message)
            logger.debug { message }
        } else if (target["debug", false]) {
            val message = "${if (offense) "Offensive" else "Defensive"} rating: $rating ($type)"
            target.message(message)
            logger.debug { message }
        }
        return rating
    }

    private fun effectiveLevel(character: Character, skill: Skill, type: String, accuracy: Boolean): Int {
        var level = character.levels.get(skill)
        if (!accuracy && type == "magic" && character is Player) {
            level = (level * 0.3 + floor(character.levels.get(Skill.Magic) * 0.7)).toInt()
        }
        level = Prayer.effectiveLevelModifier(character, skill, accuracy, level)
        if (skill == Skill.Magic && Equipment.hasVoidEffect(character)) {
            level = (level * 1.45).toInt()
        }
        level += Bonus.stance(character, skill)
        if (skill != Skill.Magic && Equipment.hasVoidEffect(character)) {
            level = (level * 1.1).toInt()
        }
        if (character["debug", false]) {
            val message = "${if (accuracy) "Accuracy" else "Damage"} effective level: $level (${skill.name.lowercase()})"
            character.message(message)
            logger.debug { message }
        }
        return level
    }

    fun meleeType(type: String) = type == "melee" || type == "stab" || type == "crush" || type == "slash" || type == "typeless_stab" || type == "typeless_crush" || type == "typeless_slash"
}

/**
 * Hit a character during combat
 * @param target The target to hit
 * @param weapon The weapon used in the attack
 * @param offensiveType attack type used for calculating offensive rating and damage
 * @param defensiveType attack type used for rolling the [target]s defensive rating
 * @param delay Hit delay in client ticks
 * @param spell The type of magic spell used
 * @param special Special attack
 * @param damage The amount of damage dealt
 * @return The actual amount damage dealt after bonuses and protections applied
 */
fun Character.hit(
    target: Character,
    weapon: Item = this.weapon,
    offensiveType: String = Weapon.type(this, weapon),
    delay: Int = if (Hit.meleeType(offensiveType)) 0 else 64,
    spell: String = this.spell,
    special: Boolean = (this as? Player)?.specialAttack ?: false,
    defensiveType: String = offensiveType,
    damage: Int = Damage.roll(this, target, offensiveType, weapon, spell, special, defensiveType),
): Int {
    val modifiedDamage = Damage.modify(this, target, offensiveType, damage, weapon, spell, special)
    val actualDamage = modifiedDamage.coerceAtMost(target.levels.get(Skill.Constitution))
    if (target is Player) {
        target.closeInterfaces()
    }
    if (this is Player) {
        CombatApi.attack(this, CombatAttack(target, actualDamage, offensiveType, weapon, spell, special, delay))
    } else if (this is NPC) {
        CombatApi.attack(this, CombatAttack(target, actualDamage, offensiveType, weapon, spell, special, delay))
    }
    if (target is NPC) {
        target.queue("hit", if (delay == 0) 0 else CLIENT_TICKS.toTicks(delay) + 1) {
            target.directHit(this@hit, modifiedDamage, offensiveType, weapon, spell, special)
        }
    } else if (target is Player) {
        target.strongQueue("hit", if (delay == 0) 0 else CLIENT_TICKS.toTicks(delay) + 1) {
            target.directHit(this@hit, modifiedDamage, offensiveType, weapon, spell, special)
        }
    }
    return actualDamage
}

/**
 * Hits player without interrupting them
 */
fun Character.directHit(damage: Int, type: String = "damage", weapon: Item = Item.EMPTY, spell: String = "", special: Boolean = false, source: Character = this) = directHit(source, damage, type, weapon, spell, special)

/**
 * Hits player without interrupting them
 */
fun Character.directHit(source: Character, damage: Int, type: String = "damage", weapon: Item = Item.EMPTY, spell: String = "", special: Boolean = false) {
    if (source.dead) {
        return
    }
    var dealt = damage
    var soak = 0
    if (type != "healed") {
        // Absorb before capping to remaining health, so absorption can't prevent a lethal hit
        soak = absorbed(source, this, type, damage)
        dealt = (damage - soak).coerceAtMost(levels.get(Skill.Constitution))
    }
    if (this is Player) {
        closeInterfaces()
        CombatApi.damage(this, CombatDamage(source, type, dealt, weapon, spell, special, soak))
    } else if (this is NPC) {
        CombatApi.damage(this, CombatDamage(source, type, dealt, weapon, spell, special, soak))
    }
    if (source["debug", false] || this["debug", false]) {
        val player = if (this["debug", false] && this is Player) this else source as Player
        val message = "Damage: $dealt ($type, ${if (weapon.isEmpty()) "unarmed" else weapon.id})"
        player.message(message)
    }
}

/**
 * Amount of [damage] above 200 which [target]s absorption bonus soaks up
 */
private fun absorbed(source: Character, target: Character, type: String, damage: Int): Int {
    if (damage <= 200 || type == "instant_kill" || source["insta_kill", false] || !Settings["combat.damageSoak", true]) {
        return 0
    }
    if (target["nex_siphoning", false]) {
        return 0 // Heals her by all of it
    }
    val style = if (Hit.meleeType(type)) "melee" else type
    return floor((damage - 200) * (target["absorb_$style", 10] / 100.0)).toInt()
}
