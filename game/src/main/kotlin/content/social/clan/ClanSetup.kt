package content.social.clan

import content.entity.player.dialogue.type.stringEntry
import content.social.friend.FriendsList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.hasMenuOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.RemotePlayers
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.network.login.protocol.encode.leaveClanChat
import world.gregs.voidps.network.login.protocol.encode.updateClanChat

class ClanSetup(
    val accounts: AccountStorage,
    val worlds: Worlds,
    val definitions: AccountDefinitions,
) : Script {

    // Offline accounts are loaded, changed and saved again so changes made at the same time would overwrite each other
    private val saving = Mutex()

    init {
        interfaceOption("Clan Setup", "clan_chat:settings") {
            if (hasMenuOpen()) {
                message("Please close the interface you have open before using Clan Chat setup.")
                return@interfaceOption
            }
            open("clan_chat_setup")
        }

        interfaceOpened("clan_chat_setup") { id ->
            val clan = setupClan ?: return@interfaceOpened
            interfaces.apply {
                sendText(id, "name", clan.name.ifBlank { "Chat disabled" })
                sendText(id, "enter", clan.joinRank.string)
                sendText(id, "talk", clan.talkRank.string)
                sendText(id, "kick", clan.kickRank.string)
                sendText(id, "loot", clan.lootRank.string)
            }
            sendCoinShare(coinShare(clan))
        }

        interfaceOption(id = "clan_chat_setup:enter") {
            val clan = setupClan ?: return@interfaceOption
            val rank = ClanRank.from(it.option)
            if (rank == ClanRank.None) {
                return@interfaceOption
            }
            clan.joinRank = rank
            save(clan, "clan_join_rank", rank.name)
            interfaces.sendText(it.id, it.component, it.option)
            for (member in clan.members.toList()) {
                if (!clan.hasRank(member, rank)) {
                    FriendsList.leaveClan(member, true)
                }
            }
        }

        interfaceOption(id = "clan_chat_setup:talk") {
            val clan = setupClan ?: return@interfaceOption
            val rank = ClanRank.from(it.option)
            if (rank == ClanRank.None) {
                return@interfaceOption
            }
            clan.talkRank = rank
            save(clan, "clan_talk_rank", rank.name)
            interfaces.sendText(it.id, it.component, it.option)
        }

        interfaceOption(id = "clan_chat_setup:kick") {
            val clan = setupClan ?: return@interfaceOption
            val rank = ClanRank.from(it.option)
            if (rank.value <= ClanRank.Recruit.value) {
                return@interfaceOption
            }
            clan.kickRank = rank
            save(clan, "clan_kick_rank", rank.name)
            interfaces.sendText(it.id, it.component, it.option)
            updateUI(clan)
        }

        interfaceOption(id = "clan_chat_setup:loot") {
            val clan = setupClan ?: return@interfaceOption
            val rank = ClanRank.from(it.option)
            if (rank == ClanRank.Anyone || rank == ClanRank.Owner) {
                return@interfaceOption
            }
            clan.lootRank = rank
            save(clan, "clan_loot_rank", rank.name)
            interfaces.sendText(it.id, it.component, it.option)
            getOrPut("clan_loot_rank_changes") { mutableListOf<Clan>() }.add(clan)
            softTimers.start("clan_loot_rank_update")
            message("Changes will take effect on your clan in the next 60 seconds.", ChatType.ClanChat)
        }

        interfaceOption(id = "clan_chat_setup:coin_share") {
            val clan = setupClan ?: return@interfaceOption
            val coinShare = !coinShare(clan)
            save(clan, "coin_share_setting", coinShare)
            sendCoinShare(coinShare)
            getOrPut("clan_coin_share_changes") { mutableListOf<Pair<Clan, Boolean>>() }.add(clan to coinShare)
            softTimers.start("clan_coin_share_update")
            message("Changes will take effect on your clan in the next 60 seconds.", ChatType.ClanChat)
        }

        interfaceOption("Set prefix", "clan_chat_setup:name") {
            val clan = setupClan ?: return@interfaceOption
            val name = stringEntry("Enter chat prefix:")
            if (name.length > 12) {
                message("Name too long. A channel name cannot be longer than 12 characters.", ChatType.ClanChat)
                return@interfaceOption
            }
            if (name.contains("mod", true) || name.contains("staff", true) || name.contains("admin", true)) {
                message("Name contains a banned word. Please try another name.", ChatType.ClanChat)
                return@interfaceOption
            }
            clan.name = name
            save(clan, "clan_name", name)
            interfaces.sendText(it.id, it.component, name)
            updateUI(clan)
        }

        interfaceClosed("clan_chat_setup") {
            sendScript("clear_dialogues")
        }

        interfaceOption("Disable", "clan_chat_setup:name") {
            val clan = setupClan ?: return@interfaceOption
            clan.name = ""
            save(clan, "clan_name", "")
            interfaces.sendText(it.id, it.component, "Chat disabled")
            for (member in clan.members) {
                member.remove<Clan>("clan")
                member.clear("clan_chat")
                member.message("You have been kicked from the channel.", ChatType.ClanChat)
                member.client?.leaveClanChat()
                if (member in RemotePlayers) {
                    worlds.send("left_channel", member.accountName)
                }
            }
            clan.members.clear()
        }

        worlds.receive("channel_setting") { (owner, variable, value) ->
            change(definitions.clan(definitions.getByAccount(owner)?.displayName ?: return@receive) ?: return@receive, variable, value)
        }
    }

    /**
     * Applies a setting changed on another world while the owner was offline, members were told by that world
     */
    private fun change(clan: Clan, variable: String, value: String) {
        when (variable) {
            "clan_name" -> clan.name = value
            "clan_join_rank" -> clan.joinRank = ClanRank.valueOf(value)
            "clan_talk_rank" -> clan.talkRank = ClanRank.valueOf(value)
            "clan_kick_rank" -> clan.kickRank = ClanRank.valueOf(value)
            "clan_loot_rank" -> {
                clan.lootRank = ClanRank.valueOf(value)
                ClanLootShare.checkRank(clan)
            }
            "coin_share_setting" -> clan.coinShare = value.toBoolean()
        }
    }

    /**
     * Settings belong to the owner of the [clan], who might be offline when an admin changes them
     */
    private fun save(clan: Clan, variable: String, value: Any) {
        // Those saved for the last time are offline already
        val owner = Players.findByAccount(clan.owner)?.takeUnless { it["logout_saved", false] }
        if (owner != null) {
            owner[variable] = value
            return
        }
        Script.launch {
            saving.withLock {
                accounts.edit(
                    clan.owner,
                    online = { it[variable] = value },
                    offline = { it.copy(variables = it.variables + (variable to value)) },
                )
                worlds.send("channel_setting", clan.owner, variable, value.toString())
            }
        }
    }

    /**
     * The coin share setting of the [clan], including a change which hasn't taken effect yet
     */
    private fun Player.coinShare(clan: Clan): Boolean {
        val owner = Players.findByAccount(clan.owner)
        if (owner != null) {
            return owner["coin_share_setting", false]
        }
        val changes: List<Pair<Clan, Boolean>> = get("clan_coin_share_changes") ?: emptyList()
        return changes.lastOrNull { it.first === clan }?.second ?: clan.coinShare
    }

    private fun Player.sendCoinShare(coinShare: Boolean) {
        VariableDefinitions.get("coin_share_setting")?.send(client ?: return, coinShare)
    }

    fun updateUI(clan: Clan) {
        val membersList = clan.members.map { ClanMember.of(it, clan.getRank(it)) }
        for (member in clan.members) {
            member.client?.updateClanChat(clan.ownerDisplayName, clan.name, clan.kickRank.value, membersList)
        }
    }
}
