package content.minigame.clan_wars

import content.area.wilderness.inPvp
import content.social.clan.clan
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.type.Delta

enum class ClanWarStage {
    Setup,
    Countdown,
    Fighting,
    Finished,
}

/**
 * One of the clans in a [ClanWar], [side] is the end of the arena they start at
 */
class ClanWarTeam(
    val leader: Player,
    val clan: Clan,
    val side: String,
) {
    val fighters: MutableList<Player> = mutableListOf()
    var kills = 0

    /**
     * Clans are compared by owner as everything else about them can change during a war
     */
    fun includes(player: Player): Boolean = player.clan?.owner == clan.owner
}

/**
 * Shared state for one war, stored on everyone setting it up, fighting or watching as "clan_war".
 */
class ClanWar(challenger: ClanWarTeam, opponent: ClanWarTeam) {
    val id: Int = ++counter
    val teams: List<ClanWarTeam> = listOf(challenger, opponent)
    val viewers: MutableList<Player> = mutableListOf()
    val accepted: MutableSet<ClanWarTeam> = mutableSetOf()
    val rules: MutableMap<String, Int> = mutableMapOf()
    var stage: ClanWarStage = ClanWarStage.Setup

    /**
     * Distance from the arena on the map to the war's own copy of it
     */
    var offset: Delta = Delta.EMPTY

    /**
     * Tick the current stage ends, or -1 if there's no limit
     */
    var end = -1

    val arena: RowDefinition
        get() = Tables.get("clan_wars_arenas").rows()[rule("arena")]

    val knockout: Boolean
        get() = rule("victory") == 0

    /**
     * Kills needed to win, or 0 when that isn't how the war is won
     */
    val target: Int
        get() = EnumDefinitions.get("clan_wars_kill_targets").int(rule("victory"))

    /**
     * Whether players can still enter the battle
     */
    val open: Boolean
        get() = stage == ClanWarStage.Countdown || (stage == ClanWarStage.Fighting && !knockout)

    val players: List<Player>
        get() = teams.flatMap { it.fighters } + viewers

    fun rule(name: String): Int = rules[name] ?: 0

    fun opponent(team: ClanWarTeam): ClanWarTeam = teams.first { it !== team }

    /**
     * The team [player] is currently fighting for
     */
    fun fighting(player: Player): ClanWarTeam? = teams.firstOrNull { player in it.fighters }

    companion object {
        private var counter = 0
        val ruleNames = listOf("victory", "time_limit", "ignore_stragglers", "item_loss", "no_melee", "no_ranged", "magic", "no_summoning", "no_food", "no_potions", "no_prayer", "arena")
    }
}

val Player.clanWar: ClanWar?
    get() = get("clan_war")

/**
 * The team the player is fighting for, or null when they're not in a war or only watching
 */
val Player.clanWarTeam: ClanWarTeam?
    get() = clanWar?.fighting(this)

/**
 * If dying where the player is now loses everything they carry
 */
val Player.losesItemsInWar: Boolean
    get() = clanWar != null && inPvp && get("clan_wars_item_loss", 0) == 1
