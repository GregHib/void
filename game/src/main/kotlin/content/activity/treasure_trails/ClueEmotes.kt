package content.activity.treasure_trails

import content.activity.treasure_trails.ClueGuardians.Companion.guardedClue
import content.activity.treasure_trails.ClueGuardians.Companion.spawnClueNpc
import content.activity.treasure_trails.ClueScroll.Companion.clueStep
import content.activity.treasure_trails.ClueScroll.Companion.completeClue
import content.area.wilderness.inWilderness
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import net.pearx.kasechange.toSnakeCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Emotes performed in the right place and outfit bring out Uri, or a double agent first for hard clues.
 * https://runescape.wiki/w/Uri
 */
class ClueEmotes : Script {

    private val quotes = listOf(
        "Once, I was a poor man, but then I found a party hat.",
        "There were three goblins in a bar, which one left first?",
        "Would you like to buy a pewter spoon?",
        "In the end, only the three-legged survive.",
        "I heard that the tall man fears only strong winds.",
        "In Canifis the men are known for eating much spam.",
        "I am the egg man, are you one of the egg men?",
        "The sudden appearance of a deaf squirrel is most puzzling, Comrade.",
        "I believe that it is very rainy in Varrock.",
        "The slowest of fishermen catch the swiftest of fish.",
        "It is quite easy being green.",
        "Don't forget to find the jade monkey.",
    )

    init {
        interfaceOption(id = "emotes:*") {
            perform(it.option.toSnakeCase())
        }

        npcOperate("Talk-to", "uri") { (target) ->
            val step = emoteStep()
            if (step == null || target.owner != this || !dressed(step) || (step.stringOrNull("second_emote") != null && !get("clue_second_emote", false))) {
                npc<Neutral>("I do not believe we have any business, Comrade.")
                return@npcOperate
            }
            npc<Neutral>(quotes.random(random))
            clear("clue_second_emote")
            NPCs.remove(target)
            completeClue(step.rowId)
        }

        npcDeath("double_agent*") {
            val player = owner ?: return@npcDeath
            player.queue("clue_uri", DEATH_TICKS) {
                val step = player.emoteStep() ?: return@queue
                if (uri(player) == null && player.dressed(step)) {
                    summon(player)
                }
            }
        }
    }

    private fun Player.emoteStep(): RowDefinition? = clueStep { it.string("type") == "emote" && tile in Areas[it.string("area")] }

    private fun summon(player: Player) {
        player.clear("clue_second_emote")
        player["clue_uri_index"] = player.spawnClueNpc("uri", ticks = 100).index
    }

    private fun Player.perform(emote: String) {
        val step = emoteStep() ?: return
        if (uri(this) != null) {
            if (matches(step.stringOrNull("second_emote") ?: return, emote)) {
                set("clue_second_emote", true)
            }
            return
        }
        if (!matches(step.string("emote"), emote) || !dressed(step)) {
            return
        }
        if (step.string("tier") == "hard" && guardedClue(step.rowId, agent(), "I expect you to die!")) {
            return
        }
        summon(this)
    }

    private fun Player.agent(): String = if (inWilderness) "double_agent_level_65" else "double_agent_level_108"

    private fun uri(player: Player): NPC? = NPCs.indexed(player["clue_uri_index", -1])?.takeIf { it.id == "uri" && !it.hide && it.owner == player }

    // Which of the two is played depends on the character
    private fun matches(required: String, emote: String): Boolean = required == emote || (required == "bow" && emote == "curtsy")

    private fun Player.dressed(step: RowDefinition): Boolean {
        val worn = equipment.items.filter { it.isNotEmpty() }
        if (step.stringListOrNull("equipment")?.all { id -> worn.any { wildcardEquals(id, it.id) } } == false) {
            return false
        }
        val empty = step.stringListOrNull("empty") ?: return true
        return if ("all" in empty) worn.isEmpty() else empty.all { slot -> equipped(EquipSlot.by(slot)).isEmpty() }
    }

    private companion object {
        private const val DEATH_TICKS = 4
    }
}
