package content.social.chat

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.dungeonMembers
import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.bot.chat.BotChat
import content.social.clan.chatType
import content.social.clan.clan
import content.social.ignore.ignores
import content.social.report.isMuted
import content.social.report.sendMuteMessage
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.cache.secure.Huffman
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.instruction
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.update.view.Viewport.Companion.VIEW_RADIUS
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.network.client.instruction.ChatPrivate
import world.gregs.voidps.network.client.instruction.ChatPublic
import world.gregs.voidps.network.client.instruction.ChatTypeChange
import world.gregs.voidps.network.login.protocol.encode.clanChat
import world.gregs.voidps.network.login.protocol.encode.privateChatFrom
import world.gregs.voidps.network.login.protocol.encode.privateChatTo
import world.gregs.voidps.network.login.protocol.encode.publicChat

class Chat(val huffman: Huffman) : Script {

    init {
        playerDespawn {
            ChatHistory.clear(accountName)
        }

        instruction<ChatPrivate> { player ->
            if (player.isMuted) {
                player.sendMuteMessage()
                return@instruction
            }
            if (!canType(player)) {
                return@instruction
            }
            val target = Players.find(friend)
            if (target == null || target.ignores(player)) {
                player.message("Unable to send message - player unavailable.")
                return@instruction
            }
            AuditLog.event(player, "told", target, message)
            ChatHistory.add(player, "private", message)
            val compressed = huffman.compress(message)
            player.client?.privateChatTo(target.name, compressed)
            target.client?.privateChatFrom(player.name, player.rights.ordinal, compressed)
        }

        instruction<ChatTypeChange> { player ->
            player["chat_type"] = when (type) {
                1 -> "clan"
                else -> "public"
            }
        }

        instruction<ChatPublic> { player ->
            if (player.isMuted) {
                player.sendMuteMessage()
                return@instruction
            }
            if (!canType(player)) {
                return@instruction
            }
            val text = if (text.all { it.isUpperCase() }) {
                text.toTitleCase()
            } else {
                text.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }

            when (player.chatType) {
                "public" -> {
                    AuditLog.event(player, "said", text)
                    ChatHistory.add(player, "public", text)
                    val compressed = huffman.compress(text)
                    if (player.inDungeoneering) {
                        for (member in player.dungeonMembers) {
                            if (!member.ignores(player)) {
                                member.client?.publicChat(player.index, effects, player.rights.ordinal, compressed)
                            }
                        }
                    } else {
                        Players.forEachNear(player.tile, VIEW_RADIUS) {
                            if (!it.ignores(player)) {
                                it.client?.publicChat(player.index, effects, player.rights.ordinal, compressed)
                            }
                        }
                        BotChat.heard(player, text)
                    }
                }
                "clan" -> {
                    val clan = player.clan
                    if (clan == null) {
                        player.message("You must be in a clan chat to talk.", ChatType.ClanChat)
                        return@instruction
                    }
                    if (!clan.hasRank(player, clan.talkRank) || !clan.members.contains(player)) {
                        player.message("You are not allowed to talk in this clan chat.", ChatType.ClanChat)
                        return@instruction
                    }
                    AuditLog.event(player, "clan_said", clan, text)
                    ChatHistory.add(player, "clan", text)
                    val compressed = huffman.compress(text)
                    clan.members.filterNot { it.ignores(player) }.forEach { member ->
                        member.client?.clanChat(player.name, member.clan!!.name, player.rights.ordinal, compressed)
                    }
                }
            }
        }
    }

    /**
     * The client doesn't send anything typed by those who can't either
     */
    private fun canType(player: Player) = !Settings["world.quickChat", false] || player.rights != PlayerRights.None
}
