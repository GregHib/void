package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.battleOver
import content.minigame.conquest.ConquestBoard.Companion.clearHighlights
import content.minigame.conquest.ConquestBoard.Companion.damageTroop
import content.minigame.conquest.ConquestBoard.Companion.enemiesInRange
import content.minigame.conquest.ConquestBoard.Companion.highlight
import content.minigame.conquest.ConquestBoard.Companion.highlightMoves
import content.minigame.conquest.ConquestBoard.Companion.selectedTroop
import content.minigame.conquest.ConquestBoard.Companion.showTroopDetails
import content.minigame.conquest.ConquestBoard.Companion.sideKey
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
 * Each side's points and cooldowns are kept under [ConquestBoard.sideKey], effects on the troops affected.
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
            if (contains("conquest_battle")) {
                upkeep(get("conquest_current_team", "dark"))
            }
        }
    }

    private fun Player.cast(command: String, target: NPC?) {
        val team: String = get("conquest_team", "dark")
        if (command == "none") {
            return
        }
        if (get("conquest_current_team", "dark") != team || get("conquest_busy", false)) {
            message("You can only use Commands during your turn.") // TODO proper message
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
            val command: String = get(sideKey(side, "command_$slot"), "none")
            if (command != "none") {
                set(sideKey(side, "cooldown_$command"), (get(sideKey(side, "cooldown_$command"), 0) - 1).coerceAtLeast(0))
            }
        }
        inc(sideKey(side, "command_points"), TURN_POINTS)
        for (troop in troops()) {
            if (troop["conquest_side", ""] == side) {
                expire(troop)
            } else {
                troop.clear("conquest_chastised")
            }
        }
        // Not all of the cooldown varcs refresh the commands panel (cs2 429) but the points do
        sendVariable("conquest_command_points")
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
        // TODO guessed, the bonus health is lost first
        troop["conquest_health"] = troop["conquest_health", 0].coerceAtMost(max)
    }

    companion object {
        private const val TURN_POINTS = 10 // TODO guessed, "a small number" of points each turn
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
                get(sideKey(side, "cooldown_$command"), 0) > 0 -> "That Command can't be used again yet." // TODO proper message
                get(sideKey(side, "command_points"), 0) < row.int("cost") -> "You don't have enough Command Points to use that Command." // TODO proper message
                row.string("target") == "none" && target != null -> "That Command doesn't need a target." // TODO proper message
                row.string("target") != "none" && (target == null || target["conquest_health", 0] <= 0) -> "That Command needs to be used on a troop." // TODO proper message
                row.string("target") == "friendly" && !friendly -> "You can only use that Command on your own troops." // TODO proper message
                row.string("target") == "enemy" && friendly -> "You can only use that Command on an enemy troop." // TODO proper message
                command == "winds_of_fate" && windsOfFateOptions(side).isEmpty() -> "None of your other Commands need refreshing." // TODO proper message
                else -> null
            }
        }

        /**
         * [side] casts [command] on [target], which must have passed [commandError]
         */
        fun Player.useCommand(side: String, command: String, target: NPC?) {
            val row = Rows.get("conquest_commands.$command")
            dec(sideKey(side, "command_points"), row.int("cost"))
            set(sideKey(side, "cooldown_$command"), row.int("cooldown"))
            val name = row.string("name")
            val troopName = target?.let { Rows.get("conquest_troops.${it.id}").string("name") }
            if (side == get("conquest_team", "dark")) {
                message(if (troopName == null) "You use $name." else "You use $name on ${if (target["conquest_side", ""] == side) "your" else "the enemy"} $troopName.")
            } else {
                // TODO proper message
                message(if (troopName == null) "Your opponent uses $name." else "Your opponent uses $name on ${if (target["conquest_side", ""] == side) "their" else "your"} $troopName.")
            }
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
                    target.gfx("conquest_power_up") // TODO guessed
                }
                "vigilance", "shield_wall" -> {
                    val troop = target!!
                    troop["conquest_$command"] = true
                    powerUp(troop)
                }
                "winds_of_fate" -> {
                    val refreshed = windsOfFateOptions(side).random()
                    set(sideKey(side, "cooldown_$refreshed"), 0)
                    if (side == get("conquest_team", "dark")) {
                        message("${Rows.get("conquest_commands.$refreshed").string("name")} is ready to use again.") // TODO proper message
                    }
                    // TODO gfx conquest_winds_of_fate target and sound
                }
            }
            if (side == get("conquest_team", "dark")) {
                sendVariable("conquest_command_points")
                refreshHighlights()
            }
            val shown = NPCs.indexed(get("conquest_details", -1))
            if (shown != null && shown == target) {
                showTroopDetails(shown)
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
            .map { get(sideKey(side, "command_$it"), "none") }
            .filter { it != "none" && it != "winds_of_fate" && get(sideKey(side, "cooldown_$it"), 0) > 0 }

        private fun powerUp(troop: NPC) {
            troop.anim(Rows.get("conquest_troops.${troop.id}").string("power_up"))
            troop.gfx("conquest_power_up")
        }
    }
}
