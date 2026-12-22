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
            val challenge = step.itemOrNull("challenge")
            val puzzle = step.itemOrNull("puzzle")
            if ((challenge == null || challenge(challenge)) && (puzzle == null || puzzle(puzzle))) {
                trail.complete(this, step.rowId, direct = true)
            }
        }

        itemOption("Read", "challenge_scroll*") { (item) ->
            statement(Tables.string("clue_challenges.${item.id}.question"))
        }

        destroyed("puzzle_box*") {
            clear("puzzle_box_tiles")
        }
    }

    private fun Player.step(interact: PlayerOnNPCInteract): RowDefinition? {
        if (!interact.option.startsWith("Talk", ignoreCase = true)) {
            return null
        }
        return trail.step(this) { it.string("type") == "npc" && it.npcOrNull("npc") == interact.target.id }
    }

    /**
     * https://runescape.wiki/w/Treasure_Trails/Guide/Challenge_scrolls
     */
    private suspend fun Player.challenge(scroll: String): Boolean {
        if (!inventory.contains(scroll)) {
            if (inventory.isFull()) {
                npc<Neutral>("I've got a challenge for you, but you don't have room to carry it.") // TODO proper message
                return false
            }
            npc<Neutral>("I've got a challenge for you!") // TODO proper message
            inventory.add(scroll)
            item(scroll, "You've been given a challenge scroll.")
            return false
        }
        npc<Quiz>(Tables.string("clue_challenges.$scroll.question"))
        if (intEntry("Enter the answer:") != answer(scroll)) {
            npc<Neutral>("That isn't right, keep trying.") // TODO proper message
            return false
        }
        npc<Happy>("Well done, that's right!") // TODO proper message
        return inventory.remove(scroll)
    }

    private fun Player.answer(scroll: String): Int {
        val answer = Tables.int("clue_challenges.$scroll.answer")
        // The zoo's new eagle has to be counted too
        return if (scroll == "challenge_scroll_3" && questCompleted("eagles_peak")) answer + 1 else answer
    }

    private suspend fun Player.puzzle(box: String): Boolean {
        if (!inventory.contains(box)) {
            if (inventory.isFull()) {
                npc<Neutral>("I've got a puzzle for you, but you don't have room to carry it.") // TODO proper message
                return false
            }
            npc<Neutral>("I've got a puzzle for you to solve.") // TODO proper message
            clear("puzzle_box_tiles")
            inventory.add(box)
            item(box, "You've been given a puzzle box.")
            return false
        }
        if (!get("puzzle_box_solved", false)) {
            npc<Neutral>("You haven't solved the puzzle I gave you yet.") // TODO proper message
            return false
        }
        npc<Happy>("Well done, you've solved it!") // TODO proper message
        clear("puzzle_box_solved")
        clear("puzzle_box_tiles")
        return inventory.remove(box)
    }
}
