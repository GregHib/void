package content.activity.treasure_trails

import content.activity.treasure_trails.EliteClues.Companion.clueObstacle
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.entity.player.logEvent
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.random

/**
 * Solving clues by talking to people or searching places.
 */
class ClueScroll : Script {

    init {
        // People with nothing else to say
        npcOperate(
            "Talk-to",
            "sir_kay_camelot_castle,louisa,hazelmere_hazelmeres_island,zookeeper*,donovan_the_family_handyman,femi_outpost," +
                "kangai_mau_brimhaven,brundt_the_chieftain_rellekka,gabooty_tai_bwo_wannai,general_bentnoze_goblin_village," +
                "lord_iorwerth,examiner_exam_centre*,zenesha,captain_ninto,ramara_du_croissant,riki_the_sculptors_model," +
                "shiratti_the_custodian,fairy_nuff,odd_old_man_silvarea,wizard_frumscone,queen_sigrid",
        ) { (target) ->
            if (!challenge(this, target)) {
                noInterest()
            }
        }

        npcOperate("Talk", "fycie_rantzs_house") { (target) ->
            if (!challenge(this, target)) {
                noInterest()
            }
        }

        itemOption("Read", "challenge_scroll*") { (item) ->
            statement(Tables.string("clue_challenges.${item.id}.question"))
        }

        destroyed("puzzle_box*") {
            clear("puzzle_box_tiles")
            clear("puzzle_box_solved")
        }
    }

