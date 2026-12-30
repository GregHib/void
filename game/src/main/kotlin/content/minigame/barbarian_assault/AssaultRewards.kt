package content.minigame.barbarian_assault

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.random

/**
 * Commander Connad's rewards
 * https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915
 */
class AssaultRewards(val drops: DropTables) : Script {
    init {
        interfaceOption("Close", "barbarian_assault_rewards:close") {
            close("barbarian_assault_rewards")
        }

        npcOperate("Get-rewards", "commander_connad_barbarian_outpost") {
            if (get("barbarian_assault_tutorial", 0) <= AssaultTutorial.SECTIONS) {
                // https://runescape.wiki/w/Transcript:Commander_Connad
                message("You can't claim any rewards until you have completed the tutorial. Go and see Captain Cain.")
                return@npcOperate
            }
            open("barbarian_assault_rewards")
        }

        interfaceOpened("barbarian_assault_rewards") {
            // The roles tab is the one marked as open
            interfaces.sendVisibility("barbarian_assault_rewards", "armour", false)
            interfaces.sendVisibility("barbarian_assault_rewards", "roles", true)
            // Read by the script which fills in the shop
            for (role in AssaultTeam.ROLES) {
                sendVariable("barbarian_assault_${role}_level")
                sendVariable("barbarian_assault_${role}_points")
            }
        }

        interfaceOption("Buy", "barbarian_assault_rewards:*") {
            val reward = it.component
            when {
                reward.endsWith("_level") -> {
                    if (levelUp(this, reward.removeSuffix("_level"))) {
                        open("barbarian_assault_rewards")
                    }
                }
                reward.startsWith("gamble_") -> gamble(reward.removePrefix("gamble_"))
                reward.startsWith("paint_") -> EggPaint.buy(this, reward.removePrefix("paint_"))
                reward == "penance_horn" -> claimHorn()
                reward == "penance_master_horn" -> upgradeHorn()
                reward == "penance_master_trident" -> upgradeTrident()
                reward == "granite_body" -> buyGranite()
                else -> buy(reward)
            }
        }
    }

    private fun Player.buy(reward: String) {
        val row = Rows.getOrNull("barbarian_assault_rewards.$reward") ?: return
        val points = row.int("points")
        // TODO proper messages
        if (AssaultTeam.ROLES.any { AssaultScore.points(this, it) < points }) {
            message("You need $points Honour Points in every role for that.")
            return
        }
        if (row.bool("queen") && !queenKilled()) {
            return
        }
        if (!inventory.add(row.item("item"))) {
            inventoryFull()
            return
        }
        for (role in AssaultTeam.ROLES) {
            dec("barbarian_assault_${role}_points", points)
        }
        if (row.bool("queen")) {
            set("penance_queen_killed", false)
        }
        AuditLog.event(this, "barbarian_assault_reward", reward, points)
    }

    /**
     * "Each time the player wants one of these items, he or she must kill the queen once. The kills do not stack"
     */
    private fun Player.queenKilled(): Boolean {
        if (get("penance_queen_killed", false)) {
            return true
        }
        message("You need to defeat the Penance Queen before you can have that.") // TODO proper message
        return false
    }

    private fun Player.buyGranite() {
        if (!queenKilled()) {
            return
        }
        inventory.transaction {
            remove("coins", GRANITE_COST)
            add("granite_body")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> set("penance_queen_killed", false)
            is TransactionError.Full -> inventoryFull()
            else -> message("You don't have enough coins.")
        }
    }

    private suspend fun Player.claimHorn() {
        if (ownsItem("penance_horn") || ownsItem("penance_master_horn")) {
            message("You already have a Penance horn.") // TODO proper message
            return
        }
        if (!inventory.add("penance_horn")) {
            inventoryFull()
            return
        }
        closeMenu()
        // https://youtu.be/jeW-e2e-wmE?t=34
        npc<Neutral>("commander_connad_barbarian_outpost", "Here you go. Would you like me to explain how to use it to gain XP?")
        if (choice(listOf("Yes, please.", "No thanks.")) == 1) {
            // TODO proper message, this is from the manual
            npc<Neutral>("commander_connad_barbarian_outpost", "Set the switch in the waiting rooms to XP and your horn will charge up as you play. Wield it to gain double XP from Mining, burning logs and completing agility courses.")
        }
    }

