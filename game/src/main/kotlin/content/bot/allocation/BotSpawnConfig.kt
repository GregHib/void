package content.bot.allocation

/**
 * Shared spawn settings for a [BotSpawnStrategy]
 * @param count target number of bots, overridden by the [countSetting] setting when set
 * @param spawnSeconds seconds between spawns, overridden by the [spawnSecondsSetting] setting when set
 * @param refill keep topping up to [count] as bots leave, otherwise stop once [count] have been spawned
 * @param enabledSetting setting which has to be true for any bots to spawn
 * @param fillAreas areas where bots only make up the numbers, spawning while a real player is there and leaving as more join so that both add up to [count]
 * @param saved whether previously saved bot accounts may be reused (see `bots.spawnSavedChance`)
 * @param starterItems items given to brand-new accounts (and to role bots each time they're provisioned)
 * @param restockAreas areas which re-provision a role bot on entry (e.g. restocking after teleporting out)
 * @param restockOnDeath re-provision a role bot after it dies, disabled for minigames where gear is kept on death (the role still restarts)
 */
data class BotSpawnConfig(
    val id: String,
    val count: Int = 0,
    val countSetting: String? = null,
    val spawnSeconds: Int = 60,
    val spawnSecondsSetting: String? = null,
    val spawnAreas: List<String> = emptyList(),
    val refill: Boolean = false,
    val enabledSetting: String? = null,
    val fillAreas: List<String> = emptyList(),
    val saved: Boolean = false,
    val starterItems: List<Pair<String, Int>> = emptyList(),
    val restockAreas: Set<String> = emptySet(),
    val restockOnDeath: Boolean = true,
)
