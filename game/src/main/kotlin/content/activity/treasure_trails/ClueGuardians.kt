package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

/**
 * Wizards and double agents sent after players on harder clues
 * https://runescape.wiki/w/Double_agent
 */
class ClueGuardians : Script {
    init {
        npcDeath("saradomin_wizard,zamorak_wizard,double_agent*,guthix_wizard*") {
            owner?.set("clue_guardian_defeated", get("clue", ""))
        }

        canAttack("saradomin_wizard,zamorak_wizard,double_agent*,guthix_wizard*") { target ->
            if (target.owner != this) {
                message("It's not after you.")
            }
            target.owner == this
        }
    }
}
