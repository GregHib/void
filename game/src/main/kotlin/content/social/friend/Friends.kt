package content.social.friend

import content.social.chat.privateStatus
import content.social.ignore.ignores
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.RemotePlayers
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.network.login.protocol.encode.Friend
import world.gregs.voidps.network.login.protocol.encode.sendFriendsList

fun Player.friend(other: Player) = this != other && friends.contains(other.accountName)

/**
 * Finds a player by display name in the world, the lobby or on another world
 */
fun findOnline(name: String): Player? = Players.find(name) ?: Lobby.find(name) ?: RemotePlayers.find(name)

/**
 * World shown to others
 */
val Player.worldId: Int
    // TODO how the lobby is listed for friends in 2011 is unsourced; the id only has to differ from every world's
    get() = if (inLobby) 1100 else RemotePlayers.shared(this)?.world ?: Settings.world

val Player.worldName: String
    get() = if (inLobby) "Lobby" else RemotePlayers.shared(this)?.let { "World ${it.world}" } ?: Settings.worldName

val Player.inLobby: Boolean
    get() = this in Lobby || RemotePlayers.shared(this)?.lobby == true

fun Player.updateFriend(friend: Friend) = client?.sendFriendsList(listOf(friend)) ?: Unit

fun Player.updateFriend(friend: AccountDefinition) {
    client?.sendFriendsList(listOf(toFriend(this, friend)))
}

fun toFriend(player: Player, account: AccountDefinition): Friend {
    val friend = findOnline(account.displayName)
    val rank = player.friends[account.accountName] ?: ClanRank.Friend
    val online = friend != null && (player.isAdmin() || friend.visibleOnline(player))
    return Friend(account.displayName, account.previousName, rank.value, world = if (online) friend.worldId else 0, worldName = if (online) friend.worldName else "")
}

private fun Player.visibleOnline(friend: Player): Boolean = privateStatus == "on" && !ignores(friend) || privateStatus == "friends" && friend(friend)
