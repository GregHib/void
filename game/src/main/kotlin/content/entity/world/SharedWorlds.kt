package content.entity.world

import com.github.michaelbull.logging.InlineLogger
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.data.AccountDefinitionsReloader
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Players

/**
 * Keeps accounts used by several worlds in step
 */
class SharedWorlds(
    val worlds: Worlds,
    val accounts: AccountManager,
    val loader: PlayerAccountLoader,
    val reloader: AccountDefinitionsReloader,
) : Script {
    private val logger = InlineLogger()

    init {
        worlds.receive("account") { (account) ->
            Script.launch { loader.refresh(account) }
        }

        worlds.receive(Worlds.RECONNECTED) {
            reloader.reload()
        }

        worlds.receive("kick") { (account) ->
            kick(account)
        }
    }

    fun kick(account: String) {
        Script.launch {
            val player = (Players + Lobby).firstOrNull { it.accountName.equals(account, ignoreCase = true) } ?: return@launch
            if (player["logged_out", false]) {
                return@launch
            }
            logger.warn { "Logging out $account as another world is using or changing their account." }
            accounts.logout(player, safely = false)
        }
    }
}
