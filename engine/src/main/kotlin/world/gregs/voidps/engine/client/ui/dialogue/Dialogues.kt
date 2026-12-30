package world.gregs.voidps.engine.client.ui.dialogue

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.Wildcard
import world.gregs.voidps.engine.event.Wildcards

interface Dialogues {
    fun continueDialogue(id: String = "*", handler: Player.(id: String) -> Unit) {
        Script.checkLoading()
        Wildcards.find(id, Wildcard.Component) { i ->
            handlers[i] = handler
        }
    }

    /**
     * Handles the item picked in an item search, [search] is the player's "item_search" variable when the search was
     * opened by something other than the Grand Exchange
     */
    fun continueItemDialogue(search: String = "", handler: Player.(String) -> Unit) {
        Script.checkLoading()
        itemHandlers[search] = handler
    }

    companion object : AutoCloseable {
        private val itemHandlers = Object2ObjectOpenHashMap<String, Player.(String) -> Unit>(2)
        private val handlers = Object2ObjectOpenHashMap<String, Player.(String) -> Unit>(30)

        fun continueDialogue(player: Player, id: String) {
            handlers[id]?.invoke(player, id)
        }

        fun continueItem(player: Player, item: String) {
            itemHandlers[player["item_search", ""]]?.invoke(player, item)
        }

        override fun close() {
            handlers.clear()
            itemHandlers.clear()
        }
    }
}

fun Player.talkWith(npc: NPC, def: NPCDefinition = npc.def(this)) {
    set("dialogue_target", npc)
    set("dialogue_def", def.stringId)
}

suspend fun Player.talkWith(npc: NPC, block: suspend Dialogue.() -> Unit) {
    set("dialogue_target", npc)
    set("dialogue_def", npc.def(this).stringId)
    block(Dialogue(this, npc))
}

class Dialogue(
    val character: Player,
    val target: NPC,
)
