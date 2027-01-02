package content.minigame.barbarian_assault

import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.AuditLog
import kotlin.math.ceil

/**
 * Honour points for a wave, everyone gets the team's total and their own role's share again on top
 * https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Earning_Honour_points
 */
class AssaultScore : Script {
    init {
        interfaceOption("Close", "barbarian_assault_results:close") {
            close("barbarian_assault_results")
        }

        interfaceOption("View", "barbarian_assault_results:view_advanced") {
            view(this, advanced = true)
        }

        interfaceOption("View", "barbarian_assault_results:view_simple") {
            view(this, advanced = false)
        }

        interfaceOption("Level up", "barbarian_assault_results:level_up*") {
            val role: String = get("barbarian_assault_result_role") ?: return@interfaceOption
            if (AssaultRewards.levelUp(this, role)) {
                interfaces.sendText("barbarian_assault_results", "simple_total", points(this, role).toString())
                interfaces.sendText("barbarian_assault_results", "role_total", points(this, role).toString())
                showLevelUp(this, role)
            }
        }
    }

    private fun view(player: Player, advanced: Boolean) {
        player.interfaces.sendVisibility("barbarian_assault_results", "advanced", advanced)
        player.interfaces.sendVisibility("barbarian_assault_results", "simple", !advanced)
    }

