package world.gregs.voidps.engine.client

import com.github.michaelbull.logging.InlineLogger
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.instruction.InstructionTask
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.LobbyStorage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.*
import world.gregs.voidps.network.login.protocol.encode.logout
import world.gregs.voidps.network.login.protocol.encode.sendWorldList

/**
 * Handles what players in the [Lobby] are able to do, anything else they send is ignored as they're not in the world.
 */
class LobbyTask(
    private val handlers: InstructionHandlers,
    private val storage: LobbyStorage,
    private val worlds: Worlds = Worlds.Single,
) : Runnable {
    private val logger = InlineLogger()

    override fun run() {
        for (player in Lobby) {
            var changed = false
            for (i in 0 until InstructionTask.MAX_INSTRUCTIONS) {
                val instruction = player.instructions.tryReceive().getOrNull() ?: break
                try {
                    changed = handle(player, instruction) || changed
                } catch (e: Throwable) {
                    logger.error(e) { "Error in lobby instruction $instruction" }
                }
            }
            if (changed) {
                storage.save(player)
            }
            val client = player.client ?: continue
            if (player.hasClock("lobby_loading")) {
                // The client shows a message of its own once it has loaded, without telling when.
                // Text can only be changed by scripts until in the world.
                val text = InterfaceDefinitions.getComponent("lobby_message", "text")
                if (text != null) {
                    player.sendScript("interface_text", text.id, player["lobby_message", ""])
                }
            }
            if (player.hasClock("lobby_timeout")) {
                client.flush()
            } else {
                client.logout()
                Script.launch { client.disconnect() }
            }
        }
    }

    /**
     * @return whether [player] might have to be saved
     */
    private fun handle(player: Player, instruction: Instruction): Boolean {
        when (instruction) {
            is LobbyWorldListRefresh -> player.client?.sendWorldList(worlds.list(), instruction.checksum)
            is FriendAdd, is FriendDelete, is IgnoreAdd, is IgnoreDelete, is LobbyOnlineStatus, is ClanChatJoin -> {
                handlers.handle(player, instruction)
                return true
            }
            is ChatPrivate, is ChatPublic, is ClanChatKick, is ReportAbuse, is OpenPage -> handlers.handle(player, instruction)
        }
        return false
    }
}
