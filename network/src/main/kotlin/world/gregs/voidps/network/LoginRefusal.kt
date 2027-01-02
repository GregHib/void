package world.gregs.voidps.network

/**
 * Reasons the client explains after [Response.DISALLOWED] (cs2 2946)
 */
object LoginRefusal {
    const val COMBAT_LEVEL = 0
    const val LENT_ITEMS = 1
    const val OUTSIDE_WILDERNESS = 2
    const val SKILL_TOTAL_1000 = 3
    const val SKILL_TOTAL_1500 = 5
}
