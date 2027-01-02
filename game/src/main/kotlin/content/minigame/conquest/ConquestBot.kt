package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.battleOver
import content.minigame.conquest.ConquestBoard.Companion.combat
import content.minigame.conquest.ConquestBoard.Companion.inRange
import content.minigame.conquest.ConquestBoard.Companion.moveTroop
import content.minigame.conquest.ConquestBoard.Companion.movementTiles
import content.minigame.conquest.ConquestBoard.Companion.opposite
import content.minigame.conquest.ConquestBoard.Companion.sideInt
import content.minigame.conquest.ConquestBoard.Companion.sideString
import content.minigame.conquest.ConquestBoard.Companion.startTurn
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.minigame.conquest.ConquestCommands.Companion.commandError
import content.minigame.conquest.ConquestCommands.Companion.useCommand
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile

/**
 * A basic opponent which takes the "conquest_bot" side's turns: it attacks with whichever troop deals the most value
 * for the least risk, otherwise advances the troop that gets closest to the enemy without walking into danger.
 * TODO smarter strategy e.g. holding formation, protecting ranged troops, looking more than one turn ahead
 */
class ConquestBot : Script {

    init {
        variableSet("conquest_turn") { _, _, _ ->
            val side: String = get("conquest_current_team", "dark")
            if (side == get("conquest_bot", "") && contains("conquest_battle")) {
                queue("conquest_bot_turn", THINK_TICKS) {
                    takeTurn(side)
                }
            }
        }
    }

    private suspend fun Player.takeTurn(side: String) {
        if (!active(side)) {
            return
        }
        castBefore(side)
        if (battleOver()) {
            return
        }
        var plan = plan(side)
        if (plan?.third == null && castCharge(side)) {
            plan = plan(side)
        }
        if (plan != null) {
            val (troop, tile, target) = plan
            set("conquest_phase", "movement")
            troop.gfx("conquest_selected")
            delay(ACTION_TICKS)
            if (!active(side)) {
                return
            }
            if (tile != troop.tile) {
                inc("conquest_actions")
                delay(moveTroop(troop, tile) + 1)
            }
            set("conquest_phase", "combat")
            if (target != null && active(side)) {
                castBattleCry(side, troop)
                combat(troop, target)
                if (battleOver()) {
                    return
                }
            }
        }
        if (!active(side)) {
            return
        }
        set("conquest_phase", "rally")
        castAfter(side)
        delay(ACTION_TICKS)
        if (active(side)) {
            startTurn(opposite(side))
        }
    }

    private fun Player.active(side: String) = contains("conquest_battle") && get("conquest_current_team", "dark") == side

    /**
     * The best troop, square and (optional) target this turn
     */
    private fun Player.plan(side: String): Triple<NPC, Tile, NPC?>? {
        val enemies = troops(opposite(side))
        var best: Triple<NPC, Tile, NPC?>? = null
        var bestScore = Int.MIN_VALUE
        for (troop in troops(side)) {
            if (troop["conquest_chastised", false]) {
                continue
            }
            for (tile in movementTiles(troop) + troop.tile) {
                val targets = enemies.filter { inRange(troop, it, tile) }
                if (targets.isEmpty()) {
                    val score = moveScore(troop, tile, enemies)
                    if (score > bestScore) {
                        bestScore = score
                        best = Triple(troop, tile, null)
                    }
                    continue
                }
                for (target in targets) {
                    val score = ATTACK_BONUS + attackScore(troop, target, tile) - threat(troop, tile, enemies - target) / 2
                    if (score > bestScore) {
                        bestScore = score
                        best = Triple(troop, tile, target)
                    }
                }
            }
        }
        return best
    }

    private fun attackScore(troop: NPC, target: NPC, tile: Tile): Int {
        val health = target["conquest_health", 0]
        val dealt = damage(troop, target)
        val retaliates = target.tile.distanceTo(tile) <= range(target)
        val counter = if (retaliates) damage(target, troop) else 0
        if (retaliates && target["conquest_vigilance", false] && counter >= troop["conquest_health", 0]) {
            // Struck down before getting to attack
            return -cost(troop) * 2
        }
        if (dealt >= health) {
            return dealt + cost(target) * 2
        }
        val lost = if (counter >= troop["conquest_health", 0]) cost(troop) * 2 else counter
        return dealt - lost
    }

