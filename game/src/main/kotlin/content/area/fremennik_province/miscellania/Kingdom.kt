package content.area.fremennik_province.miscellania

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.epochMilliseconds
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * The kingdom's daily economy, every midnight subjects are paid from the coffers for the work they've done.
 *
 * https://runescape.wiki/w/Managing_Miscellania?oldid=3745236
 * Formulas: https://oldschool.runescape.wiki/w/Calculator:Miscellania_loot
 */
class Kingdom : Script {

    init {
        playerSpawn {
            if (contains("kingdom_last_day")) {
                update(this)
            }
        }
    }

    companion object {
        const val MAX_APPROVAL = 127
        const val MAX_POINTS = 262_143
        private const val MIN_APPROVAL = 32

        fun regent(player: Player): Boolean = player.questCompleted("throne_of_miscellania")

        /**
         * Etceteria pledges its subjects to the regent after Royal Trouble
         */
        fun etceteria(player: Player): Boolean = regent(player) && player.questCompleted("royal_trouble")

        fun cofferLimit(player: Player): Int = if (etceteria(player)) 7_500_000 else 5_000_000

        fun approval(player: Player): Int = player["kingdom_approval", MIN_APPROVAL]

        fun approvalPercent(player: Player): Int = approval(player) * 100 / MAX_APPROVAL

        fun changeApproval(player: Player, points: Int) {
            update(player)
            player["kingdom_approval"] = (approval(player) + points).coerceIn(0, MAX_APPROVAL)
        }

        /**
         * Takes subjects off jobs until no more are working than the kingdom has, which can change with the quests completed.
         */
        fun limitWorkers(player: Player) {
            val etceteria = etceteria(player)
            var idle = if (etceteria) 15 else 10
            for (job in Tables.get("kingdom_jobs").rows()) {
                val variable = "kingdom_${job.rowId}"
                val assigned = player[variable, 0]
                val workers = if (job.bool("etceteria") && !etceteria) 0 else min(assigned, idle)
                if (workers != assigned) {
                    player[variable] = workers
                }
                idle -= workers
            }
            player["kingdom_idle"] = idle
        }

        /**
         * Pays subjects for each day that has passed, including those the player was offline for.
         */
        fun update(player: Player) {
            val today = TimeUnit.MILLISECONDS.toDays(epochMilliseconds()).toInt()
            val last: Int? = player["kingdom_last_day"]
            if (last != null && today <= last) {
                return
            }
            player["kingdom_last_day"] = today
            if (last == null) {
                return
            }
            val etceteria = etceteria(player)
            var coffers = player["kingdom_coffers", 0]
            var approval = approval(player)
            var points = player["kingdom_points", 0]
            for (day in last until today) {
                if (coffers == 0 && approval <= MIN_APPROVAL) {
                    break
                }
                val pay = min(min(5 + coffers / 10, if (etceteria) 75_000 else 50_000), coffers)
                coffers -= pay
                points = min(MAX_POINTS, points + pay * 100 / 8333 * approval / 100)
                if (approval > MIN_APPROVAL) {
                    // Rounded up; 1% a day after Royal Trouble or 3% before when at full approval
                    val loss = ((if (etceteria) 131 else 160) - approval + 14) / 15
                    approval = max(MIN_APPROVAL, approval - loss)
                }
            }
            player["kingdom_coffers"] = coffers
            player["kingdom_approval"] = approval
            player["kingdom_points"] = points
        }

        /**
         * https://runescape.wiki/w/Transcript:Miner_Magnus
         */
        suspend fun Player.askApproval() {
            update(this)
            player<Quiz>("What do people think of me around here?")
            val percent = approvalPercent(this)
            if (regent(this)) {
                when {
                    percent >= 75 -> npc<Happy>("You are universally adored, Your Royal Highness. At the last poll, $percent% of the population supported you.")
                    percent >= 50 -> npc<Neutral>("You are well regarded, Your Royal Highness. At the last poll, $percent% of the population supported you.")
                    else -> npc<Sad>("Your people are growing dissatisfied with the regime, Your Royal Highness. At the last poll, only $percent% of the population supported you.")
                }
                return
            }
            when {
                percent >= 75 -> npc<Happy>("You seem remarkably popular for a newcomer to these lands. At the last poll, $percent% of the population liked you.")
                percent >= 50 -> npc<Neutral>("You haven't been here for very long, but people are reasonably fond of you. At the last poll, $percent% of the population liked you.")
                percent >= 25 -> npc<Sad>("You haven't really won the heart of the locals, if you see what I mean. At the last poll, only $percent% of the population liked you.")
                else -> npc<Sad>("You've not been making many friends since you arrived here. At the last poll, only $percent% of the population liked you.")
            }
        }
    }
}
