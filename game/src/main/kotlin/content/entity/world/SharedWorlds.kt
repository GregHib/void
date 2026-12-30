package content.entity.world

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.PlayerAccountLoader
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
) : Script {

    init {
        worlds.receive("account") { (account) ->
            Script.launch { loader.refresh(account) }
        }

        worlds.receive("kick") { (account) ->
            kick(account)
        }
    }

    fun kick(account: String) {
        Script.launch {
            val player = (Players + Lobby).firstOrNull { it.accountName.equals(account, ignoreCase = true) } ?: return@launch
            accounts.logout(player, safely = false)
        }
    }
}