    companion object {
        // Seen in https://youtu.be/sUtUvVA_Ugw?t=280
        const val MAXIMUM = 500
        private const val QUEEN_POINTS = 80
        private const val QUEEN_OTHER_POINTS = 5
        private const val MAXIMUM_PENALTY = 10
        private const val MAXIMUM_HEALING = 28

        private val OWNERS = mapOf(
            "runners_escaped" to "defender",
            "rangers_killed" to "attacker",
            "fighters_killed" to "attacker",
            "healers_killed" to "healer",
            "runners_killed" to "defender",
            "life_points_healed" to "healer",
            "wrong_poison" to "healer",
            "eggs_collected" to "collector",
            "wrong_attacks" to "attacker",
        )

        fun points(player: Player, role: String): Int = player["barbarian_assault_${role}_points", 0]

        private fun amounts(wave: PenanceWave): Map<String, Int> = mapOf(
            "runners_escaped" to wave.escaped,
            "rangers_killed" to wave.killed("ranger"),
            "fighters_killed" to wave.killed("fighter"),
            "healers_killed" to wave.killed("healer"),
            "runners_killed" to wave.killed("runner"),
            "life_points_healed" to wave.score("life_points_healed"),
            "wrong_poison" to wave.score("wrong_poison"),
            // "If 3 eggs are exploded, it is then only possible to get a max egg count of 57, rather than the usual 60"
            "eggs_collected" to (wave.score("eggs_collected").coerceAtMost(60) - wave.score("eggs_exploded")).coerceAtLeast(0),
            "wrong_attacks" to wave.score("wrong_attacks"),
        )

        /**
         * Penalties are rounded as they are in the wiki's example, where 10 wrong attacks take 9 and "11 or more" the most
         */
        fun worth(row: String, amount: Int): Int = when (row) {
            "runners_escaped" -> -(amount * 3).coerceAtMost(MAXIMUM_PENALTY)
            "rangers_killed", "fighters_killed" -> (amount - 1).coerceAtLeast(0)
            "healers_killed" -> (amount * 0.7).toInt()
            "runners_killed" -> (amount * 1.8).toInt()
            "life_points_healed" -> (amount / 180).coerceAtMost(MAXIMUM_HEALING)
            "wrong_poison" -> -(amount / 4).coerceAtMost(MAXIMUM_PENALTY)
            "eggs_collected" -> (amount / 4.35).toInt()
            "wrong_attacks" -> -ceil(amount / 1.2).toInt().coerceAtMost(MAXIMUM_PENALTY)
            else -> 0
        }

        fun team(wave: PenanceWave): Int = amounts(wave).entries.sumOf { (row, amount) -> worth(row, amount) }

        /**
         * "Individual totals can only go down to 0 (i.e. no negative value)"
         */
        fun individual(wave: PenanceWave, role: String): Int = amounts(wave).entries.filter { OWNERS[it.key] == role }.sumOf { (row, amount) -> worth(row, amount) }.coerceAtLeast(0)

        private fun total(wave: PenanceWave, role: String): Int = if (wave.queenWave) QUEEN_POINTS else (team(wave) + individual(wave, role)).coerceAtLeast(0)

        /**
         * @return whether it went into the player's horn rather than being given as points
         */
        fun reward(player: Player, wave: PenanceWave): Boolean {
            val role = wave.role(player) ?: return false
            val points = total(wave, role)
            AuditLog.event(player, "barbarian_assault_wave", wave.number, role, points)
            if (wave.queenWave) {
                player["penance_queen_killed"] = true
            }
            if (player["barbarian_assault_reward_type", "points"] == "xp") {
                if (PenanceHorn.charge(player, wave.row.int("horn"))) {
                    return true
                }
                // https://youtu.be/6r_1oR4SFFY?t=1272
                player.message("You can't gain any more XP potential on your Penance horn, so you will gain Honour Points instead.")
            }
            add(player, role, points)
            if (wave.queenWave) {
                for (other in AssaultTeam.ROLES) {
                    if (other != role) {
                        add(player, other, QUEEN_OTHER_POINTS)
                    }
                }
            }
            return false
        }

        private fun add(player: Player, role: String, points: Int) {
            val total = points(player, role) + points
            player["barbarian_assault_${role}_points"] = total.coerceAtMost(MAXIMUM)
            if (total >= MAXIMUM) {
                // https://youtu.be/sUtUvVA_Ugw?t=506
                player.message("You have maxed out your ${role.toTitleCase()} Honour Points. You should spend them by talking to the commander.")
            }
        }

        /**
         * The simple breakdown comes up first, with the whole table behind it
         */
        fun show(player: Player, wave: PenanceWave, role: String, xp: Boolean) {
            val id = "barbarian_assault_results"
            player["barbarian_assault_result_role"] = role
            player.open(id)
            player.interfaces.sendText(id, "title", "Wave Complete!")
            player.interfaces.sendVisibility(id, "advanced", false)
            player.interfaces.sendVisibility(id, "simple", !xp && !wave.queenWave)
            player.interfaces.sendVisibility(id, "queen", !xp && wave.queenWave)
            player.interfaces.sendVisibility(id, "potential", xp)
            if (xp) {
                player.interfaces.sendText(id, "potential_amount", "~ ${PenanceHorn.stage(player)} ~")
                return
            }
            if (wave.queenWave) {
                // https://youtu.be/sa6sO8TDJdA?t=288
                val others = listOf("defender", "collector", "attacker", "healer").filter { it != role }.joinToString("") { "$QUEEN_OTHER_POINTS ${it.toTitleCase()} Points<br>" }
                player.interfaces.sendText(id, "queen_reward", "$QUEEN_POINTS ${role.toTitleCase()} Points<br>${others}The option to spend your Honour Points on special armour and gambling options, which you should use before defeating the Penance Queen again.")
                return
            }
            for ((row, amount) in amounts(wave)) {
                val worth = worth(row, amount)
                player.interfaces.sendText(id, row, amount.toString())
                // The minus signs are part of the interface
                player.interfaces.sendText(id, "${row}_team", kotlin.math.abs(worth).toString())
                player.interfaces.sendText(id, "${row}_own", if (OWNERS[row] == role) kotlin.math.abs(worth).toString() else "0")
            }
            val total = total(wave, role)
            player.interfaces.sendText(id, "team_total", team(wave).toString())
            player.interfaces.sendText(id, "own_total", individual(wave, role).toString())
            player.interfaces.sendText(id, "role", role.toTitleCase())
            player.interfaces.sendText(id, "reward", total.toString())
            player.interfaces.sendText(id, "role_total", points(player, role).toString())
            player.interfaces.sendText(id, "simple_role", role.toTitleCase())
            player.interfaces.sendText(id, "simple_reward", total.toString())
            player.interfaces.sendText(id, "simple_total", points(player, role).toString())
            showLevelUp(player, role)
        }

        private fun showLevelUp(player: Player, role: String) {
            val cost = AssaultRewards.cost(player, role)
            player.interfaces.sendVisibility("barbarian_assault_results", "level_up_box", cost != null && points(player, role) >= cost)
        }
    }
}