    private fun Player.upgradeHorn() {
        // TODO proper messages
        if (AssaultTeam.ROLES.none { assaultLevel(it) == 5 }) {
            message("You need to have reached level 5 in one of the roles.")
            return
        }
        if (!inventory.contains("penance_horn")) {
            // One which has been lost is replaced as it was
            if (ownsItem("penance_horn") || ownsItem("penance_master_horn")) {
                message("You need to have your Penance horn with you.")
            } else if (!inventory.add("penance_master_horn")) {
                inventoryFull()
            }
            return
        }
        inventory.replace("penance_horn", "penance_master_horn")
    }

    private fun Player.upgradeTrident() {
        if (!inventory.contains("penance_trident")) {
            message("You need to have a Penance trident with you.") // TODO proper message
            return
        }
        if (!has(Skill.Attack, 70, message = true)) {
            return
        }
        inventory.replace("penance_trident", "penance_master_trident")
    }

    /**
     * Wording from https://youtu.be/Amux7DEN-jU?t=44
     */
    private suspend fun Player.gamble(size: String) {
        val cost = GAMBLES.getValue(size)
        val role = spend(this, cost) ?: return
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        val prize = drops.getValue("barbarian_assault_${size}_gamble_drop_table").roll(player = this).firstOrNull()?.toItem() ?: return
        inventory.transaction { add(prize.id, prize.amount) }
        if (inventory.transaction.error != TransactionError.None) {
            inventoryFull()
            return
        }
        dec("barbarian_assault_${role}_points", cost)
        AuditLog.event(this, "barbarian_assault_gamble", size, prize)
        closeMenu()
        npc<Neutral>("commander_connad_barbarian_outpost", "Gamble, you say? Let me take something from my big bag of prizes!")
        val lines = SPIEL.random(random)
        for (line in lines) {
            npc<Neutral>("commander_connad_barbarian_outpost", line)
        }
        item(prize.id, "${prize.def.name}${if (prize.amount > 1) " (x ${prize.amount})" else ""}!")
    }

    companion object {
        private const val GRANITE_COST = 95_000
        private val LEVELS = intArrayOf(200, 300, 400, 500)
        private val GAMBLES = mapOf("low" to 10, "medium" to 20, "high" to 30)
        private val SPIEL = listOf(
            listOf("Let's see...", "Got something.", "You've won..."),
            listOf("Okay, here we go...", "I've got my hand on something!", "Hmmm, it's..."),
            listOf("What will I find?", "Ah, found something!", "You've got..."),
        )

        /**
         * What the next level costs, or null for those who have mastered the role
         */
        fun cost(player: Player, role: String): Int? = LEVELS.getOrNull(player.assaultLevel(role) - 1)

        fun levelUp(player: Player, role: String): Boolean {
            // TODO proper messages
            val cost = cost(player, role)
            if (cost == null) {
                player.message("You have already mastered that role.")
                return false
            }
            if (AssaultScore.points(player, role) < cost) {
                player.message("You need $cost ${role.toTitleCase()} Honour Points for that.")
                return false
            }
            player.dec("barbarian_assault_${role}_points", cost)
            player["barbarian_assault_${role}_level"] = player.assaultLevel(role) + 1
            player.message("You're now a level ${player.assaultLevel(role)} ${role.toTitleCase()}.") // https://youtu.be/E_B9fD_HjD4?t=236
            return true
        }

        /**
         * Asks which role to take [cost] points from
         */
        suspend fun spend(player: Player, cost: Int, title: String = "Which Points"): String? {
            if (AssaultTeam.ROLES.none { AssaultScore.points(player, it) >= cost }) {
                player.message("You need $cost Honour Points in one of the roles for that.") // TODO proper message
                return null
            }
            val options = AssaultTeam.ROLES.map { "${it.toTitleCase()} Honour Points (got ${AssaultScore.points(player, it)})" }
            val role = AssaultTeam.ROLES[player.choice(options, "$title would you like to spend? ($cost points)") - 1]
            if (AssaultScore.points(player, role) < cost) {
                player.message("You don't have enough ${role.toTitleCase()} Honour Points.") // TODO proper message
                return null
            }
            return role
        }
    }
}
