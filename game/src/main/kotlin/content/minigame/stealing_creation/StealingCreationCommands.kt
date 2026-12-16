package content.minigame.stealing_creation

import content.bot.bot
import content.bot.isBot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.command.intArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory

/**
 * Prints a game's arena and players to chat, for checking a game while it runs
 */
class StealingCreationCommands : Script {

    init {
        adminCommand("sc_points", intArg("amount"), desc = "Add Stealing Creation reward points") { args ->
            val points = (get("stealing_creation_reward_points", 0) + args[0].toInt()).coerceAtLeast(0)
            set("stealing_creation_reward_points", points)
            message("You now have $points Stealing Creation reward points.")
        }

        adminCommand("sc_state", desc = "Print the Stealing Creation arena plots, scores and players") {
            val npc = StealingCreation.controller(this) ?: NPCs.firstOrNull { it.contains("stealing_creation_plots") }
            if (npc == null) {
                message("No Stealing Creation game is running.")
                return@adminCommand
            }
            val clay = npc.get<IntArray>("stealing_creation_clay")!!
            val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
            message("Arena ${StealingCreation.origin(npc)}, north row first, type+class:clay left, b/r owner")
            for (row in StealingCreation.GRID - 1 downTo 0) {
                message(
                    (0 until StealingCreation.GRID).joinToString(" ") { column ->
                        val index = row * StealingCreation.GRID + column
                        val type = StealingCreation.plotType(npc, index)
                        val owner = StealingCreation.plotOwner(npc, index).take(1).takeIf { it != "n" } ?: ""
                        val tier = type.filter { it.isDigit() }
                        val cell = if (clay[index] > 0 || tier.isNotEmpty()) "${type.take(2)}$tier:${clay[index]}" else type.take(2)
                        if (hp[index] > 0) "$cell$owner${hp[index]}" else "$cell$owner"
                    },
                )
            }
            for (team in listOf("blue", "red")) {
                val players = StealingCreation.players(npc, team)
                message("$team: ${players.sumOf { StealingCreation.score(it) }} points, ${players.size} players")
                for (player in players) {
                    val role = if (player.isBot) player.bot.role else "player"
                    val carried = player.inventory.items.count { it.id.startsWith("sacred_clay_class") }
                    message("  ${player.name} $role ${player.tile} score=${StealingCreation.score(player)} clay=$carried")
                }
            }
        }
    }
}
