package content.area.kandarin.seers_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Turns elemental battlestaves into mystic staves as thanks for finding his scorpions.
 * https://runescape.wiki/w/Thormac?oldid=3738745
 * https://runescape.wiki/w/Transcript:Thormac
 */
class Thormac : Script {

    init {
        npcOperate("Talk-to", "thormac_sorcerers_tower") {
            if (!questCompleted("scorpion_catcher")) {
                npc<Neutral>("Hello I am Thormac the sorcerer.")
                player<Quiz>("Do you need anything?")
                npc<Neutral>("Not right now, but thank you for offering.")
                // TODO scorpion catcher quest.
                return@npcOperate
            }
            npc<Happy>("Thank you for rescuing my scorpions.")
            choice {
                option<Neutral>("That's okay.")
                option<Quiz>("You said you'd enchant my battlestaff for me.") {
                    npc<Neutral>("Yes, although it'll cost you ${price().toDigitGroupString()} coins for the materials. What kind of staff did you want enchanting?")
                    open("battlestaff_enchant")
                }
            }
        }

        interfaceOpened("battlestaff_enchant") { id ->
            for (element in listOf("air", "water", "earth", "fire", "lava", "mud", "steam")) {
                interfaces.sendItem(id, "${element}_battlestaff", ItemDefinitions.get("${element}_battlestaff").id)
            }
        }

        interfaceOption(id = "battlestaff_enchant:*_battlestaff") {
            enchant(it.component)
        }
    }

    private suspend fun Player.enchant(battlestaff: String) {
        if (!inventory.contains(battlestaff)) {
            val name = ItemDefinitions.get(battlestaff).name.lowercase()
            message("You don't have${name.an()} $name to enchant.")
            return
        }
        val price = price()
        val enchanted = inventory.transaction {
            remove("coins", price)
            remove(battlestaff)
            add("mystic_${battlestaff.removeSuffix("_battlestaff")}_staff")
        }
        closeMenu()
        if (!enchanted) {
            npc<Neutral>("thormac_sorcerers_tower", "I need ${price.toDigitGroupString()} coins for materials. Come back when you have the money!")
            return
        }
        npc<Happy>("thormac_sorcerers_tower", "Just a moment... hang on... hocus pocus abra-cadabra... there you go! Enjoy your enchanted staff!")
    }

    private fun Player.price() = when (equipped(EquipSlot.Hat).id) {
        "seers_headband_3", "seers_headband_4" -> 27_000
        else -> 40_000
    }
}
