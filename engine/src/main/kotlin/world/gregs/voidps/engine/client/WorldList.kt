package world.gregs.voidps.engine.client

import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.MAX_PLAYERS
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
        flags = (if (World.members) WorldFlag.MEMBERS else 0) or (if (Settings["world.lootShare", true]) WorldFlag.LOOT_SHARE else 0),
        activity = Settings["world.activity", "Trade"],
        address = Settings["world.address", ""],
        // By index as the web server lists worlds too, while players come and go on the game thread
        players = (1 until MAX_PLAYERS).count { Players.indexed(it)?.contains("bot") == false },
        country = Settings["world.country", 0],
        location = Settings["world.location", ""],
    ),
)
