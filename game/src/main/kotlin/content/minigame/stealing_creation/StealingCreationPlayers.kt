package content.minigame.stealing_creation

import content.entity.combat.inCombat
import content.entity.player.dialogue.type.intEntry
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import content.minigame.stealing_creation.StealingCreation.Companion.safe
import content.minigame.stealing_creation.StealingCreation.Companion.team
import content.social.trade.offer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.moveAll
import world.gregs.voidps.engine.inv.moveToLimit
import world.gregs.voidps.type.random

/**
 * Stealing from the other team and handing items to team-mates
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Pickpocketing
 */
class StealingCreationPlayers : Script {

    init {
        playerOperate("Pickpocket") { (target) ->
            pickpocket(target)
        }

        playerOperate("Give-to") { (target) ->
            if (sameTeam(this, target)) {
                openGive(target)
            } else if (controller(this) != null) {
                message("You can only give items to players on your team.")
            }
        }

        interfaceOption(id = "trade_side:offer") { (item, _, option) ->
            if (menu != "stealing_creation_trade") {
                return@interfaceOption
            }
            val amount = when (option) {
                "Offer" -> 1
                "Offer-5" -> 5
                "Offer-10" -> 10
                "Offer-All" -> Int.MAX_VALUE
                "Offer-X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            inventory.moveToLimit(item.id, amount, offer)
        }

        interfaceOption(id = "stealing_creation_trade:offer_options") { (item, _, option) ->
            val amount = when (option) {
                "Remove" -> 1
                "Remove-5" -> 5
                "Remove-10" -> 10
                "Remove-All" -> Int.MAX_VALUE
                "Remove-X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            offer.moveToLimit(item.id, amount, inventory)
        }

        interfaceOption("Accept", "stealing_creation_trade:accept") {
            val target: Player = get("stealing_creation_give_target") ?: return@interfaceOption
            if (!sameTeam(this, target)) {
                close("stealing_creation_trade")
                return@interfaceOption
            }
            val items = offer.items.filter { it.isNotEmpty() }
            if (!offer.moveAll(target.inventory)) {
                message("They don't have enough inventory space.") // TODO proper message
                return@interfaceOption
            }
            if (items.isNotEmpty()) {
                message("You give the ${if (items.sumOf { it.amount } > 1) "items" else "item"} to ${target.name}.")
                target.message("$name has given you an item.")
            }
            close("stealing_creation_trade")
        }

        interfaceOption("Decline", "stealing_creation_trade:decline") {
            close("stealing_creation_trade")
        }

        interfaceClosed("stealing_creation_trade") {
            clear("stealing_creation_give_target")
            offer.moveAll(inventory)
            interfaces.close("trade_side")
            interfaces.open("inventory")
        }

        itemOnPlayerOperate("*_class_*,*_stealing_creation_*,elemental_rune,catalytic_rune,clay_deposit_scroll") { (target, _, item) ->
            if (!sameTeam(this, target)) {
                if (controller(this) != null) {
                    message("You can only give items to players on your team.")
                }
                return@itemOnPlayerOperate
            }
            if (inventory.moveToLimit(item.id, item.amount, target.inventory) <= 0) {
                message("They don't have enough inventory space.") // TODO proper message
                return@itemOnPlayerOperate
            }
            message("You give the ${if (item.amount > 1) "items" else "item"} to ${target.name}.")
            target.message("$name has given you an item.")
        }

        combatAttack { attack ->
            val target = attack.target as? Player ?: return@combatAttack
            if (attack.damage <= 0 || controller(this) == null || controller(this) != controller(target)) {
                return@combatAttack
            }
            // 5 points per hitpoint of damage, life points are ten times hitpoints
            inc("stealing_creation_damage", attack.damage / 2)
        }
    }

    /**
     * One-way trade screen, offered items go to the team-mate on accept
     */
    private fun Player.openGive(target: Player) {
        set("stealing_creation_give_target", target)
        open("stealing_creation_trade")
        interfaces.close("inventory")
        interfaces.open("trade_side")
        interfaces.sendText("stealing_creation_trade", "title", "Giving items to: ${target.name}")
        interfaces.sendText("stealing_creation_trade", "name", target.name)
        interfaces.sendText("stealing_creation_trade", "slots", "has ${target.inventory.spaces} free inventory slots.")
        interfaceOptions.send("stealing_creation_trade", "offer_options")
        interfaceOptions.unlockAll("stealing_creation_trade", "offer_options", 0 until 28)
        interfaceOptions.send("trade_side", "offer")
        interfaceOptions.unlockAll("trade_side", "offer", 0 until 28)
    }

    private fun sameTeam(player: Player, target: Player): Boolean {
        val team = team(player) ?: return false
        return controller(player) == controller(target) && team(target) == team
    }

    /**
     * Takes a whole stack of one random item, can fail and is refused against much better thieves, but never stuns
     */
    private suspend fun Player.pickpocket(target: Player) {
        val team = team(this) ?: return
        val enemy = team(target)
        if (enemy == team) {
            message("You can't pickpocket players on your team!")
            return
        }
        if (enemy == null || controller(this) != controller(target)) {
            return
        }
        // Admins can spawn items, so one wandering into a game must never be a source of loot
        if (target.isAdmin()) {
            message("You can't pickpocket that player.")
            return
        }
        if (inCombat || target.inCombat) {
            message("You can't pickpocket during combat.")
            return
        }
        // Somebody hiding can rob a passer-by, but can't be found to be robbed
        if (target["stealing_creation_fog", false]) {
            message("You can't see your target through the fog.") // TODO proper message
            return
        }
        if (target.hasClock("stealing_creation_kiln_protection")) {
            message("The power of the creation kiln is protecting the player.")
            return
        }
        if (safe(target)) {
            message("You can't seem to access ${target.name}'s pockets. ${if (target.male) "He" else "She"} seems to be doing an action that prevents you reaching them.")
            return
        }
        if (inventory.isFull()) {
            message("You don't have enough space in your inventory to steal from your target.")
            return
        }
        if (target.levels.get(Skill.Thieving) > levels.get(Skill.Thieving) + THIEVING_GAP) {
            message("You need a Thieving level within $THIEVING_GAP levels of your target's to pickpocket them.") // TODO proper message
            return
        }
        face(target)
        message("You attempt to pick ${target.name}'s pocket.")
        anim("pick_pocket")
        delay(2)
        // The target may have reached safety, or the thief been attacked, while reaching for their pocket
        if (inCombat || target.inCombat || target.hasClock("stealing_creation_kiln_protection") || safe(target) || target["stealing_creation_fog", false] || controller(this) != controller(target)) {
            return
        }
        // Easiest against somebody twenty levels below and hardest against somebody twenty above, the rates themselves are a guess
        val gap = (levels.get(Skill.Thieving) - target.levels.get(Skill.Thieving)).coerceIn(-THIEVING_GAP, THIEVING_GAP)
        if (!Level.success(1 + (gap + THIEVING_GAP) * 98 / (THIEVING_GAP * 2), PICKPOCKET_CHANCE)) {
            message("You fail to pick ${target.name}'s pocket.")
            return
        }
        val item = target.inventory.items.filter { it.isNotEmpty() }.randomOrNull(random)
        if (item == null) {
            message("${target.name} doesn't seem to have anything in ${if (target.male) "his" else "her"} pockets.")
            return
        }
        if (target.inventory.moveToLimit(item.id, item.amount, inventory) == 0) {
            message("You don't have enough space in your inventory to steal from your target.")
            return
        }
        message("You pick ${target.name}'s pocket.")
        message("You have successfully pickpocketed an item from ${target.name}'s pockets!")
        target.message("You have been pickpocketed by $name!")
    }

    companion object {
        private const val THIEVING_GAP = 20
        private val PICKPOCKET_CHANCE = 100..250
    }
}
