package content.area.kharidian_desert

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Pyramid tops: https://youtu.be/aEcsbrYpKlM?t=129
 * The rest: https://runescape.wiki/w/Transcript:Simon_Templeton
 */
class SimonTempleton : Script {

    init {
        npcOperate("Talk-to", "simon_templeton") {
            if (!get("agility_pyramid_met_simon", false)) {
                introduction()
                return@npcOperate
            }
            if (hasSceptre() || artefacts().isNotEmpty()) {
                player<Neutral>("I have some interesting artefacts I'd like you to look at.")
                npc<Happy>("Bonza! Let's have a butcher's, mate.")
                sellAll()
                return@npcOperate
            }
            npc<Quiz>("Got any Agility Pyramid artefacts? I'll give you cash for any you have.")
            val tops = inventory.count("pyramid_top")
            if (tops == 0) {
                player<Neutral>("No, I haven't.")
                npc<Neutral>("Well, keep my offer in mind if you do find one.")
                player<Neutral>("I will. Goodbye, Simon.")
                npc<Neutral>("Bye, mate.")
                return@npcOperate
            }
            val them = if (tops == 1) "it" else "them"
            choice {
                option("Sell $them.") {
                    player<Neutral>("I'll sell $them to you.")
                    sellTops()
                }
                option("Keep $them.") {
                    player<Neutral>("I have ${if (tops == 1) "one" else "some"}, but I want to keep $them for now.")
                    npc<Neutral>("Careful, mate. People might come looking for a thing like that.")
                    player<Neutral>("Thanks for the advice, but I'll hang onto it for now.")
                    npc<Neutral>("Bye, cobber.")
                }
            }
        }

        itemOnNPCOperate("pyramid_top", "simon_templeton") { (target) ->
            talkWith(target)
            if (met()) {
                sellTops()
            }
        }

        for (artefact in Tables.get("simon_templeton_artefacts").rows()) {
            itemOnNPCOperate(artefact.rowId, "simon_templeton") { (target, item) ->
                talkWith(target)
                if (!met()) {
                    return@itemOnNPCOperate
                }
                npc<Quiz>("You wanna sell that, mate?")
                choice {
                    option<Neutral>("Yes, show me the money.") {
                        if (sell(mapOf(item.id to 1)) > 0) {
                            npc<Happy>("Cheers, mate!")
                        }
                    }
                    option<Neutral>("No, I think I'll keep it.")
                }
            }
        }

        itemOnNPCOperate("pharaohs_sceptre*", "simon_templeton") { (target) ->
            talkWith(target)
            player<Neutral>("I have some interesting artefacts I'd like you to look at.")
            fakeSceptre()
            npc<Neutral>("Suit yerself...")
        }
    }

    private suspend fun Player.introduction() {
        player<Neutral>("Hello.")
        npc<Happy>("G'day, mate. I'm Simon. Simon Templeton. Who are you?")
        player<Quiz>("I'm $name. What are you doing all the way out here?")
        npc<Neutral>("I've been contracted to retrieve artefacts from the top of this magnificent pyramid.")
        player<Quiz>("So, why are you down here and not up there?")
        npc<Sad>("Well, it's me back...an old injury I picked up in Sophanem has come back to haunt me. I was working for Varrock Museum, but the gold they gave me wasn't even enough to pay for the carpet rides, let alone any decent equipment.")
        npc<Sad>("But that was a long time ago... I can't even lift a chisel right now. There's no way I can climb all the way up there.")
        npc<Quiz>("Hang on a second... You look like you're pretty agile and up for a challenge. How about you retrieve them for me?")
        npc<Happy>("I'll tell you what. I'll give you 1,000 coins for every artefact you get for me.")
        set("agility_pyramid_met_simon", true)
        player<Neutral>("I'll see what I can do.")
        npc<Happy>("Good on ya, mate!")
    }

    private suspend fun Player.met(): Boolean {
        if (get("agility_pyramid_met_simon", false)) {
            return true
        }
        npc<Neutral>("That's a nice looking artefact you got there, mate. Gimme a chat and lemme explain what these are all about first!")
        return false
    }

    private suspend fun Player.sellTops() {
        val coins = sell(mapOf("pyramid_top" to inventory.count("pyramid_top")))
        if (coins == 0) {
            return
        }
        item("pyramid_top", "Simon hands you a total of $coins coins for the sale.")
        npc<Happy>("Ripper! Thanks a bundle, mate. Thanks to you, I can fulfill me contract. You're a true blue. The boss will be pleased.")
        player<Quiz>("Glad I was able to help...but who is your boss? I thought you worked for Varrock Museum?")
        npc<Neutral>("Mind your own bizzo, mate. But if you get any more, you know where I am.")
    }

    private suspend fun Player.sellAll() {
        npc<Quiz>("Do you want to flog the lot of 'em?")
        choice("Do you want to sell all your artefacts?") {
            option<Neutral>("Yes, show me the money.") {
                if (!hasSceptre()) {
                    sellArtefacts()
                    return@option
                }
                fakeSceptre()
                if (artefacts().isEmpty()) {
                    npc<Neutral>("Suit yerself...")
                    return@option
                }
                npc<Quiz>("Suit yerself... You wanna sell the other artefacts you have?")
                choice("Sell other artefacts?") {
                    option<Neutral>("Yes, as long as I get a decent price for them.") {
                        sellArtefacts()
                    }
                    option<Neutral>("Nah, I've changed my mind.")
                }
            }
            option<Neutral>("No, let me think about it.") {
                npc<Neutral>("No probs mate. Just give me the items you want to sell and we can do them one by one.")
            }
        }
    }

    private suspend fun Player.sellArtefacts() {
        if (sell(artefacts()) > 0) {
            npc<Happy>("Fair dinkum, mate. Bonzer doing business with you.")
        }
    }

    private suspend fun Player.fakeSceptre() {
        npc<Quiz>("You sellin' me this gold coloured stick thing? Looks fake to me. I'll give you 100 gold for it.")
        player<Shock>("What! This is a genuine pharaoh's sceptre - made out of solid gold and finely jewelled with precious gems by the finest craftsmen in the area.")
        npc<Angry>("Strewth! I can tell a pile of croc when I hear it! You've got the patter mate, but I'm no mug. That's a fake.")
        player<Neutral>("It has magical powers!")
        npc<Neutral>("Oh, magical powers... yeah, yeah, yeah. Heard it all before mate. I'll give you 100 gold, or some 'magic beans'. Take it or leave it.")
        player<Angry>("I don't think so! I'll find someone who'll give me what it's worth.")
    }

    private fun Player.hasSceptre() = inventory.items.any { it.id.startsWith("pharaohs_sceptre") && !it.id.endsWith("_noted") }

    private fun Player.artefacts(): Map<String, Int> = Tables.get("simon_templeton_artefacts").rows()
        .associate { it.rowId to inventory.count(it.rowId) }
        .filterValues { it > 0 }

    /**
     * Swap [items] for coins
     * @return total coins received
     */
    private fun Player.sell(items: Map<String, Int>): Int {
        val coins = items.entries.sumOf { (item, amount) -> amount * price(item) }
        inventory.transaction {
            for ((item, amount) in items) {
                remove(item, amount)
            }
            add("coins", coins)
        }
        return if (inventory.transaction.error == TransactionError.None) coins else 0
    }

    private fun price(item: String) = if (item == "pyramid_top") 1000 else Tables.int("simon_templeton_artefacts.$item.coins")
}
