package content.area.asgarnia.falador.party_room

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

class PartyBalloon : Script {

    init {
        objectOperate("Burst", "party_balloon_*") { (target) ->
            burst(target)
        }
    }

    private suspend fun Player.burst(balloon: GameObject) {
        // Someone else got to it first
        if (!GameObjects.contains(balloon)) {
            return
        }
        anim("prison_pete_stomp")
        sound("prison_pete_balloon_pop")
        balloon.remove(collision = false)
        GameObjects.add("${balloon.id}_popped", balloon.tile, balloon.shape, balloon.rotation, ticks = 2, collision = false)
        delay(1)
        // Only the Party Room's balloons hold anything
        if (balloon.tile !in Areas["falador_party_room"]) {
            return
        }
        val item = take() ?: return
        AuditLog.event(this, "party_room_balloon", item, balloon.tile)
        FloorItems.add(balloon.tile, item.id, item.amount, revealTicks = 60, disappearTicks = 120, owner = this)
        PartyRoomChest.refresh()
    }

    /**
     * Balloons can be empty but are less likely to be when there are lots of items, how much so is guessed.
     * Stacks can be split between balloons in random amounts.
     * https://runescape.wiki/w/Update:Agility,_Potions_and_Parties!
     */
    private fun take(): Item? {
        val dropping = PartyRoomChest.dropping
        if (random.nextInt(100) >= ITEM_CHANCE + dropping.count) {
            return null
        }
        val index = dropping.indices.filter { dropping[it].isNotEmpty() }.randomOrNull(random) ?: return null
        val item = dropping[index]
        val taken = item.copy(amount = random.nextInt(item.amount) + 1)
        return if (dropping.remove(index, taken.id, taken.amount)) taken else null
    }

    companion object {
        private const val ITEM_CHANCE = 33
    }
}
