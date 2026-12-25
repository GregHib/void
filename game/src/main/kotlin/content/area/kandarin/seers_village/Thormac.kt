package content.area.kandarin.seers_village

import content.achievement.hasTaskReward
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Thormac : Script {

    init {
        npcOperate("Talk-to", "thormac_sorcerers_tower") {
            if (!questCompleted("scorpion_catcher")) {
                npc<Neutral>("Hello, hello. How may I help you?") // TODO proper message, Scorpion Catcher
                return@npcOperate
            }
            npc<Happy>("Thank you for rescuing my scorpions.")
            choice {
                option<Neutral>("That's okay.")
                option<Quiz>("You said you'd enchant my battlestaff for me.") {
                    set("its_a_slightly_magical_stick_task", true)
                    npc<Happy>("Yes, although it'll cost you ${price().toDigitGroupString()} coins for the materials. Which staff did you want enchanting?")
                    enchant()
                }
            }
        }

        itemOnNPCOperate("*_battlestaff", "thormac_sorcerers_tower") { (target, item) ->
            talkWith(target)
            if (questCompleted("scorpion_catcher")) {
                enchant(item.id)
            }
        }
    }

    // Source: "Thormac" and "Mystic staff" pages of the RuneScape Wiki, January 2011
    private fun Player.price() = if (hasTaskReward("seers_village_hard")) 27_000 else 40_000

    private suspend fun Player.enchant() {
        val staves = inventory.items.map { it.id }.distinct().filter { mystic(it) != null }
        if (staves.isEmpty()) {
            player<Sad>("I don't have a battlestaff with me.") // TODO proper message
            return
        }
        if (staves.size == 1) {
            enchant(staves.first())
            return
        }
        choice("Which staff would you like enchanting?") {
            // TODO proper message
            for (staff in staves.take(5)) {
                option(ItemDefinitions.get(staff).name) {
                    enchant(staff)
                }
            }
        }
    }

    private suspend fun Player.enchant(staff: String) {
        val mystic = mystic(staff) ?: return
        val price = price()
        val enchanted = inventory.transaction {
            remove("coins", price)
            remove(staff)
            add(mystic)
        }
        if (!enchanted) {
            player<Sad>("I don't have enough money with me.") // TODO proper message
            return
        }
        item(mystic, "Thormac enchants your battlestaff.") // TODO proper message
    }

    private fun mystic(staff: String): String? = "mystic_${staff.removeSuffix("_battlestaff")}_staff".takeIf { staff.endsWith("_battlestaff") && ItemDefinitions.contains(it) }
}
