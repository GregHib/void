package content.minigame.herblore_habitat

import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Resets every Wednesday at midnight, giving the player's god jadinkos new tastes
 * https://runescape.wiki/w/Herblore_Habitat?oldid=3875073#Weekly_experience
 * https://runescape.wiki/w/Jadinko/Combinations?oldid=3885079
 */
fun Player.updateJadinkoWeek() {
    // 1970-01-07 was a Wednesday
    val week = ((LocalDate.now(ZoneOffset.UTC).toEpochDay() + 1) / 7).toInt()
    if (get("jadinko_week", -1) == week) {
        return
    }
    clear("jadinkos_caught")
    clear("jadinko_reward_claimed")
    clear("god_jadinko_reward_claimed")
    val trees = listOf("apple", "banana", "orange", "none")
    val shared = trees.random(random)
    // Every colour of flower attracts one of the gods
    val flowers = mutableListOf("red", "blue", "green")
    for (god in listOf("saradomin", "guthix", "zamorak")) {
        set("jadinko_${god}_flower", flowers.removeAt(random.nextInt(flowers.size)))
        set("jadinko_${god}_feature", (Tables.get("habitat_features").rows().map { it.rowId } + "none").random(random))
        set("jadinko_${god}_bush", listOf("lergberry", "kalferberry", "none").random(random))
        // All three usually like the same tree, with "a very low chance" of a different one
        // None differed in five weeks of https://runescape.wiki/w/User:Urbancowgurl777/GodJadinkoCombos TODO exact chance
        set("jadinko_${god}_tree", if (random.nextInt(25) == 0) trees.random(random) else shared)
    }
    set("jadinko_week", week)
}

fun Player.caughtJadinkos(god: Boolean): Boolean = Tables.get("jadinkos").rows().all { it.bool("god") != god || containsVarbit("jadinkos_caught", it.rowId) }

suspend fun Player.recordJadinko(species: String) {
    updateJadinkoWeek()
    if (containsVarbit("jadinkos_caught", species)) {
        return
    }
    addVarbit("jadinkos_caught", species)
    val god = Tables.bool("jadinkos.$species.god")
    if (!caughtJadinkos(god = false)) {
        return
    }
    // https://runescape.wiki/w/Transcript:Papa_Mambo
    if (!god) {
        npc<Laugh>("papa_mambo_kharazi_jungle", "Heh heh heh, well done! You have caught all of the normal jadinkos this week. Come talk to me for your reward.")
    } else if (caughtJadinkos(god = true)) {
        npc<Laugh>("papa_mambo_kharazi_jungle", "Heh heh heh. I's impressed. You have caught not only the normal jadinko, but the powerful ones as well. I's got an extra special reward for that feat.")
    }
}
