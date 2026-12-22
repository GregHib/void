package content.minigame.gnomeball

import content.entity.obj.door.enterDoor
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Gnomeball: take the ball from the referee, get past the gnome ballers and throw it through the net.
 * https://oldschool.runescape.wiki/w/Gnome_Ball
 */
class Gnomeball : Script {

    init {
        objectOperate("Open", "gate_gnomeball_closed") { (target) ->
            // The gate sits on the west edge of its tile
            if (tile.x < target.tile.x) {
                if (!freeHands()) {
                    return@objectOperate
                }
                enterDoor(target)
                join()
            } else {
                enterDoor(target)
                leave()
            }
        }

        // Teleports out of the pitch
        exited("gnomeball_pitch") {
            leave()
        }

        playerSpawn {
            if (tile in Areas["gnomeball_pitch"]) {
                equipment.remove(BALL)
                join()
            }
        }

        playerDespawn {
            leave()
        }

        itemOption("Drop", BALL) { (item, slot) ->
            if (!playing(this) && tile !in Areas["gnomeball_pitch"]) {
                if (inventory.remove(slot, item.id)) {
                    FloorItems.add(tile, item.id, revealTicks = 100, disappearTicks = 200, owner = this)
                }
                return@itemOption
            }
            if (inventory.remove(slot, item.id)) {
                message("The ball magically returns to the ref as you put it down.")
            }
        }

        itemOption("Remove", BALL, "worn_equipment") { (item, slot) ->
            if (!playing(this)) {
                if (!equipment.move(slot, inventory)) {
                    inventoryFull()
                }
                return@itemOption
            }
            // TODO unsure whether the ball can be taken off while playing
            if (equipment.remove(slot, item.id)) {
                message("The ball magically returns to the ref as you put it down.")
            }
        }

        // Passing to another player on the pitch
        playerOperate("Pass") { (target) ->
            if (!playing(this) || !playing(target)) {
                return@playerOperate
            }
            if (!hasBall(this)) {
                message(NO_BALL)
                return@playerOperate
            }
            if (hasBall(target) || !target.equipped(EquipSlot.Weapon).isEmpty()) {
                message("They already have the ball.") // TODO proper message
                return@playerOperate
            }
            if (!takeBall(this)) {
                return@playerOperate
            }
            throwBall(this, target)
            target.queue("gnomeball_catch") {
                delay(2)
                if (playing(target)) {
                    giveBall(target)
                }
            }
        }

        // Throwing a won gnomeball to someone outside of the pitch
        itemOnPlayerOperate(BALL) { (target, _, item, slot) ->
            if (playing(this) || playing(target)) {
                return@itemOnPlayerOperate
            }
            if (!target.equipped(EquipSlot.Weapon).isEmpty()) {
                message("They need a free hand to catch that.") // TODO proper message
                return@itemOnPlayerOperate
            }
            if (!inventory.remove(slot, item.id)) {
                return@itemOnPlayerOperate
            }
            throwBall(this, target)
            target.equipment.add(BALL)
        }
    }

    /**
     * Weapons and shields are removed on entry, won gnomeballs are looked after by the referee
     */
    private fun Player.freeHands(): Boolean {
        for (slot in listOf(EquipSlot.Weapon, EquipSlot.Shield)) {
            val item = equipped(slot)
            if (item.isEmpty() || item.id == BALL) {
                continue
            }
            if (!equipment.move(slot.index, inventory)) {
                message("You need more free inventory space to put your equipment away.") // TODO proper message
                return false
            }
        }
        return true
    }

    private fun Player.join() {
        var stored = false
        while (equipment.remove(BALL) || inventory.remove(BALL)) {
            stored = true
        }
        if (stored) {
            set("gnomeball_stored_ball", true)
        }
        set("gnomeball_playing", true)
        set("gnomeball_score", 0)
        set("blocked_equip_slots", setOf(EquipSlot.Weapon, EquipSlot.Shield))
        set("blocked_equip_message", "You feel it would be cheating to hold anything other than a gnomeball on the gnomeball pitch.")
        options.set(PASS_SLOT, "Pass")
        open("gnomeball_overlay")
        interfaces.sendText("gnomeball_overlay", "score", "0")
        softTimers.start("gnomeball_defence")
    }

    private fun Player.leave() {
        if (!playing(this)) {
            return
        }
        clear("gnomeball_playing")
        clear("gnomeball_score")
        clear("gnomeball_in_play")
        clearCamera()
        clear("blocked_equip_slots")
        clear("blocked_equip_message")
        softTimers.stop("gnomeball_defence")
        while (equipment.remove(BALL) || inventory.remove(BALL)) {
            // The game ball stays on the pitch
        }
        options.remove("Pass")
        close("gnomeball_overlay")
        returnStoredBall()
    }

    private fun Player.returnStoredBall() {
        if (!get("gnomeball_stored_ball", false)) {
            return
        }
        clear("gnomeball_stored_ball")
        if (!inventory.add(BALL)) {
            FloorItems.add(tile, BALL, revealTicks = 100, disappearTicks = 200, owner = this)
        }
    }

    companion object {
        const val BALL = "gnomeball"
        const val NO_BALL = "You need a ball in your hand to throw."
        private const val PASS_SLOT = 1

        fun playing(player: Player): Boolean = player["gnomeball_playing", false]

        fun hasBall(player: Player): Boolean = player.equipped(EquipSlot.Weapon).id == BALL

        fun giveBall(player: Player): Boolean {
            player.clear("gnomeball_in_play")
            if (!player.equipment.transaction { set(EquipSlot.Weapon.index, Item(BALL)) }) {
                return false
            }
            // Time to get away before the gnomes can tackle
            player.start("gnomeball_grace", 2)
            return true
        }

        fun takeBall(player: Player): Boolean = hasBall(player) && player.equipment.remove(EquipSlot.Weapon.index, BALL)

        /**
         * A player throwing the ball at another character
         * @return the client cycles until the ball arrives
         */
        fun throwBall(source: Player, target: Character): Int {
            source.face(target)
            source.anim("human_gnomeball_throw")
            val flight = 5 + 5 * source.tile.distanceTo(target.tile)
            source.shoot("gnomeball_travel", target, delay = 41, flightTime = flight, height = 41, endHeight = 36, curve = 15)
            val arrives = flight + 8
            areaSound("gnomeball_throw", source.tile)
            areaSound("gnomeball_catch", target.tile, delay = arrives)
            return arrives
        }
    }
}
