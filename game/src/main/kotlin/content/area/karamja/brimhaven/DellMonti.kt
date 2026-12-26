package content.area.karamja.brimhaven

import content.achievement.dailyPerkUsed
import content.achievement.hasTaskReward
import content.achievement.taskRewardWorn
import content.achievement.useDailyPerk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class DellMonti : Script {

    init {
        npcOperate("Talk-to", "dell_monti_brimhaven") {
            npc<Happy>("Avast, matey! What can I be doin' for ye?") // TODO proper message
            choice {
                option<Quiz>("Do you have any fruit for me?") {
                    // TODO proper message
                    giveFruit()
                }
                option<Neutral>("Nothing, thanks.")
            }
        }
    }

    /**
     * Pineapples are only for those wearing Karamja gloves, apples for anyone who has finished the elite tasks
     */
    private suspend fun Player.giveFruit() {
        val pineapples = taskRewardWorn("karamja_gloves", EquipSlot.Hands) > 0 && dailyPerkUsed("dell_monti_pineapples") == 0
        val apples = hasTaskReward("karamja_elite") && dailyPerkUsed("dell_monti_apples") == 0
        if (!pineapples && !apples) {
            npc<Neutral>("Not for ye, not today.") // TODO proper message
            return
        }
        val given = inventory.transaction {
            if (pineapples) {
                add("pineapple_noted", 40)
            }
            if (apples) {
                add("cooking_apple_noted", 40)
            }
        }
        if (!given) {
            npc<Neutral>("Ye've no room for them, matey.") // TODO proper message
            return
        }
        if (pineapples) {
            useDailyPerk("dell_monti_pineapples", 1)
        }
        if (apples) {
            useDailyPerk("dell_monti_apples", 1)
        }
        item(if (pineapples) "pineapple" else "cooking_apple", "Dell Monti gives you some fruit.") // TODO proper message
    }
}
