package world.gregs.voidps.engine.client

import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.network.login.protocol.encode.WorldFlag
import world.gregs.voidps.network.login.protocol.encode.WorldListing

/**
 * The worlds which can be picked from the lobby
 */
fun worldList(): List<WorldListing> = listOf(
    WorldListing(
        id = Settings.world,
        flags = if (World.members) WorldFlag.MEMBERS else 0,
        activity = Settings["world.activity", ""],
        address = Settings["world.address", ""],
        players = Players.count { !it.contains("bot") },
        country = Settings["world.country", 0],
        location = Settings["world.location", ""],
    ),
)
