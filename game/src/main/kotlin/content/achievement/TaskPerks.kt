package content.achievement

import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.util.concurrent.TimeUnit

/*
 * Benefits of finishing a set of tasks, split into those which need the reward to be worn and those which always work.
 * Source: "Tasks set" page of the RuneScape Wiki, January 2011
 */

/**
 * Whether the reward for a [set] of tasks has been claimed, wherever the item is now
 */
fun Player.hasTaskReward(set: String) = containsVarbit("task_rewards_claimed", set)

/**
 * Level of the task [reward] worn in a [slot], 0 when it isn't
 */
fun Player.taskRewardWorn(reward: String, slot: EquipSlot): Int {
    val id = equipped(slot).id
    return if (id.startsWith(reward)) id.substringAfterLast("_").toInt() else 0
}

/**
 * How much of a daily [perk] has been used since 00:00 UTC
 */
fun Player.dailyPerkUsed(perk: String): Int {
    val used = get("${perk}_daily", 0)
    return if (used / DAY == today()) used % DAY else 0
}

/**
 * Uses [amount] of a [perk] limited to [limit] a day
 */
fun Player.useDailyPerk(perk: String, limit: Int, amount: Int = 1): Boolean {
    val used = dailyPerkUsed(perk) + amount
    if (used > limit) {
        return false
    }
    set("${perk}_daily", today() * DAY + used)
    return true
}

/**
 * Farming [experience] with 10% extra from the patches north of Port Sarim when wearing the second Falador shield or better
 */
fun Player.farmingExp(patch: String, experience: Double) {
    val boosted = "_falador" in patch && !patch.startsWith("farming_tree_patch") && taskRewardWorn("falador_shield", EquipSlot.Shield) >= 2
    exp(Skill.Farming, if (boosted) experience * 1.1 else experience)
}

/**
 * Success [chances] of thieving, raised by an Ardougne cloak of at least [level] in Ardougne or by the third anywhere
 */
fun Player.ardougneCloakChances(chances: IntRange, level: Int): IntRange {
    val worn = taskRewardWorn("ardougne_cloak", EquipSlot.Cape)
    if (worn < 3 && (worn < level || tile !in Areas["ardougne"])) {
        return chances
    }
    // TODO increase is unknown
    return (chances.first * 11 / 10).coerceAtMost(255)..(chances.last * 11 / 10).coerceAtMost(255)
}

/**
 * Boat fare to and from Karamja, halved by finishing the easy tasks
 */
val Player.karamjaFare: Int
    get() = if (hasTaskReward("karamja_easy")) 15 else 30

private fun today() = TimeUnit.SECONDS.toDays(epochSeconds().toLong()).toInt()

/**
 * The day and the amount used on it are kept in one number
 */
private const val DAY = 1000
