package content.area.kandarin.catherby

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
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Caleb : Script {

    init {
        npcOperate("Talk-to", "caleb") {
            npc<Neutral>("Who are you? What are you after?")

            choice {
                option("Nothing, I will be on my way.") {
                    player<Neutral>("Nothing, I will be on my way.")
                    // Ends dialogue naturally
                }

                option("I see you are a chef, will you cook me anything?") {
                    player<Neutral>("I see you are a chef... Could you cook me something?")
                    npc<Neutral>("I would, but I am very busy. I am trying to increase my renown as one of the world's leading chefs by preparing a special and unique fish salad.")
                    // Ends dialogue naturally
                }

                if (questCompleted("family_crest") && GAUNTLETS.any { inventory.contains(it) }) {
                    option<Quiz>("Can you enchant these gauntlets for me?") {
                        // TODO proper message
                        enchant()
                    }
                }
            }
        }
    }

    /**
     * The first enchantment is free, changing it costs 25,000 coins
     * Source: "Caleb" and "Cooking gauntlets" pages of the RuneScape Wiki, January 2011
     */
    private suspend fun Player.enchant() {
        val gauntlets = GAUNTLETS.first { inventory.contains(it) }
        val cost = if (gauntlets == "family_gauntlets") 0 else 25_000
        if (cost > 0) {
            npc<Neutral>("They already have an enchantment on them. It'll cost you 25,000 coins to change it.") // TODO proper message
            var agreed = false
            choice {
                option<Happy>("Okay, here you go.") {
                    // TODO proper message
                    agreed = true
                }
                option<Neutral>("No thanks.")
            }
            if (!agreed) {
                return
            }
        }
        val enchanted = inventory.transaction {
            if (cost > 0) {
                remove("coins", cost)
            }
            remove(gauntlets)
            add("cooking_gauntlets")
        }
        if (!enchanted) {
            player<Sad>("I don't have enough coins.") // TODO proper message
            return
        }
        set("family_gauntlets_enchantment", "cooking_gauntlets")
        item("cooking_gauntlets", "Caleb takes the gauntlets from you, pours some herbs and seasonings on them, bakes them on his range for a short period of time, and then hands them back to you.")
    }

    private companion object {
        val GAUNTLETS = listOf("family_gauntlets", "goldsmith_gauntlets", "chaos_gauntlets")
    }

    // TODO: add Family Crest & fill out the rest of dialogue out for quest
}
