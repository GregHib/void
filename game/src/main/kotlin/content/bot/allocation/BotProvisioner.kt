package content.bot.allocation

import com.github.michaelbull.logging.InlineLogger
import content.bot.Bot
import content.bot.behaviour.activity.BotActivity
import content.bot.behaviour.condition.BotEquipmentSetup
import content.bot.behaviour.condition.BotInventorySetup
import content.bot.behaviour.loadout.Loadout
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.behaviour.loadout.addBotItem
import content.bot.behaviour.loadout.botItem
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttack
import content.entity.player.combat.special.specialAttackEnergy
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear

/**
 * Gives spawned role bots the levels and items needed for their [BotRole] so they can start straight away.
 * - Levels come from a [Build] rolled once and kept so re-provisioning (e.g. after death) gives the same levels.
 * - Gear comes from the role activity's loadout (worn), explicit equipment/inventory setup and the kits of any loadouts it swaps to (carried).
 */
class BotProvisioner(private val activity: (String) -> BotActivity?) {
    private val logger = InlineLogger("BotProvisioner")

    /**
     * Give [bot] the [role], rolling a new build.
     */
    fun provision(bot: Bot, role: BotRole, items: List<Pair<String, Int>> = emptyList()) {
        bot.role = role.id
        bot.buildLevels = role.pickBuild()?.roll() ?: emptyMap()
        bot.loadout = null
        restore(bot, role, items)
    }

    /**
     * Re-apply [bot]'s build levels, restore its stats and replace all of its items with the [role]'s kit plus [items].
     */
    fun restore(bot: Bot, role: BotRole, items: List<Pair<String, Int>> = emptyList()) {
        val player = bot.player
        for ((skill, level) in bot.buildLevels) {
            setLevel(player, skill, level)
        }
        val activity = activity(role.activity)
        val loadout = activity?.loadout?.pick(player, any = true, preferred = bot.loadout)
        loadout?.grantLevels(player)
        bot.loadout = loadout?.id

        player.levels.clear(Skill.Constitution)
        player.levels.clear(Skill.Prayer)
        player.specialAttackEnergy = MAX_SPECIAL_ATTACK
        player.specialAttack = false
        player["brew_doses_since_restore"] = 0
        player.stop("just_ate_food")
        if (role.combatStyle != null) {
            player["combat_style"] = role.combatStyle
        }
        setAttackStyles(player, role.combatStyle)

        player.inventory.transaction { clear() }
        player.equipment.transaction { clear() }
        player.inventory.transaction {
            for ((id, amount) in items) {
                addBotItem(id, amount)
            }
        }
        if (loadout != null && !loadout.equip(player)) {
            logger.warn { "Loadout '${loadout.id}' didn't fit for ${player.accountName}." }
        }
        if (activity != null) {
            equipSetup(player, activity)
        }
        if (loadout != null) {
            carrySwaps(player, loadout)
        }
    }

    /**
     * Wielding a weapon picks the attack style last used with its type, so [style] is set for every type which has it.
     * Ranged weapons are used on rapid otherwise, for bots which switch to one.
     */
    private fun setAttackStyles(player: Player, style: String?) {
        for (weapon in Tables.getOrNull("weapon_styles")?.rows().orEmpty()) {
            val styles = weapon.stringList("attack_styles")
            val index = if (style in styles) styles.indexOf(style) else styles.indexOf("rapid")
            if (index > 0) {
                player["attack_style_${weapon.rowId}"] = index
            } else {
                player.clear("attack_style_${weapon.rowId}")
            }
        }
    }

    /**
     * Explicit equipment and inventory setup requirements
     */
    private fun equipSetup(player: Player, activity: BotActivity) {
        for (condition in activity.setup) {
            when (condition) {
                is BotEquipmentSetup -> player.equipment.transaction {
                    for ((slot, item) in condition.items) {
                        val id = item.primaryId ?: continue
                        set(slot.index, botItem(id, item.min ?: 1))
                    }
                }
                is BotInventorySetup -> player.inventory.transaction {
                    for (item in condition.items) {
                        val id = item.primaryId ?: continue
                        addBotItem(id, item.min ?: 1)
                    }
                }
                else -> continue
            }
        }
    }

    /**
     * Carry the kits of the loadouts [loadout] swaps to, starting in [loadout]
     */
    private fun carrySwaps(player: Player, loadout: Loadout) {
        if (loadout.swaps.isEmpty()) {
            return
        }
        player["current_loadout"] = loadout.id
        player["last_loadout_swap_tick"] = -10_000
        for (id in loadout.swaps) {
            if (!LoadoutDefinitions.get(id).carry(player)) {
                logger.warn { "Loadout '$id' didn't fit for ${player.accountName}." }
            }
        }
    }

    private fun setLevel(player: Player, skill: Skill, level: Int) {
        val stored = if (skill == Skill.Constitution) level * 10 else level
        player.experience.set(skill, Level.experience(skill, stored))
        player.levels.set(skill, stored)
    }
}
