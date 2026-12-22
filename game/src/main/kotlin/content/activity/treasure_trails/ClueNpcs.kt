package content.activity.treasure_trails

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnNPCInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * People who hand over the next clue, some only after their challenge or puzzle is solved.
 */
class ClueNpcs(val trail: TreasureTrail) : Script {

    init {
        npcIntercept({ step(it) != null }) { interact ->
            val step = step(interact) ?: return@npcIntercept
            // Some stand behind a counter
            approachRange(2)
            val name = interact.target.def(this).name
            val challenge = step.itemOrNull("challenge")
            val puzzle = step.itemOrNull("puzzle")
            if ((challenge == null || challenge(challenge, name)) && (puzzle == null || puzzle(puzzle, name))) {
                trail.complete(this, step.rowId, giver = name)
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

    private fun Player.step(interact: PlayerOnNPCInteract): RowDefinition? {
        if (!interact.option.startsWith("Talk", ignoreCase = true)) {
            return null
        }
        val id = interact.target.id
        return trail.step(this) { it.string("type") == "npc" && (it.npcOrNull("npc") == id || it.npcListOrNull("npc_copies")?.contains(id) == true) }
    }

    /**
     * https://runescape.wiki/w/Treasure_Trails/Guide/Challenge_scrolls
     */
    private suspend fun Player.challenge(scroll: String, giver: String): Boolean {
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
