package content.area.fremennik_province.miscellania

import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnObjectInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.Timer

/**
 * The herb and flax garden outside of Miscellania's castle and the farm in the south of Etceteria.
 * Each players patches are their own and go back to needing work after a while.
 */
class KingdomPatches : Script {

    init {
        objectOperate("Rake", "kingdom_patch_weedy_*") { (target) ->
            rake(target.id)
        }

        itemOnObjectOperate("rake", "kingdom_patch_flax_*,kingdom_patch_herbs_*,kingdom_patch_weedy_*") {
            rake(it.target.id)
        }

        itemOnObjectOperate("watering_can_*", "kingdom_patch_dry_*", handler = ::water)

        itemOnObjectOperate("compost,supercompost", "kingdom_patch_barren_*", handler = ::compost)

        timerStart("kingdom_patches") { REGROW_TICKS }

        timerTick("kingdom_patches", ::regrow)
    }

    private fun Player.rake(patch: String) {
        if (!inventory.contains("rake")) {
            message("You need a rake to weed a farming patch")
            return
        }
        val row = work(this, patch) ?: return
        anim("farming_raking")
        sound("farming_raking")
        weakQueue("kingdom_rake", 3) {
            if (Level.success(levels.get(Skill.Farming), 180..255)) {
                addOrDrop("weeds")
                tended(this, patch, row)
            }
            if (get(patch, 0) < row.int("steps")) {
                rake(patch)
            }
        }
    }

    private suspend fun water(player: Player, interact: ItemOnObjectInteract) {
        val patch = interact.target.id
        val row = work(player, patch) ?: return
        if (!player.inventory.discharge(player, interact.slot)) {
            return
        }
        player.anim("farming_watering")
        player.sound("farming_watering")
        player.delay(2)
        tended(player, patch, row)
    }

    private suspend fun compost(player: Player, interact: ItemOnObjectInteract) {
        val patch = interact.target.id
        val row = work(player, patch) ?: return
        if (!player.inventory.replace(interact.slot, interact.item.id, "bucket")) {
            return
        }
        player.anim("farming_pour_water")
        player.sound("farming_compost")
        player.delay(2)
        tended(player, patch, row)
    }

    /**
     * The row of the [patch] if there's work left which the player is able and allowed to do
     */
    private fun work(player: Player, patch: String): RowDefinition? {
        val row = Rows.get("kingdom_patches.${patch.removePrefix("kingdom_patch_")}")
        if (KingdomHelp.refused(player, row) || !player.has(Skill.Herblore, row.int("herblore"), message = true)) {
            return null
        }
        if (player[patch, 0] >= row.int("steps")) {
            player.message(row.string("done"))
            return null
        }
        return row
    }

    private fun tended(player: Player, patch: String, row: RowDefinition) {
        player[patch] = player[patch, 0] + 1
        player.timers.startIfAbsent("kingdom_patches")
        player.exp(Skill.Farming, KingdomHelp.EXPERIENCE)
        KingdomHelp.thank(player, row, 1)
    }

    private fun regrow(player: Player): Int {
        var tended = false
        for (row in Tables.get("kingdom_patches").rows()) {
            val patch = "kingdom_patch_${row.rowId}"
            val steps = player[patch, 0]
            if (steps == 0) {
                continue
            }
            player[patch] = steps - 1
            tended = tended || steps > 1
        }
        return if (tended) Timer.CONTINUE else Timer.CANCEL
    }

    private companion object {
        // https://oldschool.runescape.wiki/w/Dry_patch TODO the time weeds take to grow back is assumed to be the same
        private const val REGROW_TICKS = 50
    }
}
