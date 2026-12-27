package content.minigame.barbarian_assault

import content.bot.BotCommands
import content.bot.bot
import content.bot.isBot
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.timer.Timer

/**
 * Asks for as many bots as real players' teams are short of. They only exist for as long as they're needed, where they go and
 * when they leave is up to [content.bot.behaviour.action.BotBarbarianAssault].
 */
class AssaultBots : Script {
    init {
        timerStart("barbarian_assault_bots") { CHECK_TICKS }

        timerTick("barbarian_assault_bots") {
            if (assaultTeam?.leader != this) {
                return@timerTick Timer.CANCEL
            }
            fill()
            Timer.CONTINUE
        }
    }

    companion object {
        const val QUICK_START = "quick_start"
        private const val ALLOCATION = "barbarian_assault"
        private const val CHECK_TICKS = 2
        private const val PATIENCE_TICKS = 10 // Friends get a chance to come in together

        /**
         * Keeps [team] topped up between waves
         */
        fun watch(team: AssaultTeam) {
            if (!team.leader.isBot) {
                team.leader.softTimers.start("barbarian_assault_bots")
            }
        }

        fun fill() {
            val bots = Players.filter { it.isBot && it.bot.allocation == ALLOCATION }
            val coming = BotCommands.requested(ALLOCATION)
            val needed = needed().filterKeys { it != QUICK_START || waiting().all { player -> waited(player) } }
            val short = needed.values.sum() - bots.count { it.assaultTeam == null } - coming
            BotCommands.request(ALLOCATION, minOf(short, Settings["bots.minigame.barbarian_assault.max", 20] - bots.size - coming))
        }

        /**
         * How many bots the quick start room, and each numbered room with a team in it, could do with
         */
        fun needed(): Map<String, Int> {
            val needed = mutableMapOf<String, Int>()
            val waiting = waiting().size
            if (waiting in 1 until AssaultTeam.size) {
                needed[QUICK_START] = AssaultTeam.size - waiting
            }
            for (leader in Players.filter { !it.isBot && it.assaultTeam?.leader == it }) {
                val team = leader.assaultTeam ?: continue
                if (team.wave == null && !team.full) {
                    needed.merge(team.room.toString(), AssaultTeam.size - team.members.size, Int::plus)
                }
            }
            return needed
        }

        private fun waiting() = Players.filter { !it.isBot && it.contains("quick_start_role") }

        private fun waited(player: Player) = GameLoop.tick - player["quick_start_entered", GameLoop.tick] >= PATIENCE_TICKS
    }
}
