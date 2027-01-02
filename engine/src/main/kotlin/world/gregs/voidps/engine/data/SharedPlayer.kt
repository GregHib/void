package world.gregs.voidps.engine.data

import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank

/**
 * What other worlds need to know about someone using [world] to show them as a friend or talk to them
 * @param channel account name of the owner of the friends chat they're in
 */
data class SharedPlayer(
    val account: String,
    val world: Int,
    val lobby: Boolean,
    val variables: Map<String, String>,
    val friends: Map<String, ClanRank>,
    val ignores: List<String>,
    val channel: String,
)
