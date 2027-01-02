package content.minigame.shades_of_mortton

import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.items
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * Each chest is opened by the shade key with the same metal and colour, which is used up.
 * Messages: https://youtu.be/pf9_Jbnf9i4?t=55
 */
class ShadeChests(val drops: DropTables) : Script {

    init {
        objectOperate("Open", "shade_chest_*_closed") { (target) ->
            open(target)
        }

        itemOnObjectOperate(obj = "shade_chest_*_closed") {
            open(it.target)
        }
    }

    private suspend fun Player.open(chest: GameObject) {
        val (metal, colour) = chest.id.removePrefix("shade_chest_").removeSuffix("_closed").split("_")
        val key = "${metal}_key_$colour"
        if (!inventory.remove(key)) {
            message("You don't have the correct key.")
            message("You need a $metal key with a $colour trim to open this chest.")
            return
        }
        anim("open_chest")
        sound("chest_open")
        chest.replace(chest.id.replace("_closed", "_opened"), ticks = 3)
        val treasure = treasure(metal, colour)
        give(treasure)
        val value = random.nextInt(Tables.intRange("shade_chests.$metal.value")) - treasure.def.cost * treasure.amount
        val coins = (value / 3).coerceAtLeast(0)
        AuditLog.event(this, "shade_chest", key, treasure, coins)
        if (coins > 0) {
            addOrDrop("coins", coins)
            items(treasure.id, "coins_7", "You find some treasure and $coins gold coins. The key strangely dissolves into the chest lock.")
        } else {
            item(treasure.id, "You find some treasure. The key strangely dissolves into the chest lock.")
        }
        // "The extra reward is random, and only seems to happen about 50% of the time" https://runescape.wiki/w/Shade_key?oldid=3586742
        if (random.nextBoolean()) {
            val paste = random.nextInt(Tables.intRange("shade_chests.$metal.swamp_paste"))
            addOrDrop("swamp_paste", paste)
            item("swamp_paste", "You find $paste swamp paste in the bottom of the chest.") // TODO proper message
        }
    }

    private fun Player.give(item: Item) {
        if (item.def.stackable == 1) {
            addOrDrop(item.id, item.amount)
        } else {
            repeat(item.amount) { addOrDrop(item.id) }
        }
    }

    /**
     * Rolls again when it lands on a clue scroll the player already has
     */
    private fun Player.treasure(metal: String, colour: String): Item {
        val table = drops.getValue("shade_${metal}_chest_$colour")
        while (true) {
            return table.roll(player = this).firstOrNull()?.toItem() ?: continue
        }
    }
}
