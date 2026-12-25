package content.entity.combat.hit

import content.entity.combat.damageDealers
import content.skill.melee.weapon.Weapon
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.flagHits
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.login.protocol.visual.update.HitSplat
import kotlin.collections.set
import kotlin.math.floor

class CombatHitsplats : Script {

    init {
        combatDamage(handler = ::hit)
        npcCombatDamage(handler = ::hit)
    }

    fun hit(target: Character, it: CombatDamage) {
        var (source, type, damage, _, spell, _) = it
        // Everything landing while Nex siphons heals her, even misses are purple
        // https://youtu.be/K4wxNdm3NK8?t=220
        val siphoned = target["nex_siphoning", false]
        if (type == "healed" || siphoned && damage > 0) {
            val actual = target.levels.restore(Skill.Constitution, damage)
            if (actual > 0) {
                target.hit(
                    source = source,
                    amount = actual,
                    mark = HitSplat.Mark.Healed,
                )
            }
        } else if (damage < 0 || target["god_mode", false]) {
            target.hit(
                source = source,
                amount = 0,
                mark = if (siphoned) HitSplat.Mark.Healed else HitSplat.Mark.Missed,
            )
        } else {
            if (type == "magic" && Tables.intOrNull("spells.$spell.max_hit") == -1) {
                return
            }
            var soak = 0
            if (type != "instant_kill" && !source["insta_kill", false] && Settings["combat.damageSoak", true] && damage > 200) {
                val percent = target["absorb_$type", 10] / 100.0
                soak = floor((damage - 200) * percent).toInt()
                damage -= soak
            }
            if (Settings["combat.showSoak", true] || soak <= 0) {
                soak = -1
            }
            val dealers = target.damageDealers
            dealers[source] = dealers.getOrDefault(source, 0) + damage
            val maxHit = source["max_hit", 0]
            val mark = if (siphoned) HitSplat.Mark.Healed else Weapon.mark(type)
            val critical = mark.id < 3 && damage > 10 && maxHit > 0 && damage > (maxHit * 0.9)
            target.hit(
                source = source,
                amount = damage,
                mark = mark,
                critical = critical,
                soak = soak,
            )
            target.levels.drain(Skill.Constitution, damage)
        }
    }

    fun Character.hit(source: Character, amount: Int, mark: HitSplat.Mark, delay: Int = 0, critical: Boolean = false, soak: Int = -1) {
        // Healing is applied before the hitsplat, damage after
        val change = if (mark == HitSplat.Mark.Healed) 0 else amount
        val after = (levels.get(Skill.Constitution) - change).coerceAtLeast(0)
        val percentage = levels.getPercent(Skill.Constitution, after, 255.0).toInt()
        val sourceIndex = when {
            this is NPC && ownerIndex != -1 -> ownerIndex
            source is NPC -> source.ownerIndex.takeIf { it != -1 } ?: -source.index
            else -> source.index
        }
        visuals.hits.add(HitSplat(amount, mark, percentage, delay, critical, sourceIndex, soak))
        flagHits()
    }
}
