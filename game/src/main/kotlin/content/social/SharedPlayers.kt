package content.social

import content.bot.isBot
import content.social.clan.ClanMember
import content.social.clan.clan
import content.social.friend.findOnline
import content.social.friend.updateFriend
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.SharedPlayer
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.*
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.network.client.RelayClient
import world.gregs.voidps.network.client.relay
import world.gregs.voidps.network.login.protocol.encode.Friend
import world.gregs.voidps.network.login.protocol.encode.appendClanChat
import java.util.Base64

/**
 * Keeps what worlds sharing accounts know about each other's players in step.
 * Everything a player sees is sent by the world where it happened, see [RemotePlayers].
 */
class SharedPlayers(
    val worlds: Worlds,
    val accounts: AccountDefinitions,
) : Script {

    init {
        playerSpawn(::share)

        lobbySpawn(::share)

        variableSet("friends_changed,clan,private_status,rights,display_name,clan_name,clan_*_rank") { _, _, _ ->
            share(this)
        }

        worlds.changed { account, player ->
            if (player == null) {
                remove(account)
            } else {
                update(player)
            }
        }

        worlds.receive("packet") { (account, opcode, type, packet) ->
            val client = local(account)?.client ?: return@receive
            client.relay(opcode.toInt(), type.toInt(), Base64.getDecoder().decode(packet))
        }

        worlds.receive("left_channel") { (account) ->
            val player = local(account) ?: return@receive
            player.remove<Clan>("clan")?.members?.remove(player)
            player.clear("clan_chat")
            player["loot_share"] = false
        }
    }

    private fun local(account: String): Player? = (Players + Lobby).firstOrNull { it.accountName.equals(account, ignoreCase = true) }

    private fun share(player: Player) {
        if (!worlds.shared || player.isBot || player !in Lobby && Players.indexed(player.index) !== player) {
            return
        }
        val variables = mutableMapOf("previous_name" to player.previousName)
        for (key in listOf("display_name", "private_status", "rights", "clan_name", "clan_join_rank", "clan_talk_rank", "clan_kick_rank", "clan_loot_rank")) {
            variables[key] = player[key] ?: continue
        }
        worlds.share(
            SharedPlayer(
                account = player.accountName,
                world = 0,
                lobby = player in Lobby,
                variables = variables,
                friends = player.friends.toMap(),
                ignores = player.ignores.toList(),
                channel = player.clan?.owner ?: "",
            ),
        )
    }

    fun update(shared: SharedPlayer) {
        var player = RemotePlayers.findByAccount(shared.account)
        if (player != null && RemotePlayers.shared(player)?.world != shared.world) {
            remove(shared.account)
            player = null
        }
        if (player == null) {
            player = Player(accountName = shared.account)
            player.client = RelayClient { opcode, type, packet ->
                worlds.send("packet", shared.account, opcode.toString(), type.toString(), Base64.getEncoder().encodeToString(packet), world = shared.world)
            }
            RemotePlayers.add(player)
        }
        RemotePlayers.update(shared)
        // Set directly as nothing should react to changes which happened elsewhere
        for (key in listOf("display_name", "private_status", "rights", "clan_name", "clan_join_rank", "clan_talk_rank", "clan_kick_rank", "clan_loot_rank")) {
            val data = player.variables.data(key)
            val value = shared.variables[key]
            if (value == null) data.remove(key) else data[key] = value
        }
        player.variables.data("name_history")["name_history"] = listOfNotNull(shared.variables["previous_name"]?.ifEmpty { null })
        player.friends.clear()
        player.friends.putAll(shared.friends)
        player.ignores.clear()
        player.ignores.addAll(shared.ignores)
        accounts.refreshClan(player)
        channel(player, shared.channel)
    }

    private fun channel(player: Player, owner: String) {
        val previous = player.clan
        if (previous?.owner == owner) {
            return
        }
        val data = player.variables.data("clan")
        data.remove("clan")
        previous?.members?.remove(player)
        val clan = accounts.clan(accounts.getByAccount(owner)?.displayName ?: return) ?: return
        data["clan"] = clan
        clan.members.add(player)
    }

    /**
     * Friends and channels were already told by the world they left, unless it crashed
     */
    fun remove(account: String) {
        val player = RemotePlayers.findByAccount(account) ?: return
        val left = ClanMember.of(player, ClanRank.Anyone)
        RemotePlayers.remove(account)
        val clan = player.clan
        if (clan != null) {
            clan.members.remove(player)
            for (member in clan.members) {
                if (member !in RemotePlayers) {
                    member.client?.appendClanChat(left)
                }
            }
        }
        if (findOnline(player.name) != null) {
            return
        }
        for (friend in Players + Lobby) {
            val rank = friend.friends[account] ?: continue
            friend.updateFriend(Friend(player.name, player.previousName, rank.value, world = 0))
        }
    }
}
