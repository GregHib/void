package content.minigame.soul_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Spending Zeal on experience, charms, Slayer pets and gambles
 * https://runescape.wiki/w/Soul_Wars/Rewards?oldid=4462228
 */
class SoulWarsRewards(val drops: DropTables) : Script {
    init {
        npcOperate("Rewards", "nomad_soul_wars,zimberfizz") {
            open("soul_wars_rewards")
        }

        interfaceOpened("soul_wars_rewards") {
            sendVariable("zeal")
        }

        interfaceOption("Value", "soul_wars_rewards:*") {
            value(it.component)
        }

        interfaceOption("Buy", "soul_wars_rewards:*") {
            val reward = it.component
            val row = Rows.getOrNull("soul_wars_rewards.$reward")
            when {
                reward == "gamble" -> gamble()
                row == null -> return@interfaceOption
                row.itemOrNull("trophy") != null -> buyPet(row)
                else -> buyCharms(row)
            }
        }

        interfaceOption("Buy-1", "soul_wars_rewards:*") {
            buyExperience(it.component, 1)
        }

        interfaceOption("Buy-10", "soul_wars_rewards:*") {
            buyExperience(it.component, 10)
        }

        interfaceOption("Buy-100", "soul_wars_rewards:*") {
            buyExperience(it.component, 100)
        }
    }

    /**
     * Wording from the day of release: https://youtu.be/aDI2SuK_SaI?t=198
     * Only the end of the pet and gamble lines can be read there, "You can" is assumed
     */
    private fun Player.value(reward: String) {
        if (reward == "gamble") {
            message("You can buy a random item for $GAMBLE_COST Zeal.")
            return
        }
        val row = Rows.getOrNull("soul_wars_rewards.$reward") ?: return
        val skill = row.skillOrNull("skill")
        val item = ItemDefinitions.get(row.itemOrNull("item") ?: "").name.lowercase()
        val trophy = row.itemOrNull("trophy")
        val cost = row.int("cost")
        when {
            skill != null -> message("You can get ${experience(skill, row.int("rate"))} ${skill.name} experience for every Zeal you spend.")
            trophy != null -> message("You can trade ${ItemDefinitions.get(trophy).name.lowercase().an()} and $cost Zeal for ${item.an()} pet.")
            else -> message("For $cost Zeal, you can buy ${charms(row)} ${item}s.")
        }
    }

    /**
     * Buying 100 at once gives a tenth more experience, and a level gained part way through raises the rest
     */
    private fun Player.buyExperience(reward: String, amount: Int) {
        val row = Rows.getOrNull("soul_wars_rewards.$reward") ?: return
        val skill = row.skillOrNull("skill") ?: return
        if (get("zeal", 0) < amount) {
            // https://youtu.be/Hobd2pkUu_4?t=527
            message("You do not have enough Zeal points for that.")
            return
        }
        if (experience(skill, row.int("rate")) <= 0) {
            message("You need a ${skill.name} level of 25 to exchange Zeal for experience.")
            return
        }
        dec("zeal", amount)
        var total = 0.0
        repeat(amount) {
            val experience = experience(skill, row.int("rate"))
            total += if (amount == 100) experience * 1.1 else experience.toDouble()
            exp(skill, if (amount == 100) experience * 1.1 else experience.toDouble())
        }
        // https://youtu.be/RZ_myxfDmAE?t=70
        message("You spend $amount Zeal and receive ${total.toInt()} ${skill.name} experience in return.")
    }

    private fun Player.experience(skill: Skill, rate: Int): Int {
        // Constitution is counted in life points
        val level = if (skill == Skill.Constitution) levels.getMax(skill) / 10 else levels.getMax(skill)
        return when {
            level < 25 -> 0
            skill != Skill.Slayer -> level * level / 600 * rate
            level < 30 -> (6.7 * 1.1052.pow(level)).roundToInt()
            else -> (0.002848 * level * level + 0.14 * ln(level.toDouble())).roundToInt() * rate
        }
    }

    private fun Player.buyCharms(row: RowDefinition) {
        val amount = charms(row)
        if (amount <= 0) {
            // https://youtu.be/TXH4fi6UkFs?t=86
            message("Your combat stats are not high enough to purchase this item.")
            return
        }
        val cost = row.int("cost")
        if (get("zeal", 0) < cost) {
            message("You do not have enough Zeal points for that.")
            return
        }
        if (!inventory.add(row.item("item"), amount)) {
            message("You don't have enough inventory space.")
            return
        }
        dec("zeal", cost)
    }

    /**
     * The number of charms in a bundle for the player's combat level
     */
    private fun Player.charms(row: RowDefinition): Int {
        val band = CHARM_LEVELS.indexOfLast { combatLevel >= it }
        if (band == -1) {
            return 0
        }
        return row.intList("amounts")[band]
    }

    private fun Player.buyPet(row: RowDefinition) {
        val cost = row.int("cost")
        val pet = row.item("item")
        val trophy = listOf(row.item("trophy"), row.item("stuffed")).firstOrNull { inventory.contains(it) }
        if (trophy == null || get("zeal", 0) < cost) {
            message("You need a ${ItemDefinitions.get(row.item("trophy")).name.lowercase()} and $cost Zeal to buy a ${ItemDefinitions.get(pet).name.lowercase()}.")
            return
        }
        inventory.transaction {
            remove(trophy)
            add(pet)
        }
        if (inventory.transaction.error != TransactionError.None) {
            return
        }
        dec("zeal", cost)
    }

    private fun Player.gamble() {
        if (get("zeal", 0) < GAMBLE_COST) {
            message("You do not have enough Zeal points for that.")
            return
        }
        val items = drops.getValue("soul_wars_gamble_drop_table").roll(player = this).map { it.toItem() }
        inventory.transaction {
            for (item in items) {
                add(item.id, item.amount)
            }
        }
        if (inventory.transaction.error != TransactionError.None) {
            message("You don't have enough inventory space.")
            return
        }
        dec("zeal", GAMBLE_COST)
        // https://youtu.be/uxe2a9vgi8Y?t=21
        message("You gamble $GAMBLE_COST Zeal and receive: ${items.joinToString { "${it.amount} ${named(it)}" }}.")
    }

    private fun named(item: Item): String {
        val name = item.def.name.lowercase()
        return if (name.last().isLetter()) name.plural(item.amount) else name
    }

    companion object {
        private const val GAMBLE_COST = 2

        /**
         * Combat levels at which the charm bundles grow, fitted to what players reported in early 2009.
         * The reports don't agree on whether Summoning counts, and none pin down 30 or 50.
         */
        private val CHARM_LEVELS = listOf(15, 30, 50, 68, 85, 100, 111, 125, 136)
    }
}