    companion object {
        /**
         * The step of a carried clue scroll which meets [condition]
         */
        fun Player.clueStep(condition: (RowDefinition) -> Boolean): RowDefinition? {
            for (item in inventory.items) {
                if (!item.id.startsWith("clue_scroll_")) {
                    continue
                }
                val row = Rows.getOrNull("clue_steps.${item.id}") ?: continue
                if (condition(row)) {
                    return row
                }
            }
            return null
        }

        /**
         * Replace the solved [scroll] with what comes next: the reward casket once the trail is over, otherwise
         * the next clue, inside a scroll box unless it was handed over by [giver].
         */
        suspend fun Player.completeClue(scroll: String, giver: String? = null) {
            val tier = clueTier(scroll)
            val seal = if (tier == "elite") clueObstacle().takeIf { it != "wizard" } else null
            val prefix = if (seal != null) "puzzle_" else ""
            // Ignore any steps left over from a trail which was lost
            val carriedOn: Int? = if (get("clue_trail_scroll", "") == scroll && !contains("clue_trail_dropped")) get("${tier}_clue_steps_left") else null
            val left = (carriedOn ?: Tables.intRange("clue_tiers.$tier.length").random(random)) - 1
            val finished = left <= 0
            val next = when {
                finished -> "${prefix}casket_$tier"
                giver != null -> nextClue(tier, scroll)
                else -> "${prefix}scroll_box_$tier"
            }
            if (!inventory.replace(scroll, next)) {
                return
            }
            // Forget everything about the clue just solved
            clear("${tier}_clue_steps_left")
            clear("clue_trail_scroll")
            clear("clue_trail_dropped")
            if (contains("elite_clue_spot")) {
                clear("elite_clue_spot")
                clearHint(HintType.TILE)
            }
            clear("clue_guardian_defeated")
            clear("clue_guardian_index")
            clear("elite_clue_obstacle")
            clear("puzzle_box_tiles")
            clear("puzzle_box_solved")
            if (finished) {
                val total = inc("${tier}_clue_trails_completed")
                logEvent("Completed ${tier.an()} $tier treasure trail", "I have now completed $total $tier ${"treasure trail".plural(total)}.")
            } else {
                set("${tier}_clue_steps_left", left)
                // Scroll boxes don't have a clue until they're opened
                if (giver != null) {
                    set("clue_trail_scroll", next)
                }
            }
            if (seal != null) {
                set("elite_clue_obstacle", seal)
            }
            item(
                next,
                when {
                    finished -> "You've found a casket!"
                    giver != null -> "$giver has given you another clue scroll!"
                    else -> "You've found a scroll box!"
                },
            )
        }

        fun Player.nextClue(tier: String, previous: String = ""): String {
            val table = get<DropTables>().getValue("${tier}_clue_steps")
            var clue: String
            do {
                clue = table.roll(player = this).first().id
            } while (clue == previous)
            return clue
        }

        fun clueTier(item: String): String = Tables.get("clue_tiers").rows().first { item.contains(it.rowId) }.rowId

        /**
         * Talk to [target] about a carried clue scroll
         * @return false when none of [player]'s clues are for them
         */
        suspend fun challenge(player: Player, target: NPC): Boolean {
            val id = target.id
            val step = player.clueStep { it.string("type") == "npc" && (it.npcOrNull("npc") == id || it.npcListOrNull("npc_copies")?.contains(id) == true) } ?: return false
            val name = target.def(player).name
            val challenge = step.itemOrNull("challenge")
            val puzzle = step.itemOrNull("puzzle")
            if ((challenge == null || player.question(challenge, name)) && (puzzle == null || player.puzzle(puzzle, name))) {
                player.completeClue(step.rowId, giver = name)
            }
            return true
        }

        /**
         * Search [target] for the next clue, unlocking it first if need be
         * @return false when none of [player]'s clues lead to it
         */
        suspend fun search(player: Player, target: GameObject): Boolean {
            val step = player.clueStep { it.string("type") == "search" && target.tile in it.tileList("tiles") } ?: return false
            if (player.unlock(step, target)) {
                player.anim("take")
                player.delay(1)
                player.completeClue(step.rowId)
            }
            return true
        }

        private fun Player.unlock(step: RowDefinition, target: GameObject): Boolean {
            val key = step.itemOrNull("key") ?: return true
            if (!inventory.remove(key)) {
                message("The ${target.def(this).name.lowercase().removeSuffix("s")} is locked.")
                return false
            }
            sound("unlock")
            message("You unlock it with your key.") // TODO proper message
            return true
        }

        /**
         * https://runescape.wiki/w/Treasure_Trails/Guide/Challenge_scrolls
         */
        private suspend fun Player.question(scroll: String, giver: String): Boolean {
            if (!inventory.contains(scroll)) {
                if (inventory.isFull()) {
                    npc<Neutral>("I've got a challenge for you, but you don't have room to carry it.") // TODO proper message
                    return false
                }
                npc<Neutral>("I need you to answer this for me.")
                inventory.add(scroll)
                item(scroll, "$giver has given you a challenge scroll!")
                return false
            }
            npc<Quiz>("Please enter the answer to the question.")
            if (intEntry("Enter the answer:") != answer(scroll)) {
                npc<Neutral>("Err, that sounds a little wrong to me.")
                return false
            }
            npc<Happy>("Correct!")
            return inventory.remove(scroll)
        }

        private fun Player.answer(scroll: String): Int {
            val answer = Tables.int("clue_challenges.$scroll.answer")
            // The zoo's new eagle has to be counted too
            return if (scroll == "challenge_scroll_3" && questCompleted("eagles_peak")) answer + 1 else answer
        }

        private suspend fun Player.puzzle(box: String, giver: String): Boolean {
            if (!inventory.contains(box)) {
                if (inventory.isFull()) {
                    npc<Neutral>("I've got a puzzle for you, but you don't have room to carry it.") // TODO proper message
                    return false
                }
                npc<Neutral>("You're not done yet! Do this for me!")
                clear("puzzle_box_tiles")
                clear("puzzle_box_solved")
                inventory.add(box)
                item(box, "$giver has given you a puzzle box!")
                return false
            }
            if (!get("puzzle_box_solved", false) || get("puzzle_box_open", "") != box) {
                npc<Neutral>("You haven't solved the puzzle I gave you yet.") // TODO proper message
                return false
            }
            npc<Happy>("Well done!")
            clear("puzzle_box_solved")
            clear("puzzle_box_tiles")
            return inventory.remove(box)
        }
    }
}