    /**
     * Prefer squares closer to attacking an enemy which can't be attacked by enemies next turn
     */
    private fun moveScore(troop: NPC, tile: Tile, enemies: List<NPC>): Int {
        val distance = enemies.minOfOrNull { (tile.distanceTo(it.tile) - range(troop)).coerceAtLeast(0) } ?: 0
        return -distance * 10 - threat(troop, tile, enemies)
    }

    /**
     * How much [troop] stands to lose standing on [tile] during the enemy's next turn
     */
    private fun threat(troop: NPC, tile: Tile, enemies: List<NPC>): Int {
        val damage = enemies.filter { tile.distanceTo(it.tile) <= movement(it) + range(it) }.sumOf { damage(it, troop) }
        return if (damage >= troop["conquest_health", 0]) cost(troop) else damage / 4
    }

    private fun damage(troop: NPC, target: NPC): Int {
        val damage = troop["conquest_damage", 0]
        return if (target["conquest_shield_wall", false]) damage.coerceAtMost(100) else damage
    }

    private fun movement(troop: NPC) = Rows.get("conquest_troops.${troop.id}").int("movement")

    private fun range(troop: NPC) = Rows.get("conquest_troops.${troop.id}").int("range")

    private fun cost(troop: NPC) = Rows.get("conquest_troops.${troop.id}").int("cost")

    private fun Player.commands(side: String): List<String> = (1..4).map { sideString(side, "command_$it") }.filter { it != "none" }

    private fun Player.cast(side: String, command: String, target: NPC?): Boolean {
        if (command !in commands(side) || commandError(side, command, target) != null) {
            return false
        }
        useCommand(side, command, target)
        return true
    }

    /**
     * Commands worth using before deciding on a move
     */
    private fun Player.castBefore(side: String) {
        val own = troops(side)
        val enemies = troops(opposite(side))
        val wounded = own.filter { it["conquest_health", 0] * 2 < it["conquest_max_health", 0] }.maxByOrNull { cost(it) }
        if (wounded != null) {
            cast(side, "regenerate", wounded)
        }
        val weakest = enemies.filter { it["conquest_health", 0] <= 100 }.maxByOrNull { cost(it) }
        if (weakest != null) {
            cast(side, "bombard", weakest)
        }
        // The enemy that could do the most damage next turn
        val threat = enemies
            .filter { enemy -> own.any { it.tile.distanceTo(enemy.tile) <= movement(enemy) + range(enemy) } }
            .maxByOrNull { it["conquest_damage", 0] }
        if (threat != null) {
            cast(side, "chastise", threat)
        }
    }

    /**
     * Charge a troop which could reach an enemy with double movement
     */
    private fun Player.castCharge(side: String): Boolean {
        val enemies = troops(opposite(side))
        val troop = troops(side).filter { !it["conquest_chastised", false] }.firstOrNull { troop ->
            val reach = troop["conquest_movement", 0] * 2 + range(troop)
            enemies.any { troop.tile.distanceTo(it.tile) <= reach }
        } ?: return false
        return cast(side, "charge", troop)
    }

    private fun Player.castBattleCry(side: String, troop: NPC) {
        cast(side, "battle_cry", troop)
    }

    /**
     * Protect the troop most at risk once the turn's move is over
     */
    private fun Player.castAfter(side: String) {
        val enemies = troops(opposite(side))
        val risk = troops(side).maxByOrNull { threat(it, it.tile, enemies) } ?: return
        if (threat(risk, risk.tile, enemies) <= 0) {
            return
        }
        for (command in listOf("shield_wall", "stoicism", "vigilance")) {
            if (cast(side, command, risk)) {
                return
            }
        }
        if (commands(side).any { it != "winds_of_fate" && sideInt(side, "cooldown_$it") > 0 }) {
            cast(side, "winds_of_fate", null)
        }
    }

    companion object {
        private const val THINK_TICKS = 3
        private const val ACTION_TICKS = 2
        private const val ATTACK_BONUS = 1000
    }
}
