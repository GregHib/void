package content.activity.beacon_network

import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equips
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Storage for twenty spare logs beside each beacon, used while wearing the elite Varrock tasks reward.
 *
 * https://runescape.wiki/w/Beacon_Network?oldid=3838000
 * https://runescape.wiki/w/Transcript:Chest_(All_Fired_Up)
 */
class BeaconChests : Script {

    init {
        for (row in Tables.get("beacons").rows()) {
            val chest = row.rowId.replace("beacon_", "beacon_chest_")
            objectOperate("Open", chest) { (target) ->
                open(target, row.npcOrNull("keeper"))
            }
        }

        objectOperate("Close", "beacon_chest_empty,beacon_chest_*logs") { (target) ->
            anim("open_chest")
            GameObjects.replace(target, target.id.removeSuffix("_opened"))
        }

        objectOperate("Check", "beacon_chest_*logs") { (target) ->
            message("You peer in the chest and find you have $AMOUNT logs of type: ${stored(target).toLowerSpaceCase()}.")
        }

        objectOperate("Take-logs", "beacon_chest_*logs") { (target) ->
            take(target)
        }

        itemOnObjectOperate("*", "beacon_chest_empty,beacon_chest_*logs") { (target, item) ->
            store(target, item)
        }
    }

    private suspend fun Player.open(target: GameObject, keeper: String?) {
        if (!equips("varrock_armour_4")) {
            val shout = if (keeper == null) null else Tables.stringOrNull("beacon_keepers.$keeper.chest")
            if (shout != null) {
                npc<Angry>("${keeper}_3", shout)
            }
            refuse()
            return
        }
        anim("open_chest")
        message("You open the chest.")
        GameObjects.replace(target, "${target.id}_opened", ticks = OPEN_TICKS)
    }

    private fun Player.refuse() = message("You need to claim the reward for the elite set Tasks in Varrock to use this chest.")

    // Open chests are shared by everyone, so the armour has to be checked again when using one
    private fun Player.take(target: GameObject) {
        if (!equips("varrock_armour_4")) {
            refuse()
            return
        }
        val logs = stored(target)
        if (logs == "empty") {
            return
        }
        if (inventory.spaces < AMOUNT) {
            inventoryFull()
            return
        }
        if (inventory.add(logs, AMOUNT)) {
            set("${chest(target)}_logs", "empty")
            message("You take twenty logs from the chest.")
        }
    }

    private fun Player.store(target: GameObject, item: Item) {
        if (!equips("varrock_armour_4")) {
            refuse()
            return
        }
        val logs = if (item.isNote) item.noted?.id else item.id
        if (logs == null || Tables.intOrNull("beacon_logs.$logs.blaze") == null) {
            message("You can't put that in there.")
            return
        }
        if (stored(target) != "empty") {
            message("The chest is already full.")
            return
        }
        if (!inventory.remove(item.id, AMOUNT)) {
            message("You can only store logs in this chest in batches of twenty.")
            return
        }
        set("${chest(target)}_logs", logs)
        message("You add twenty logs to the chest.")
    }

    private fun Player.stored(target: GameObject): String = get("${chest(target)}_logs", "empty")

    private fun chest(target: GameObject) = target.id.removeSuffix("_opened")

    private companion object {
        private const val AMOUNT = 20
        private const val OPEN_TICKS = 500
    }
}
