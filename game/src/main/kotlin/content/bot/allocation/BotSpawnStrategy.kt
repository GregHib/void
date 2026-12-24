package content.bot.allocation

import content.bot.Bot
import world.gregs.voidps.engine.data.Settings

/**
 * Strategy for how many bots spawn into a part of the world and which role each is given.
 */
sealed class BotSpawnStrategy(val config: BotSpawnConfig) {
    val id: String
        get() = config.id

    val count: Int
        get() = when {
            config.enabledSetting != null && !Settings[config.enabledSetting, false] -> 0
            config.countSetting != null -> Settings[config.countSetting, config.count]
            else -> config.count
        }

    val spawnSeconds: Int
        get() = config.spawnSecondsSetting?.let { Settings[it, config.spawnSeconds] } ?: config.spawnSeconds

    /**
     * The role a newly spawned bot should be given considering the current [members], or null to let it pick activities freely.
     */
    abstract fun allocate(members: List<Bot>): BotRole?

    open fun role(id: String): BotRole? = null
}
