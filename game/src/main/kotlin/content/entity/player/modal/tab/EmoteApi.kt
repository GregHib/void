package content.entity.player.modal.tab

import world.gregs.voidps.engine.entity.character.player.Player

interface EmoteApi {

    /**
     * Refuses emotes with [message] while [blocked] is true
     */
    fun blockEmotes(message: String, blocked: Player.() -> Boolean) {
        blocks.add(message to blocked)
    }

    companion object : AutoCloseable {
        private val blocks = mutableListOf<Pair<String, Player.() -> Boolean>>()

        fun refusal(player: Player): String? = blocks.firstOrNull { (_, blocked) -> blocked(player) }?.first

        override fun close() {
            blocks.clear()
        }
    }
}
