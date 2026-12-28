package content.minigame.tai_bwo_wannai_cleanup

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Work around the village earns favour, which the villagers exchange for trading sticks.
 * https://runescape.wiki/w/Tai_Bwo_Wannai_Cleanup?oldid=3793145
 */
class TaiBwoWannaiCleanup : Script {

    init {
        entered("tai_bwo_wannai_cleanup") {
            showFavour()
        }

        exited("tai_bwo_wannai_cleanup") {
            close("tai_bwo_wannai_favour")
        }

        variableSet("tai_bwo_wannai_favour") { _, _, to ->
            set("tai_bwo_wannai_favour_percentage", (to as? Int ?: 0) / 10)
        }

        variableSet("tai_bwo_wannai_cleanup") { _, _, to ->
            if (to == "started" && tile in Areas["tai_bwo_wannai_cleanup"]) {
                showFavour()
            }
        }
    }

    private fun Player.showFavour() {
        if (!reached(this, "started")) {
            return
        }
        open("tai_bwo_wannai_favour")
        set("tai_bwo_wannai_favour_percentage", get("tai_bwo_wannai_favour", 0) / 10)
    }

    companion object {
        const val MAX_FAVOUR = 1000

        /**
         * Whether [player] has got as far as [stage] in helping the village
         */
        fun reached(player: Player, stage: String): Boolean {
            val stages = VariableDefinitions.get("tai_bwo_wannai_cleanup")?.values ?: return false
            return stages.toInt(player["tai_bwo_wannai_cleanup", "unstarted"]) >= stages.toInt(stage)
        }

        fun advance(player: Player, stage: String) {
            if (!reached(player, stage)) {
                player["tai_bwo_wannai_cleanup"] = stage
            }
        }

        /**
         * Rewards [player] with [favour] in tenths of a percent
         */
        fun addFavour(player: Player, favour: Int) {
            val total = (player["tai_bwo_wannai_favour", 0] + favour).coerceAtMost(MAX_FAVOUR)
            player["tai_bwo_wannai_favour"] = total
            if (total == MAX_FAVOUR) {
                // https://youtu.be/FExEB4rrTSA?t=222
                player.message("Your Favour total is now full, you cannot gain any more.")
                player.message("Talk to the villagers to get favour converted to trading sticks.")
                player["they_like_me_they_really_like_me_task"] = true
            }
        }
    }
}
