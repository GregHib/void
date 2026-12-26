package content.area.kandarin.ardougne.west_ardougne

import content.achievement.hasTaskReward
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Civilian : Script {

    init {
        npcOperate("Talk-to", "civilian_underground_pass*") {
            player<Happy>("Hi there.")
            npc<Sad>("Good day to you traveller.")
            player<Quiz>("What are you up to?")
            npc<Sad>("Chasing mice as usual! It's all I seem to do nowadays.")
            val cat = cat()
            if (cat == null) {
                player<Neutral>("You must waste a lot of time doing that?") // TODO proper message
                npc<Sad>("Yep, but what can you do? It's not like there's many cats around here!") // TODO proper message
                return@npcOperate
            }
            set("a_cat_is_for_life_task", true)
            choice {
                option<Happy>("I have a cat that I could sell.") {
                    npc<Quiz>("You don't say, is that it?")
                    player<Happy>("Say hello to a real mouse-killer!")
                    npc<Happy>("Hmmm, not bad, not bad at all. Looks like it's a lively one.")
                    player<Neutral>("Erm...kind of...")
                    npc<Neutral>("I don't have much in the way of money, but I do have these!")
                    sell(cat)
                }
                option<Neutral>("No, you're right, you don't see many around.")
            }
        }

        itemOnNPCOperate("pet_cat*,overgrown_cat*", "civilian_underground_pass*") { (target, item) ->
            talkWith(target)
            sell(item.id)
        }
    }

    private fun Player.cat(): String? = inventory.items.firstOrNull { it.id.startsWith("pet_cat") || it.id.startsWith("overgrown_cat") }?.id

    // Runes: "Tasks set" page of the RuneScape Wiki, January 2011
    private suspend fun Player.sell(cat: String) {
        val runes = if (hasTaskReward("ardougne_easy")) 200 else 100
        val sold = inventory.transaction {
            remove(cat)
            add("death_rune", runes)
        }
        if (sold) {
            npc<Happy>("Thank you! Those mice won't know what's hit them.") // TODO proper message
        }
    }
}
