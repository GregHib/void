package content.activity.treasure_trails

import world.gregs.voidps.engine.Script

/**
 * Wizards and double agents sent after players on harder clues
 * https://runescape.wiki/w/Double_agent
 */
class ClueGuardians : Script {
    init {
        npcDeath("saradomin_wizard,zamorak_wizard,double_agent*,guthix_wizard*") {
            owner?.set("clue_guardian_defeated", true)
        }
    }
}
