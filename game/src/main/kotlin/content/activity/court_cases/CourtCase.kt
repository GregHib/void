package content.activity.court_cases

import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The trial of one case; [CourtTrial] runs the judge's menu and calls these for the case's own words.
 * [evidence] and [witnesses] are the judge's menu options, witnesses in the order of the case's
 * `court_stand_<case>` npc so the right person takes the stand.
 */
interface CourtCase {

    /** Whether the summary is acted out by the player rather than aimed at a juror. */
    val actedSummary: Boolean
        get() = false

    fun evidence(player: Player): List<String>

    fun witnesses(player: Player): List<String>

    /** The player's opening statement when prosecuting. */
    suspend fun Player.opening()

    /** The other side's whole case: the prosecution's when defending, the defence's when prosecuting. */
    suspend fun Player.opposition()

    /** Present the evidence at [index] (from 1) of [evidence]. */
    suspend fun Player.present(index: Int)

    /** Cross-examine the witness at [index] (from 1) of [witnesses]. */
    suspend fun Player.examine(index: Int)

    /** Acts out the summary, returning whether the jury was persuaded. Only called when [actedSummary]. */
    suspend fun Player.act(): Boolean = false

    /** The player's closing statement. */
    suspend fun Player.summary(verdict: Verdict)

    /** What the people in court have to say once the verdict is read. */
    suspend fun Player.aftermath(verdict: Verdict) {
    }
}

enum class Verdict {
    Won,
    Lost,
    Undecided,
}
