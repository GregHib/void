package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * Turning the Queen's eggs against her: "Remember the order: CHAD - Collector, Healer, Attacker, Defender"
 * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Wave_10:_The_Penance_Queen
 */
class OmegaEggs : Script {
    init {
        takeable("yellow_egg") { item, _ ->
            if (!has(this, "collector")) {
                return@takeable null
            }
            item.id
        }

        itemOnObjectOperate("yellow_egg", "poison_crater*") { (target, _, slot) ->
            dunk(this, target, "healer", slot, "yellow_egg", "poisoned_egg")
        }

        itemOnObjectOperate("spiked_and_poisoned_egg", "lava_crater*") { (target, _, slot) ->
            dunk(this, target, "defender", slot, "spiked_and_poisoned_egg", "omega_egg")
        }

        itemOnObjectOperate("omega_egg", "lava_crater*") {
            message("That egg has already been heated - it can now be loaded into the launcher by the Collector.") // https://youtu.be/bMMjy8vOPEk?t=387
        }

        objectOperate("Dunk", "poison_crater*") { (target) ->
            dunk(this, target, "healer", inventory.indexOf("yellow_egg"), "yellow_egg", "poisoned_egg")
        }

        objectOperate("Dunk", "lava_crater*") { (target) ->
            dunk(this, target, "defender", inventory.indexOf("spiked_and_poisoned_egg"), "spiked_and_poisoned_egg", "omega_egg")
        }

        objectOperate("Get-spikes", "petrified_mushroom") { (target) ->
            if (!has(this, "attacker", "break off spikes")) {
                return@objectOperate
            }
            if (!inventory.add("spikes_barbarian_assault")) {
                inventoryFull()
                return@objectOperate
            }
            anim("take")
            sound("petrified_mushroom_spikes")
            // "Each mushroom gives one set of spikes" https://oldschool.runescape.wiki/w/Petrified_mushroom
            target.replace("petrified_mushroom_cut")
        }

        itemOnItem("spikes_barbarian_assault", "poisoned_egg") { _, _ ->
            if (!has(this, "attacker")) {
                return@itemOnItem
            }
            inventory.transaction {
                remove("spikes_barbarian_assault")
                replace("poisoned_egg", "spiked_and_poisoned_egg")
            }
            if (inventory.transaction.error == TransactionError.None) {
                sound("petrified_mushroom_spikes")
            }
        }

        for ((egg, receiver) in PASSED) {
            itemOnPlayerOperate(egg) { (target, _, item, slot) ->
                pass(this, target, item.id, slot, receiver)
            }
        }
    }

    private fun has(player: Player, role: String, action: String = "do that"): Boolean {
        val wave = player.penanceWave ?: return false
        if (wave.role(player) == role) {
            return true
        }
        // https://youtu.be/bMMjy8vOPEk?t=726 TODO proper message for the other actions
        player.message(if (role == "collector") "Only the Collector can pick up penance eggs." else "Only the ${role.replaceFirstChar { it.uppercase() }} can $action.")
        return false
    }

    private fun dunk(player: Player, crater: GameObject, role: String, slot: Int, egg: String, dunked: String) {
        if (!has(player, role)) {
            return
        }
        if (slot == -1 || !player.inventory.replace(slot, egg, dunked)) {
            // https://youtu.be/6r_1oR4SFFY?t=1233, the Healer's is assumed to match
            player.message(if (role == "defender") "You have no poisoned, spiked eggs to heat." else "You have no yellow eggs to poison.")
            return
        }
        player.anim("take")
        player.sound("penance_egg_dunk")
        crater.anim("crater_bubbles")
    }

    private fun pass(player: Player, target: Player, egg: String, slot: Int, receiver: String) {
        val wave = player.penanceWave ?: return
        if (target !in wave.players) {
            return
        }
        if (wave.role(target) != receiver) {
            // https://youtu.be/Cg4dLFlDTc4?t=627
            val name = when (egg) {
                "yellow_egg" -> "yellow eggs"
                "poisoned_egg" -> "poisoned eggs"
                "spiked_and_poisoned_egg" -> "poisoned, spiked eggs"
                else -> "omega eggs"
            }
            val role = receiver.replaceFirstChar { it.uppercase() }
            player.message("You only need to pass $name to${role.an()} $role.")
            return
        }
        player.inventory.transaction {
            remove(slot, egg)
            link(target.inventory).add(egg)
        }
        when (player.inventory.transaction.error) {
            TransactionError.None -> {
                player.message("You passed the egg to the player.") // https://youtu.be/Cg4dLFlDTc4?t=609
            }
            is TransactionError.Full -> player.message("${target.name} doesn't have space for the egg.") // TODO proper message
            else -> return
        }
    }

    companion object {
        /**
         * Who each egg is handed on to
         */
        private val PASSED = mapOf(
            "yellow_egg" to "healer",
            "poisoned_egg" to "attacker",
            "spiked_and_poisoned_egg" to "defender",
            "omega_egg" to "collector",
        )
    }
}
