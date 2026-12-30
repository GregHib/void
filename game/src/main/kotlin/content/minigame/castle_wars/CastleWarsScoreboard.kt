package content.minigame.castle_wars

import content.minigame.castle_wars.CastleWars.Companion.lanthus
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The boards in the lobby showing how many games each team has won.
 */
class CastleWarsScoreboard : Script {
    init {
        objectOperate("View", "scoreboard_castle_wars") {
            showWins()
        }

        interfaceOption("Close", "dialogue_castlewars_score:close") {
            close("dialogue_castlewars_score")
        }
    }

    private fun Player.showWins() {
        // TODO how long a season lasted is unknown. The totals start again when the server does as a guess, going by them
        // falling from 50 to 36 between https://oldschool.runescape.wiki/w/File:Scoreboard_(Castle_Wars)_interface.png's two versions
        val lanthus = lanthus()
        open("dialogue_castlewars_score")
        interfaces.sendText("dialogue_castlewars_score", "saradomin_wins", "Saradomin: ${lanthus["castle_wars_saradomin_wins", 0]}")
        interfaces.sendText("dialogue_castlewars_score", "zamorak_wins", "Zamorak: ${lanthus["castle_wars_zamorak_wins", 0]}")
    }
}
