package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.battleOver
import content.minigame.conquest.ConquestBoard.Companion.addCommandPoints
import content.minigame.conquest.ConquestBoard.Companion.clearHighlights
import content.minigame.conquest.ConquestBoard.Companion.commanders
import content.minigame.conquest.ConquestBoard.Companion.damageTroop
import content.minigame.conquest.ConquestBoard.Companion.enemiesInRange
import content.minigame.conquest.ConquestBoard.Companion.highlight
import content.minigame.conquest.ConquestBoard.Companion.highlightMoves
import content.minigame.conquest.ConquestBoard.Companion.opponent
import content.minigame.conquest.ConquestBoard.Companion.opposite
import content.minigame.conquest.ConquestBoard.Companion.selectedTroop
import content.minigame.conquest.ConquestBoard.Companion.setSide
import content.minigame.conquest.ConquestBoard.Companion.showTroopDetails
import content.minigame.conquest.ConquestBoard.Companion.sideInt
import content.minigame.conquest.ConquestBoard.Companion.sidePlayer
import content.minigame.conquest.ConquestBoard.Companion.sideString
import content.minigame.conquest.ConquestBoard.Companion.troops
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue

/**
 * Commands are one-off effects cast on a troop (or nothing for Winds of Fate) during a side's turn, paid for with Command points.
 * Each side's points and cooldowns are kept with [ConquestBoard.setSide], effects on the troops affected.
 */
class ConquestCommands : Script {

    init {
        onNPCApproach("conquest_commands:command_*", "conq_*_friendly,conq_*_enemy") { (target, id) ->
            if (contains("conquest_battle")) {
                cast(get("conquest_command_${id.substringAfterLast("_")}", "none"), target)
            }
        }

        interfaceOption("Cast", "conquest_commands:command_*") {
            if (contains("conquest_battle")) {
                cast(get("conquest_command_${it.component.substringAfterLast("_")}", "none"), null)
            }
        }

        variableSet("conquest_turn") { _, _, _ ->
            val side: String = get("conquest_current_team", "dark")
            // Each player looks after their own side, and the other when nobody else commands it
            if (contains("conquest_battle") && !contains("conquest_returning") && (side == get("conquest_team", "dark") || opponent() == null)) {
                upkeep(side)
            }
        }
    }

    private fun Player.cast(command: String, target: NPC?) {
        val team: String = get("conquest_team", "dark")
        if (command == "none") {
            return
        }
        if (get("conquest_busy", false)) {
            return
        }
        if (get("conquest_current_team", "dark") != team) {
            message("It is not currently your turn.")
            return
        }
        val error = commandError(team, command, target)
        if (error != null) {
            message(error)
            // TODO sound rs3 conq_wrong_click_01
            return
        }
        useCommand(team, command, target)
    }

    /**
     * Start of [side]'s turn: Commands cool down, Command points are awarded and effects lasting "until the start of your next turn" end.
     * Chastise lasts for the opponent's whole turn so ends at the start of the chastiser's.
     */
    private fun Player.upkeep(side: String) {
        for (slot in 1..4) {
            val command = sideString(side, "command_$slot")
            if (command != "none") {
                setSide(side, "cooldown_$command", (sideInt(side, "cooldown_$command") - 1).coerceAtLeast(0))
            }
        }
        // No points are awarded on the very first turn of a Conquest
        if (get("conquest_turn", 0) > 1) {
            addCommandPoints(side, TURN_POINTS)
        }
        for (troop in troops()) {
            if (troop["conquest_side", ""] == side) {
                expire(troop)
            } else {
                troop.clear("conquest_chastised")
            }
        }
        // Not all of the cooldown varcs refresh the commands panel (cs2 429) but the points do
        sidePlayer(side)?.sendVariable("conquest_command_points")
    }

    private fun expire(troop: NPC) {
        if (troop.remove<Boolean>("conquest_battle_cry") == true) {
            troop["conquest_damage"] = troop["conquest_damage", 0] - BATTLE_CRY_BONUS
        }
        troop.clear("conquest_stoicism")
        troop.clear("conquest_vigilance")
        troop.clear("conquest_shield_wall")
        troop.clear("conquest_charge")
        val max = Rows.get("conquest_troops.${troop.id}").int("health")
        troop["conquest_max_health"] = max
        // Guessed, the bonus health is lost first
        troop["conquest_health"] = troop["conquest_health", 0].coerceAtMost(max)
    }

