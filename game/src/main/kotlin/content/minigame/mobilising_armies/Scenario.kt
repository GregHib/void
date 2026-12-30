package content.minigame.mobilising_armies

import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

/**
 * What one of the four scenarios adds to a battle. Every battle already has squads that move and fight, a clock and
 * the win for the last team with squads left; a scenario adds its map objects, objective and overlay rows.
 * The [NPC] passed to each function is the battle's controller, see [MobilisingArmiesGame].
 *
 * To add a scenario: implement this and list it in [MobilisingArmiesGame.scenarios] under its row id in the
 * mobilising_armies_scenarios table.
 */
internal interface Scenario {

    /**
     * Line of the winner's results scroll when [objective] ended the battle
     */
    val objectiveReason: String
        get() = ""

    /**
     * Whether the scenario's loading card covers the screen as the battle starts
     */
    val card: Boolean
        get() = true

    /**
     * How many of the battle's side tabs [player] starts with, in the order camera, squad commands, special units,
     * squads, forfeit
     */
    fun tabs(player: Player): Int = Int.MAX_VALUE

    /**
     * [player]'s overlay and tabs are in place and they can start giving orders
     */
    fun started(player: Player, game: NPC) {}

    /**
     * [player] is about to give an [order]: "select", "move", "explore", "attack" or the special unit used
     * @return false to refuse it
     */
    fun order(player: Player, game: NPC, order: String): Boolean = true

    /**
     * The tile of the scenario's island the middle of the back row of [colour]'s formation starts on, when it isn't
     * straight out from the army's command tent
     */
    fun start(colour: String): Tile? = null

    /**
     * Prepares the copied map once the teams' squads are in formation, e.g. spawning what isn't part of the map
     */
    fun setup(game: NPC) {}

    /**
     * Called every tick of the battle, [ticks] since it began
     */
    fun tick(game: NPC, ticks: Int) {}

    /**
     * Called once a combat round after the squads have struck
     */
    fun round(game: NPC) {}

    /**
     * An order for [squad] to use a scenario [command] on [target]: the object's option ("Attack", "Collect", "Rescue",
     * "Steal") or the Squad Commands button used on it ("button4", "button5")
     * @return whether the order was given, which counts towards the orders needed to gain rank
     */
    fun command(player: Player, squad: NPC, target: GameObject, command: String): Boolean = false

    /**
     * [squad] was defeated by [colour]'s team, [cause] is "squad" or the special unit that did it
     */
    fun defeated(game: NPC, squad: NPC, colour: String, cause: String) {}

    /**
     * Colour of the team that has completed the scenario's objective, ending the battle
     */
    fun objective(game: NPC): String? = null

    /**
     * How near [colour]'s army is to the scenario's objective, more is nearer
     */
    fun progress(game: NPC, colour: String): Int = 0

    /**
     * Fills the scenario's rows of the battle overlay, called for every commander each round
     */
    fun hud(player: Player, game: NPC) {}
}
