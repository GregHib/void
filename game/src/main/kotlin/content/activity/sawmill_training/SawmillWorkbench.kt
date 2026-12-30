package content.activity.sawmill_training

import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.statement
import content.skill.woodcutting.Woodcutting
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.weakQueue

/**
 * Cuts planks into the types a job asks for, which end up in the cart as long as there's room.
 * Speeds and messages: https://www.youtube.com/watch?v=tRyF-mmPLJc&t=305
 */
class SawmillWorkbench : Script {

    init {
        objectOperate("Cut-planks", "sawmill_workbench") {
            openWorkbench()
        }

        itemOnObjectOperate("plank_2", "sawmill_workbench") {
            openWorkbench()
        }

        interfaceOption("Close", "sawmill_workbench:close") {
            close("sawmill_workbench")
        }

        interfaceOption("*", "sawmill_workbench:straight,sawmill_workbench:diagonal,sawmill_workbench:curve,sawmill_workbench:tooth_and_groove") {
            val amount = when (it.option) {
                "Make 1" -> 1
                "Make 5" -> 5
                "Make 10" -> 10
                "Make X" -> intEntry("Enter amount:")
                "Make All" -> Int.MAX_VALUE
                else -> return@interfaceOption
            }
            val cut = Rows.get("sawmill_cuts.${it.component}")
            close("sawmill_workbench")
            weakQueue("sawmill_cut") {
                cutPlanks(cut, amount)
            }
        }
    }

    private suspend fun Player.openWorkbench() {
        if (!get("sawmill_job", false)) {
            // Line from another server, not found in a recording
            statement("You should get a job from the job board first.")
            return
        }
        open("sawmill_workbench")
    }

    private suspend fun Player.cutPlanks(cut: RowDefinition, amount: Int) {
        val planks = cut.itemList("planks")
        var remaining = amount
        var loop = ""
        var sawing = 0
        while (remaining-- > 0) {
            val crystal = inventory.contains("crystal_saw")
            if (!crystal && !inventory.contains("saw")) {
                message("You need a saw to cut the planks.") // Line from another server, not found in a recording
                break
            }
            if (!inventory.contains("plank_2")) {
                message("You have run out of planks.")
                break
            }
            if (overflow(planks) > inventory.spaces + 1) {
                message("Your inventory is full.")
                break
            }
            if (GameLoop.tick >= sawing) {
                gfx("plank_${cut.rowId}_cut$loop")
                sawing = GameLoop.tick + anim("${if (crystal) "crystal_saw" else "saw"}_${cut.rowId}_cut$loop")
                loop = "_loop"
            }
            pause(2)
            if (!inventory.remove("plank_2")) {
                break
            }
            cutPlank(cut, planks, crystal)
        }
        clearAnim()
    }

    private fun Player.cutPlank(cut: RowDefinition, planks: List<String>, crystal: Boolean) {
        val level = levels.get(Skill.Woodcutting)
        val chances = listOfNotNull(cut.intRange("chance"), cut.intRangeOrNull("second_chance"))
        val made = planks.filterIndexed { index, _ -> Level.success(level, chances[index]) }
        for (plank in made) {
            if (!SawmillCart.add(this, plank)) {
                inventory.add(plank)
            }
        }
        when (made.size) {
            // Nothing is gained for a cut with either side ruined
            planks.size -> exp(Skill.Woodcutting, cut.int("xp") / 10.0 * (if (crystal) 2 else 1) * Woodcutting.lumberjackBonus(this))
            0 -> message("You accidentally ruin the plank.")
            else -> message("You accidentally ruin one side of the plank.")
        }
    }

    /**
     * How many of the [planks] made by a cut the cart won't have room for.
     */
    private fun Player.overflow(planks: List<String>): Int = planks.distinct().sumOf { plank ->
        (planks.count { it == plank } - SawmillCart.space(this, Rows.get("sawmill_planks.$plank"))).coerceAtLeast(0)
    }
}
