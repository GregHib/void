package content.social

import content.bot.isBot
import content.social.chat.ChatHistory
import content.social.clan.ClanLootShare
import content.social.clan.ClanMember
import content.social.clan.clan
import content.social.friend.findOnline
import content.social.friend.friend
import content.social.friend.toFriend
import content.social.friend.updateFriend
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.SharedPlayer
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.config.AccountDefinition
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

    private val keys = listOf("display_name", "private_status", "rights", "clan_name", "clan_join_rank", "clan_talk_rank", "clan_kick_rank", "clan_loot_rank")

    init {
        playerSpawn(::share)

        lobbySpawn(::share)

        variableSet("friends_changed,clan,private_status,rights,display_name,clan_name,clan_*_rank,coin_share_setting") { _, _, _ ->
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

        worlds.receive("said") { (account, type, text) ->
            ChatHistory.add(account, type, text)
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
        // Sessions are lowercase, but friends and channels are listed by the name the account was created with
        val variables = mutableMapOf("account_name" to player.accountName, "previous_name" to player.previousName)
        for (key in keys) {
            variables[key] = player[key] ?: continue
        }
        variables["coin_share_setting"] = player["coin_share_setting", false].toString()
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
        val joined = player == null
        val name = player?.name
        if (player == null) {
            player = Player(accountName = shared.variables["account_name"] ?: shared.account)
            player.client = RelayClient { opcode, type, packet ->
                worlds.send("packet", shared.account, opcode.toString(), type.toString(), Base64.getEncoder().encodeToString(packet), world = shared.world)
            }
            RemotePlayers.add(player)
        }
        RemotePlayers.update(shared)
        // Set directly as nothing should react to changes which happened elsewhere
        for (key in keys) {
            val data = player.variables.data(key)
            val value = shared.variables[key]
            if (value == null) data.remove(key) else data[key] = value
        }
        player.variables.data("coin_share_setting")["coin_share_setting"] = shared.variables["coin_share_setting"].toBoolean()
        player.variables.data("name_history")["name_history"] = listOfNotNull(shared.variables["previous_name"]?.ifEmpty { null })
        player.friends.clear()
        player.friends.putAll(shared.friends)
        player.ignores.clear()
        player.ignores.addAll(shared.ignores)
        val definition = accounts.getByAccount(shared.account)
        if (definition != null && definition.displayName != player.name) {
            accounts.update(shared.account, player.name, definition.displayName)
        }
        val lootRank = accounts.clan(player.name)?.lootRank
        accounts.refreshClan(player)
        val clan = accounts.clan(player.name)
        if (clan != null && clan.lootRank != lootRank) {
            ClanLootShare.checkRank(clan)
        }
        channel(player, shared.channel)
        if (joined || name != player.name) {
            tellFriends(player, name)
        }
    }

    /**
     * Friends are told by the world [player] joined or changed their name on, unless it didn't know about them yet
     * @param previous name the [player] had before if it changed
     */
    private fun tellFriends(player: Player, previous: String?) {
        // The account might not be known here yet if it was only just created
        val definition = AccountDefinition(player.accountName, player.name, player.previousName, "")
        for (friend in Players + Lobby) {
            if (!friend.friend(player)) {
                continue
            }
            val status = toFriend(friend, definition)
            if (previous != null) {
                friend.updateFriend(status.copy(previousName = previous, renamed = true))
            } else if (status.world != 0) {
                friend.updateFriend(status)
            }
        }
    }

    private fun channel(player: Player, owner: String) {
        val previous = player.clan
        if (previous?.owner == owner) {
            return
        }
        val data = player.variables.data("clan")
        data.remove("clan")
        if (previous != null) {
            previous.members.remove(player)
            tellMembers(previous, player, ClanRank.Anyone)
        }
        val clan = accounts.clan(accounts.getByAccount(owner)?.displayName ?: return) ?: return
        data["clan"] = clan
        clan.members.add(player)
        tellMembers(clan, player, clan.getRank(player))
    }

    /**
     * Only those here, as everyone else is told by the world they're on
     */
    private fun tellMembers(clan: Clan, player: Player, rank: ClanRank) {
        val changed = ClanMember.of(player, rank)
        for (member in clan.members) {
            if (member !in RemotePlayers) {
                member.client?.appendClanChat(changed)
            }
        }
    }

    /**
     * Friends and channels were already told by the world they left, unless it crashed
     */
    fun remove(account: String) {
        val player = RemotePlayers.findByAccount(account) ?: return
        val clan = player.clan
        if (clan != null) {
            clan.members.remove(player)
            tellMembers(clan, player, ClanRank.Anyone)
        }
        RemotePlayers.remove(account)
        ChatHistory.clear(player.accountName)
        if (findOnline(player.name) != null) {
            return
        }
        for (friend in Players + Lobby) {
            val rank = friend.friends[player.accountName] ?: continue
            friend.updateFriend(Friend(player.name, player.previousName, rank.value, world = 0))
        }
    }
}
