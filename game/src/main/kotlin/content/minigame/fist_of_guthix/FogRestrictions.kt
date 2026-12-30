package content.minigame.fist_of_guthix

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Things players can't do while waiting for, or taking part in a match
 */
class FogRestrictions : Script {

    init {
        blockTeleports(NOT_HERE) { competing }

        droppable {
            if (competing) {
                message(NOT_HERE)
                return@droppable false
            }
            true
        }

        combatPrepare { _ ->
            if (fogMatch?.isHunted(this) == true && equipped(EquipSlot.Weapon).id.startsWith("stone_of_power")) {
                message("You cannot attack with the stone!")
                return@combatPrepare false
            }
            true
        }

        combatPrepare("magic") { _ ->
            if (fogMatch?.isHunted(this) == true) {
                message(HUNTED_MAGIC)
                clear("spell")
                return@combatPrepare false
            }
            true
        }
    }

    companion object {
        private const val NOT_HERE = "You are not here to do this."
        private const val HUNTED_MAGIC = "You can't cast that spell while you are being hunted." // TODO proper message
        private val huntedSpells = setOf("vengeance", "cure_me", "dream")
        private val skillingSpells = setOf("low_level_alchemy", "high_level_alchemy", "superheat_item", "bones_to_bananas", "bones_to_peaches", "telekinetic_grab")

        /**
         * Waiting for, or taking part in a match
         */
        val Player.competing: Boolean
            get() = fogMatch != null || tile in Areas["fist_of_guthix_waiting_room"]

        /**
         * The hunted can only cast Vengeance, Cure Me and Dream, and nobody is there to cast skilling spells
         */
        fun canCast(player: Player, spell: String, message: Boolean): Boolean {
            if (!player.competing) {
                return true
            }
            val refusal = when {
                spell in skillingSpells -> NOT_HERE
                player.fogMatch?.isHunted(player) == true && spell !in huntedSpells -> HUNTED_MAGIC
                else -> return true
            }
            if (message) {
                player.message(refusal)
            }
            return false
        }
    }
}
