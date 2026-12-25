package content.area.fremennik_province.rellekka

import content.entity.player.bank.ownsItem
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
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class BrundtTheChieftain : Script {

    init {
        npcOperate("Talk-to", "brundt_the_chieftain_rellekka") {
            if (!questCompleted("fremennik_trials")) {
                npc<Neutral>("Greetings outlander!") // TODO The Fremennik Trials
                return@npcOperate
            }
            npc<Happy>("Hello again, ${FremennikName.of(this)}. I hope your travels have brought you wealth and joy! What compels you to visit me on this day?")
            if (FremennikName.honorific(this) != null) {
                set("dress_to_impress_task", true)
            }
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("Can you tell me about the history of the Fremennik?") {
                // TODO proper message
                npc<Neutral>("We are a simple people, and it is our experience that keeping ourselves to ourselves is best. We do not wish to enter war with the outerlanders and their strange magics.") // TODO proper message
                set("fremennik_history_101_task", true)
            }
            if (equipped(EquipSlot.Ring).id == "ring_of_charos_a") {
                option<Quiz>("Could I have a new Fremennik name?") {
                    // TODO proper message
                    FremennikName.rename(this)
                    npc<Happy>("Very well. From this day forth you shall be known as ${FremennikName.of(this)}!") // TODO proper message
                }
            }
            if (questCompleted("blood_runs_deep") && !ownsItem("balmung")) {
                option<Quiz>("Have you seen Balmung?") {
                    // TODO proper message
                    balmung()
                }
            }
            option<Neutral>("I just came to say hello.") // TODO proper message
        }
    }

    // The first replacement is free. Source: "Balmung" page of the RuneScape Wiki, January 2011
    private suspend fun Player.balmung() {
        val price = if (get("balmung_reclaimed", false)) 225_000 else 0
        if (price > 0) {
            npc<Neutral>("I have it here, but it will cost you 225,000 coins to have it back.") // TODO proper message
        }
        val reclaimed = inventory.transaction {
            if (price > 0) {
                remove("coins", price)
            }
            add("balmung")
        }
        if (!reclaimed) {
            player<Sad>("I'll have to come back for it.") // TODO proper message
            return
        }
        set("balmung_reclaimed", true)
        item("balmung", "Brundt hands you Balmung.") // TODO proper message
        npc<Neutral>("If you lose it again I will have to charge you 225,000 coins for it.") // TODO proper message
    }
}
