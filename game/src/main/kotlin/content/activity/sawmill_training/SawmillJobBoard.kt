package content.activity.sawmill_training

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random

/**
 * A quick and a large job to pick from, new ones go up once a job is finished.
 */
class SawmillJobBoard : Script {

    init {
        objectOperate("Look-at", "sawmill_job_board") {
            open("sawmill_job_board")
        }

        objectOperate("Take-job(quick)", "sawmill_job_board") {
            takeJob("quick")
        }

        objectOperate("Take-job(large)", "sawmill_job_board") {
            takeJob("large")
        }

        interfaceOption("Take Job", "sawmill_job_board:quick_accept") {
            takeJob("quick")
        }

        interfaceOption("Take Job", "sawmill_job_board:large_accept") {
            takeJob("large")
        }

        interfaceOpened("sawmill_job_board") {
            if (get("sawmill_job", false)) {
                showJob()
            } else {
                rollOffers()
                interfaces.sendText("sawmill_job_board", "quick_text", offer("sawmill_target"))
                interfaces.sendText("sawmill_job_board", "large_text", offer("sawmill_large"))
            }
        }

        interfaceOption("Close", "sawmill_job_board:close") {
            close("sawmill_job_board")
        }

        variableSet("sawmill_job") { _, _, to ->
            if (to == true) {
                open("sawmill_job_overlay")
            } else {
                close("sawmill_job_overlay")
            }
        }
    }

    private fun Player.takeJob(size: String) {
        if (get("sawmill_job", false)) {
            message("You already have a job!") // Line from another server, not found in a recording
            return
        }
        rollOffers()
        if (size == "large") {
            for (plank in Tables.get("sawmill_planks").rows()) {
                val type = plank.string("type")
                set("sawmill_target_$type", get("sawmill_large_$type", 0))
            }
        }
        set("sawmill_large_job", size == "large")
        set("sawmill_job", true)
        close("sawmill_job_board")
    }

    private fun Player.offer(variable: String): String = Tables.get("sawmill_planks").rows().joinToString("<br>") {
        val type = it.string("type")
        "${planks(get("${variable}_$type", 0))} x ${type.replaceFirstChar(Char::uppercase)} Plank"
    }

    private fun Player.showJob() {
        val size = if (get("sawmill_large_job", false)) "large" else "quick"
        val other = if (size == "large") "quick" else "large"
        for (component in listOf("quick_accept", "quick_accept_text", "large_accept", "large_accept_text")) {
            interfaces.sendVisibility("sawmill_job_board", component, false)
        }
        interfaces.sendVisibility("sawmill_job_board", "${other}_dim", true)
        // The quick offer is overwritten by the targets of a large job
        interfaces.sendText("sawmill_job_board", "${other}_text", if (other == "large") offer("sawmill_large") else "")
        val progress = Tables.get("sawmill_planks").rows().joinToString("<br>") {
            "${SawmillCart.count(this, it)}/${SawmillCart.target(this, it)} ${it.string("type").replaceFirstChar(Char::uppercase)} plank"
        }
        interfaces.sendText("sawmill_job_board", "${size}_text", progress)
    }

    private fun Player.rollOffers() {
        if (get("sawmill_offers", false)) {
            return
        }
        rollOffer("quick", "sawmill_target")
        rollOffer("large", "sawmill_large")
        set("sawmill_offers", true)
    }

    /**
     * Shares out the cuts of a job between the types five planks at a time.
     */
    private fun Player.rollOffer(size: String, variable: String) {
        val cuts = Tables.get("sawmill_cuts").rows()
        val planks = cuts.associateTo(mutableMapOf()) { it.rowId to it.int("minimum") }
        var remaining = Tables.int("sawmill_jobs.$size.cuts") - cuts.sumOf { it.int("minimum") / it.int("per_cut") }.toDouble()
        while (remaining > 0) {
            val cut = cuts.filter { planks.getValue(it.rowId) < it.int("maximum") }.random(random)
            planks[cut.rowId] = planks.getValue(cut.rowId) + BATCH
            remaining -= BATCH / cut.int("per_cut").toDouble()
        }
        val groove = planks.getValue("tooth_and_groove")
        // Tooth planks spoil more so fewer are wanted, by 5 or 10 or rarely 15
        val tooth = (groove - toothDifference.random(random)).coerceAtLeast(BATCH)
        set("${variable}_short", stored(planks.getValue("straight")))
        set("${variable}_long", stored(planks.getValue("straight")))
        set("${variable}_diagonal", stored(planks.getValue("diagonal")))
        set("${variable}_tooth", stored(tooth))
        set("${variable}_groove", stored(groove))
        set("${variable}_curved", stored(planks.getValue("curve")))
    }

    private val toothDifference = listOf(5, 5, 5, 5, 10, 10, 10, 10, 15)

    private fun stored(planks: Int): Int = planks / BATCH - 1

    companion object {
        private const val BATCH = 5

        /**
         * Planks a stored target or offer stands for, the client works out the overlay the same way.
         */
        fun planks(stored: Int): Int = (stored + 1) * BATCH
    }
}
