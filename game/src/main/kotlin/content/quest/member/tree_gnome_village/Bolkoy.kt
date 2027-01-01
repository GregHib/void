package content.quest.member.tree_gnome_village

import content.activity.treasure_trails.ClueScroll
import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class Bolkoy : Script {

    init {
        npcOperate("Trade", "bolkoy") {
            openShop("bolkoys_village_shop")
        }

        npcOperate("Talk-to", "bolkoy") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            greeting()
            choice {
                option<Neutral>("What have you got?") {
                    npc<Neutral>("Take a look.")
                    openShop("bolkoys_village_shop")
                }
                option<Neutral>("No thank you.") {
                    npc<Neutral>("Ok, maybe later.")
                }
            }
        }
    }

    private suspend fun Player.greeting() {
        // TODO expressions and proper messages
        when (quest("tree_gnome_village")) {
            "orb_recovered" -> {
                player<Neutral>("Hello.")
                npc<Neutral>("Amazing, you recovered the orb.")
                npc<Neutral>("Well I am impressed. Would you like to buy something?")
            }
            "hunt_warlord", "warlord_defeated" -> {
                player<Neutral>("Hi.")
                npc<Neutral>("Oh, hello there. Have you heard? They took the other orbs, it's terrible. I suppose the show must go on.")
                npc<Neutral>("Would you like to buy something?")
            }
            "orbs_recovered" -> {
                player<Neutral>("Hello.")
                npc<Neutral>("Hello there. You're that hero who saved the orbs. Soon we will perform the ritual and the village will be safe again.")
                npc<Neutral>("Anyway, would you like anything from my shop?")
            }
            "completed" -> {
                player<Neutral>("Hello.")
                npc<Neutral>("Welcome, welcome. It's good to see you again. The village is much safer now you have returned the orbs.")
                npc<Neutral>("By the way, I'm the village shop keeper. Would you like to buy something?")
            }
            else -> {
                player<Neutral>("Hello there.")
                npc<Neutral>("Hello stranger, new to these parts?")
                npc<Neutral>("I'm Bolkoy by the way. I'm the village shopkeeper. Would you like to buy something?")
            }
        }
    }
}
