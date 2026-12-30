package content.area.karamja.tzhaar_city

import content.achievement.dailyPerkUsed
import content.achievement.hasTaskReward
import content.achievement.useDailyPerk
import content.area.karamja.tzhaar_city.TzHaar.whatDidYouCallMe
import content.entity.player.bank.pin.openBank
import content.entity.player.bank.pin.openCollection
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class TzHaarBanker : Script {

    init {
        npcOperate("Talk-to", "tzhaar_ket_zuh") {
            npc<Quiz>("Can I help you JalYt-${TzHaar.caste(this)}-$name?")
            choice {
                option("I'd like to access my bank account please.", block = { openBank() })
                whatDidYouCallMe(it.target)
                if (hasTaskReward("karamja_elite")) {
                    option("Do you have any TokKul for me?") {
                        // TODO proper message
                        if (dailyPerkUsed("tzhaar_banker_tokkul") > 0) {
                            npc<Neutral>("JalYt already have TokKul today. Come back tomorrow.") // TODO proper message
                            return@option
                        }
                        if (inventory.add("tokkul", 8000)) {
                            useDailyPerk("tzhaar_banker_tokkul", 1)
                            item("tokkul", "The banker gives you 8,000 TokKul.") // TODO proper message
                        }
                    }
                }
                option("I'd like to check my PIN settings.", block = { open("bank_pin_settings") })
                option("I'd like to see my collection box.", block = { openCollection() })
                option("I'd like to see my Returned Items box.", block = { open("returned_items") })
            }
        }
        npcOperate("Bank", "tzhaar_ket_zuh") { openBank() }
        npcOperate("Collect", "tzhaar_ket_zuh") { openCollection() }
    }
}
