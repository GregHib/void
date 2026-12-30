package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.condition.Condition
import content.entity.combat.target
import content.entity.effect.frozen
import content.entity.player.combat.special.specialAttack
import content.entity.player.combat.special.specialAttackEnergy
import content.skill.magic.spell.spellBook
import content.skill.melee.weapon.weapon
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Queues the special attack of the weapon being worn, swapping to [weapon] first if it's set and back to [fallback] after,
 * or without one to whatever was worn before.
 * With no [weapon] any wielded weapon with a special attack is used once the bot has the energy for it and is fighting,
 * on a [chance] out of 100 each time it's checked so bots don't all fire the instant they can.
 */
data class BotSpecAttack(
    val weapon: String = "",
    val fallback: String = "",
    val minEnergy: Int = 250,
    val condition: Condition? = null,
    val chance: Int = 100,
) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (weapon.isEmpty()) {
            return wielded(player)
        }
        val worn = player.equipped(EquipSlot.Weapon).id
        val queued = player.specialAttack
        val sameWeapon = weapon == fallback
        val main = fallback.ifEmpty { player["spec_attack_main_weapon", ""] }

        if (!sameWeapon && worn == weapon && !queued) {
            if (equipFromInventory(bot, world, main)) {
                // Changing weapon clears the spell
                ensureAutocast(player, player["spec_attack_main_spell"], player.spellBook)
                // Two-handed weapons take it off
                val shield = player["spec_attack_main_shield", ""]
                if (shield.isNotEmpty() && player.equipped(EquipSlot.Shield).isEmpty()) {
                    equipFromInventory(bot, world, shield)
                }
            }
            return BehaviourState.Success
        }

        if (outOfReach(player)) {
            // Otherwise they'd stand there with the wrong weapon until the freeze is over
            if (queued && worn == weapon) player.specialAttack = false
            return BehaviourState.Success
        }
        if (queued) return BehaviourState.Success
        if (condition != null && !condition.check(player)) return BehaviourState.Success
        if (player.specialAttackEnergy < maxOf(minEnergy, ItemDefinitions.get(weapon)["special_energy", 0])) return BehaviourState.Success

        if (worn == weapon) {
            player.specialAttack = true
        } else if (fallback.isEmpty() || worn == fallback) {
            val shield = player.equipped(EquipSlot.Shield).id
            val spell = if (player["autocast", 0] == 0) null else player.get<String>("autocast_spell")
            // There might not be room for the shield a two-handed weapon takes off
            if (equipFromInventory(bot, world, weapon) && player.equipped(EquipSlot.Weapon).id == weapon) {
                player["spec_attack_main_weapon"] = worn
                player["spec_attack_main_shield"] = shield
                if (spell == null) player.clear("spec_attack_main_spell") else player["spec_attack_main_spell"] = spell
                player.specialAttack = true
            }
        }
        return BehaviourState.Success
    }

    /**
     * Whether [weapon] is for melee while [player] is frozen where they can't get next to their target
     */
    private fun outOfReach(player: Player): Boolean {
        val target = player.combatTarget() ?: return false
        return player.frozen && player.tile.distanceTo(target.tile) > 1 && ItemDefinitions.get(weapon)["attack_range", 1] <= 1
    }

    private fun wielded(player: Player): BehaviourState {
        if (player.specialAttack || player.target == null) return BehaviourState.Success
        if (condition != null && !condition.check(player)) return BehaviourState.Success
        val cost: Int = player.weapon.def.getOrNull("special_energy") ?: return BehaviourState.Success
        if (player.specialAttackEnergy < cost) return BehaviourState.Success
        if (chance < 100 && random.nextInt(100) >= chance) return BehaviourState.Success
        player.specialAttack = true
        return BehaviourState.Success
    }

    private fun equipFromInventory(bot: Bot, world: BotWorld, itemId: String): Boolean {
        val player = bot.player
        val inv = player.inventory
        var invSlot = -1
        var invItemId = -1
        for (index in inv.indices) {
            val item = inv[index]
            if (item.id == itemId) {
                invSlot = index
                invItemId = item.def.id
                break
            }
        }
        if (invSlot == -1) return false
        val componentDef = InterfaceDefinitions.getComponent("inventory", "inventory") ?: return false
        val componentId = InterfaceDefinitions.getComponentId("inventory", "inventory") ?: return false
        val options = componentDef.options ?: componentDef.getOrNull("options") ?: emptyArray()
        var optionIndex = options.indexOf("Equip")
        if (optionIndex == -1) optionIndex = options.indexOf("Wield")
        if (optionIndex == -1) return false
        val interfaceDef = InterfaceDefinitions.getOrNull("inventory") ?: return false
        return world.execute(
            player,
            InteractInterface(
                interfaceId = interfaceDef.id,
                componentId = componentId,
                itemId = invItemId,
                itemSlot = invSlot,
                option = optionIndex,
            ),
        )
    }
}
