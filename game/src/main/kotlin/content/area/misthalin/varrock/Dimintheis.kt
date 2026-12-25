package content.area.misthalin.varrock

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class Dimintheis : Script {

    init {
        // https://runescape.wiki/w/Transcript:Dimintheis (after Defender of Varrock)
        npcOperate("Talk-to", "dimintheis_normal") {
            player<Happy>("That was some impressive zombie-killing you did at the palace.")
            npc<Happy>("Yes, that shield is very impressive. Things are going well for me now. I've been declared a hero of Varrock and King Roald has said he's going to make it a priority to restore some land to the Fitzharmon family estate.")
            player<Neutral>("About time too.")
            npc<Happy>("I'm looking forward to getting out of this hole, I can tell you.")
            returnGauntlets()
        }
    }

    /**
     * Lost gauntlets are returned for free with the enchantment they had
     * Source: "Dimintheis" page of the RuneScape Wiki, January 2011
     */
    private suspend fun Player.returnGauntlets() {
        if (!questCompleted("family_crest") || GAUNTLETS.any { ownsItem(it) }) {
            return
        }
        player<Sad>("I've lost the gauntlets you gave me.") // TODO proper message
        val gauntlets = get("family_gauntlets_enchantment", "family_gauntlets")
        if (!inventory.add(gauntlets)) {
            npc<Neutral>("I have them here, but you don't have room for them.") // TODO proper message
            return
        }
        npc<Happy>("Luckily for you, they were found and returned to me. Here you are.") // TODO proper message
        set("hand_me_downs_task", true)
    }

    private companion object {
        val GAUNTLETS = listOf("family_gauntlets", "cooking_gauntlets", "goldsmith_gauntlets", "chaos_gauntlets")
    }
}
