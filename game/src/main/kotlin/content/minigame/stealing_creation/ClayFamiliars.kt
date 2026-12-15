package content.minigame.stealing_creation

import content.skill.summoning.FamiliarSpecialMoves
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.clear

/**
 * Clay familiars carry items for their summoner, the clay deposit scroll sends everything they carry to the team's base.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Summoning
 */
class ClayFamiliars : Script {

    init {
        FamiliarSpecialMoves.instant(*(1..5).map { "clay_familiar_class_${it}_familiar" }.toTypedArray()) {
            if (StealingCreation.controller(this) == null) {
                return@instant false
            }
            val items = beastOfBurden.items.filter { it.isNotEmpty() }
            if (items.isEmpty()) {
                message("Your familiar isn't carrying anything.") // TODO proper message
                return@instant false
            }
            beastOfBurden.clear()
            for (item in items) {
                BaseTables.store(this, item.id, item.amount)
            }
            message("Your familiar has deposited his inventory back to the base.")
            true
        }
    }
}
