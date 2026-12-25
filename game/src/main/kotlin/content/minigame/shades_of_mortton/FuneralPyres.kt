package content.minigame.shades_of_mortton

import content.entity.gfx.areaGfx
import content.entity.player.inv.item.drop
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.type.Tile

/**
 * Cremating shades on the funeral pyres around Mort'ton.
 * Messages: https://youtu.be/qmRgP3-QtGc?t=212
 * What a player has placed is kept in their variables by the tile of the pyre, so only they can use it.
 */
class FuneralPyres(val drops: DropTables) : Script {

    init {
        val rows = Tables.get("funeral_pyre_logs").rows()

        itemOnObjectOperate(rows.joinToString(",") { it.rowId }, "funeral_pyre") {
            placeLogs(it.target, it.item.id, it.slot)
        }

        itemOnObjectOperate(REMAINS, rows.joinToString(",") { it.obj("pyre") }) {
            placeRemains(it.target, it.item.id, it.slot)
        }

        val loaded = rows.joinToString(",") { it.obj("pyre_remains") }

        objectOperate("Light", loaded) { (target) ->
            light(target)
        }

        itemOnObjectOperate("tinderbox", loaded) { (target) ->
            light(target)
        }
    }

    private suspend fun Player.placeLogs(pyre: GameObject, logs: String, slot: Int) {
        if (!questCompleted("shades_of_mortton")) {
            message("You need to complete the Shades of Mort'ton quest to do that.") // TODO proper message
            return
        }
        val row = Rows.get("funeral_pyre_logs.$logs")
        if (!has(Skill.Firemaking, row.int("level"), message = true)) {
            return
        }
        // Someone else could have used it whilst arriving
        if (!GameObjects.contains(pyre) || !inventory.remove(slot, logs)) {
            return
        }
        anim("take")
        message("You put some logs on the pyre.")
        place(pyre, row.obj("pyre"))
        set(logsKey(pyre), logs)
    }

    private suspend fun Player.placeRemains(pyre: GameObject, remains: String, slot: Int) {
        val row = logs(pyre) ?: return
        if (row.int(remains) == 0) {
            message("These logs aren't strong enough to burn those remains.") // TODO proper message
            return
        }
        if (!inventory.remove(slot, remains)) {
            return
        }
        anim("take")
        message("You place the shade's remains on the logs.")
        place(pyre, row.obj("pyre_remains"))
        set(remainsKey(pyre), remains)
    }

    private suspend fun Player.light(pyre: GameObject) {
        val row = logs(pyre) ?: return
        if (!inventory.contains("tinderbox")) {
            message("You need a tinderbox to light the pyre.") // TODO proper message
            return
        }
        if (!has(Skill.Firemaking, row.int("level"), message = true)) {
            return
        }
        val chance = Tables.intRange("firemaking.${row.item("logs")}.chance")
        message("You attempt to light the funeral pyre.")
        do {
            anim("light_fire")
            pause(3)
            // It might not have been lit in time
            if (!awaitDialogues() || !GameObjects.contains(pyre) || tile.distanceTo(along(pyre, 1)) > 2) {
                clearAnim()
                return
            }
        } while (!Level.success(levels.get(Skill.Firemaking), chance))
        cremate(pyre, row, get<String>(remainsKey(pyre)) ?: return)
    }

    private fun Player.cremate(pyre: GameObject, row: RowDefinition, remains: String) {
        clear(logsKey(pyre))
        clear(remainsKey(pyre))
        clearAnim()
        exp(Skill.Firemaking, row.int("burn_xp") / 10.0)
        exp(Skill.Prayer, row.int(remains) / 10.0)
        pyre.replace(pyre.id, ticks = BURN_TICKS)
        val centre = along(pyre, 1)
        areaGfx("funeral_pyre_fire", centre)
        NPCs.add("shade_spirit", centre, ticks = SPIRIT_TICKS).anim("shade_spirit_ascend")
        val stand = stand(pyre)
        val reward = drops.getValue("${remains.removeSuffix("_remains")}_cremation").roll(player = this).first().toItem()
        // Queued on the world as the reward shouldn't be lost by walking away or logging out
        World.queue("cremation_${pyre.tile.id}", BURN_TICKS) {
            areaGfx("flamtaer_puff", stand)
            drop(stand, reward.id, reward.amount, revealTicks = FloorItems.NEVER, disappearTicks = REWARD_TICKS)
        }
    }

    /**
     * The logs the player has placed on [pyre]
     */
    private fun Player.logs(pyre: GameObject): RowDefinition? {
        val logs: String? = get(logsKey(pyre))
        if (logs == null) {
            message("This isn't your pyre.") // TODO proper message
            return null
        }
        return Rows.get("funeral_pyre_logs.$logs")
    }

    /**
     * Anything not lit in time is lost
     */
    private fun Player.place(pyre: GameObject, id: String) {
        pyre.replace(id, ticks = PYRE_TICKS) {
            clear(logsKey(pyre))
            clear(remainsKey(pyre))
        }
    }

    /**
     * The stone stand at the foot of the [pyre]
     */
    private fun stand(pyre: GameObject): Tile = if (pyre.rotation <= 1) along(pyre, 3) else along(pyre, -1)

    /**
     * A tile lengthways along the [pyre], which is three tiles long
     */
    private fun along(pyre: GameObject, offset: Int): Tile = if (pyre.rotation % 2 == 0) pyre.tile.addY(offset) else pyre.tile.addX(offset)

    private fun logsKey(pyre: GameObject) = "funeral_pyre_logs_${pyre.tile.id}"

    private fun remainsKey(pyre: GameObject) = "funeral_pyre_remains_${pyre.tile.id}"

    companion object {
        private const val REMAINS = "loar_remains,phrin_remains,riyl_remains,asyn_remains,fiyr_remains"

        // "the funeral pyre will despawn after about 30 seconds" https://runescape.wiki/w/Shades_of_Mort'ton_(minigame)
        private const val PYRE_TICKS = 50
        private const val BURN_TICKS = 4
        private const val SPIRIT_TICKS = 6

        // TODO how long rewards stay on the stand in 2011 is a guess, "there is a chance they will vanish if you take too long"
        private const val REWARD_TICKS = 200
    }
}