    companion object {
        private const val TURN_POINTS = 25
        private const val BATTLE_CRY_BONUS = 200
        private const val STOICISM_BONUS = 400
        private const val BOMBARD_DAMAGE = 100

        /**
         * @return why [side] can't cast [command] on [target], or null if they can
         */
        fun Player.commandError(side: String, command: String, target: NPC?): String? {
            val row = Rows.get("conquest_commands.$command")
            val friendly = target != null && target["conquest_side", ""] == side
            return when {
                // Wording of the first four and the last is guessed
                sideInt(side, "cooldown_$command") > 0 -> "That Command can't be used again yet."
                sideInt(side, "command_points") < row.int("cost") -> "You don't have enough Command points to use that Command."
                row.string("target") == "none" && target != null -> "That Command doesn't need a target."
                row.string("target") != "none" && (target == null || target["conquest_health", 0] <= 0) -> "That Command needs to be used on a troop."
                row.string("target") == "friendly" && !friendly -> "You cannot use ${row.string("name")} on an enemy troop."
                row.string("target") == "enemy" && friendly -> "You cannot use ${row.string("name")} on one of your own troops."
                command == "charge" && get("conquest_phase", "selection") != "selection" && get("conquest_phase", "selection") != "movement" && side == get("conquest_team", "dark") ->
                    "You have already completed the Movement phase for this turn, so there is no need to use Charge."
                command == "winds_of_fate" && windsOfFateOptions(side).isEmpty() -> "None of your other Commands need refreshing."
                else -> null
            }
        }

        /**
         * [side] casts [command] on [target], which must have passed [commandError]
         */
        fun Player.useCommand(side: String, command: String, target: NPC?) {
            val row = Rows.get("conquest_commands.$command")
            setSide(side, "command_points", sideInt(side, "command_points") - row.int("cost"))
            setSide(side, "cooldown_$command", row.int("cooldown"))
            for (player in commanders()) {
                player.inc("conquest_actions")
            }
            val name = row.string("name")
            val troopName = target?.let { Rows.get("conquest_troops.${it.id}").string("name") }
            val own = target != null && target["conquest_side", ""] == side
            if (command != "winds_of_fate") {
                sidePlayer(side)?.message(if (troopName == null) "You use $name." else "You use $name on ${if (own) "your" else "your opponent's"} $troopName.")
            }
            sidePlayer(opposite(side))?.message(if (troopName == null) "Your opponent has used $name." else "Your opponent has used $name on ${if (own) "their" else "your"} $troopName.")
            when (command) {
                "battle_cry" -> {
                    val troop = target!!
                    troop["conquest_battle_cry"] = true
                    troop["conquest_damage"] = troop["conquest_damage", 0] + BATTLE_CRY_BONUS
                    troop["conquest_health"] = troop["conquest_health", 0] + BATTLE_CRY_BONUS
                    troop["conquest_max_health"] = troop["conquest_max_health", 0] + BATTLE_CRY_BONUS
                    powerUp(troop)
                    // TODO sound rs3 conq_powerup_battlecry_01, rs3 repeats the aura gfx every few ticks
                    troop.queue("conquest_battle_cry", 2) {
                        gfx("conquest_battle_cry")
                    }
                }
                "stoicism" -> {
                    val troop = target!!
                    troop["conquest_stoicism"] = true
                    troop["conquest_health"] = troop["conquest_health", 0] + STOICISM_BONUS
                    troop["conquest_max_health"] = troop["conquest_max_health", 0] + STOICISM_BONUS
                    powerUp(troop)
                }
                "regenerate" -> {
                    val troop = target!!
                    troop["conquest_health"] = troop["conquest_max_health", 0]
                    powerUp(troop)
                }
                "bombard" -> {
                    // Troops defeated by Bombard don't award Command points
                    target!!.gfx("conquest_bombard")
                    // TODO sound
                    target.damageTroop(BOMBARD_DAMAGE)
                    battleOver()
                }
                "charge" -> {
                    val troop = target!!
                    troop["conquest_charge"] = true
                    troop["conquest_movement"] = troop["conquest_movement", 0] * 2
                    powerUp(troop)
                    // TODO sound rs3 conq_powerup_charge_01
                }
                "chastise" -> {
                    target!!["conquest_chastised"] = true
                    target.gfx("conquest_power_up") // Guessed
                }
                "vigilance", "shield_wall" -> {
                    val troop = target!!
                    troop["conquest_$command"] = true
                    powerUp(troop)
                }
                "winds_of_fate" -> {
                    val refreshed = windsOfFateOptions(side).random()
                    setSide(side, "cooldown_$refreshed", 0)
                    sidePlayer(side)?.message("You use Winds of Fate and your ${Rows.get("conquest_commands.$refreshed").string("name")} ability is ready to use again.")
                }
            }
            val caster = sidePlayer(side)
            if (caster != null) {
                caster.sendVariable("conquest_command_points")
                caster.refreshHighlights()
            }
            for (player in commanders()) {
                val shown = NPCs.indexed(player["conquest_details", -1])
                if (shown != null && shown == target) {
                    // Only the caster is taken to the troop's details
                    player.showTroopDetails(shown, switchTab = player == caster)
                }
            }
        }

        /**
         * Commands can change where the selected troop can move (Charge) or who it can attack (Bombard), so redraw its squares
         */
        private fun Player.refreshHighlights() {
            val troop = selectedTroop() ?: return
            when (get("conquest_phase", "selection")) {
                "movement" -> {
                    clearHighlights()
                    highlightMoves(troop)
                }
                "combat" -> {
                    clearHighlights()
                    highlight(enemiesInRange(troop).map { it.tile }, "red")
                }
                else -> {}
            }
        }

        /**
         * [side]'s other Commands that are cooling down
         */
        private fun Player.windsOfFateOptions(side: String): List<String> = (1..4)
            .map { sideString(side, "command_$it") }
            .filter { it != "none" && it != "winds_of_fate" && sideInt(side, "cooldown_$it") > 0 }

        private fun powerUp(troop: NPC) {
            troop.anim(Rows.get("conquest_troops.${troop.id}").string("power_up"))
            troop.gfx("conquest_power_up")
        }
    }
}
