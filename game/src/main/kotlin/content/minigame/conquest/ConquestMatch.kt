package content.minigame.conquest

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.Inventory

/**
 * Shared state for a Conquest between two players, stored on both as "conquest_match" from the challenge until the battle ends.
 * Battles against the bot have none.
 */
class ConquestMatch(
    var challenger: Player,
    var challenged: Player,
    val staked: Boolean,
    val autoMatched: Boolean = false,
) {
    val accepted: MutableSet<String> = mutableSetOf()
    var stage: Stage = Stage.Options

    /**
     * Account name of the player who logged out mid-battle, they have [ConquestDiplomacy] to thank for the time to return
     */
    var absent: String? = null

    /**
     * Rankings when the battle began, an absent player's can't be read
     */
    val rankings: MutableMap<String, Int> = mutableMapOf()

    val players: List<Player>
        get() = listOf(challenger, challenged)

    val screen: String
        get() = if (staked) "conquest_stake_options" else "conquest_options"

    val confirmScreen: String
        get() = if (staked) "conquest_stake_confirm" else "conquest_options_confirm"

    fun opponent(player: Player): Player = if (player === challenger) challenged else challenger

    fun replace(accountName: String, player: Player) {
        if (challenger.accountName == accountName) {
            challenger = player
        } else {
            challenged = player
        }
    }

    enum class Stage {
        Options,
        Confirm,
        Battle,
        Finished,
    }
}

val Player.conquestMatch: ConquestMatch?
    get() = get("conquest_match")

val Player.conquestStake: Inventory
    get() = inventories.inventory("conquest_stake", false)

val Player.otherConquestStake: Inventory
    get() = inventories.inventory("conquest_stake", true)
