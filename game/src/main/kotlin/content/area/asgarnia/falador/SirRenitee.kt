package content.area.asgarnia.falador

import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.effect.skulled
import content.entity.player.inv.item.addOrDrop
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.random

/**
 * The chief herald of Falador finds and changes family crests and sells paintings for the quest hall
 * https://runescape.wiki/w/Transcript:Sir_Renitee
 */
class SirRenitee : Script {
    private val ancestries = listOf("asgarnia", "kandarin", "misthalin", "varrock")
    private val toyHorses = listOf("toy_horsey_brown", "toy_horsey_white", "toy_horsey_black", "toy_horsey_grey")

    init {
        npcOperate("Talk-to", "sir_renitee") {
            npc<Quiz>("Hmm? What's that, young ${if (male) "man" else "woman"}? What can I do for you?")
            choice {
                option<Quiz>("I don't know, what can you do for me?") {
                    npc<Neutral>("Hmm, well, mmm, do you have a family crest? I keep track of every Gielinor family, you know, so I might be able to find yours.")
                    npc<Neutral>("I'm also something of an, mmm, a painter. If you've met any important persons or visited any nice places I could paint them for you.")
                    choice {
                        option<Quiz>("Can you see if I have a family crest?") {
                            findCrest()
                        }
                        option<Quiz>("Can I buy a painting?") {
                            npc<Quiz>("Would you like a portrait or an, mmm, a landscape? Or a map, maybe?")
                            choice {
                                option("A portrait") { portraits() }
                                option("A landscape") { landscapes() }
                                option("A map") { maps() }
                            }
                        }
                    }
                }
                option<Neutral>("Nothing, thanks.") {
                    npc<Neutral>("Mmm, well, see you some other time maybe.")
                }
            }
        }
    }

    private suspend fun Player.findCrest() {
        npc<Quiz>("A family crest, mmm? So, what is your name?")
        player<Neutral>("$name.")
        npc<Neutral>("Mmm, $name, let me see...")
        if (levels.get(Skill.Construction) < 16) {
            npc<Neutral>("First things first, young ${if (male) "man" else "woman"}! There is not much point in having a family crest if you cannot display it. You should train construction until you can build a wall decoration in your dining room.")
            return
        }
        val crest = crest()
        if (crest == null) {
            discoverCrest()
        } else {
            npc<Neutral>("According to my records, your crest is ${crest.string("symbol")}.")
        }
        choice {
            option<Quiz>("I don't like that crest. Can I have a different one?") {
                changeCrest()
            }
            option<Quiz>("What does a crest do for me?") {
                npc<Neutral>("Well, mmm, do you own a house? You can build a plaque on the wall with your crest, in your dining room. Then if you have a workshop you can paint your crest onto a steel shield or a banner.")
                choice {
                    option<Quiz>("Can I change my crest?") {
                        changeCrest()
                    }
                    option<Happy>("Thanks!") {
                        welcome()
                    }
                }
            }
            option<Happy>("Thanks!") {
                welcome()
            }
        }
    }

    private suspend fun Player.welcome() {
        npc<Happy>("You're welcome, my ${if (male) "boy" else "girl"}.")
    }

    private suspend fun Player.discoverCrest() {
        val ancestry = ancestries.random(random)
        val crests = Tables.get("family_crests").rows()
        val crest = crests.first { it.rowId == ancestry }
        setCrest(crest)
        set("family_values_task", true)
        val name = crest.string("name")
        if (ancestry == "varrock") {
            npc<Neutral>("Well, I don't think you have any noble blood, but I see that your ancestors came from $name, so you can use that city's crest.")
        } else {
            npc<Neutral>("Well, I don't think you have any noble blood, but I see that your ancestors came from $name, so that can be your crest.")
        }
    }

    /**
     * Players on the Child of Saradomin task can get a money crest back afterwards for the normal price
     */
    private suspend fun Player.changeCrest() {
        val voucher = crest()?.rowId == "money" && !get("child_of_saradomin_task", false)
        if (voucher) {
            npc<Quiz>("Looking to tick off a hard task in your Falador Achievement diary, eh?")
            player<Neutral>("Perhaps.")
            npc<Neutral>("It's just that I realise you spent a lot on your current crest, it being the money crest and all, and I wish to inform you that we will be giving you a voucher allowing you to get your old crest back.")
            npc<Neutral>("Assuming you're changing to the Saradomin symbol, that is. You'll only ever get one voucher, though. We won't give you another once you've ticked off that task in your diary.")
            player<Happy>("That's very kind of you!")
            npc<Neutral>("Yes, well, duty to serve and all that. Unfortunately, I can't waive the usual 5,000 fee for changing your crest, though. There are sixteen different symbols; which one would you like?")
        } else {
            npc<Quiz>("Mmm, very well. Changing your crest will cost 5,000 coins. There are sixteen different symbols; which one would you like?")
        }
        chooseCrest(voucher)
    }

    private suspend fun Player.chooseCrest(voucher: Boolean, page: Int = 0) {
        val pages = Tables.get("family_crests").rows().chunked(4)
        choice {
            for (crest in pages[page]) {
                option(crest.string("name")) {
                    pickCrest(crest, voucher)
                }
            }
            option("More...") {
                chooseCrest(voucher, (page + 1) % pages.size)
            }
        }
    }

    private suspend fun Player.pickCrest(crest: RowDefinition, voucher: Boolean) {
        if (!canUse(crest)) {
            npc<Neutral>(crest.string("refuse"))
            chooseCrest(voucher)
            return
        }
        val coupon = crest.rowId == "money" && inventory.contains("money_crest_voucher")
        val cost = if (coupon) 5000 else crest.int("cost")
        if (crest.rowId == "money") {
            if (coupon) {
                npc<Neutral>("You wish to represent yourself by a moneybag? I can do that for you in exchange for that voucher, and the 5,000 coin fee of course.")
            } else {
                npc<Quiz>("You wish to represent yourself by a moneybag? I think to make that meaningful I should increase the price to 500,000 coins. Do you agree?")
            }
            var agreed = false
            choice {
                option<Neutral>("All right.") {
                    agreed = true
                }
                option<Neutral>("No way!") {
                    npc<Neutral>("Well we can't have just any pauper using a money-bag as a symbol, can we? You'll have to choose a different symbol.")
                    chooseCrest(voucher)
                }
            }
            if (!agreed) {
                return
            }
        }
        inventory.transaction {
            remove("coins", cost)
            if (coupon) {
                remove("money_crest_voucher")
            }
        }
        if (inventory.transaction.error != TransactionError.None) {
            player<Sad>("I'll have to go and get some money then.") // TODO proper message
            return
        }
        setCrest(crest)
        npc<Neutral>(crest.string("accept").replace("[sir]", if (male) "sir" else "madam"))
        if (crest.rowId != "saradomin") {
            return
        }
        set("child_of_saradomin_task", true)
        if (voucher) {
            addOrDrop("money_crest_voucher")
            npc<Neutral>("As I mentioned, here's a coupon allowing you turn your crest back to the money-bag if you so wish.")
            item("money_crest_voucher", "The herald hands you a voucher, then makes the necessary changes to your crest.")
        }
    }

    private fun Player.canUse(crest: RowDefinition): Boolean {
        val quest = crest.stringOrNull("quest")
        return when {
            quest != null -> questCompleted(quest)
            crest.rowId == "horse" -> toyHorses.any { inventory.contains(it) }
            crest.rowId == "skull" -> skulled
            else -> hasMax(Skill.Prayer, crest.int("prayer"))
        }
    }

    private fun Player.crest(): RowDefinition? = Tables.get("family_crests").rows().getOrNull(get("heraldry_crest", 0) - 1)

    private fun Player.setCrest(crest: RowDefinition) {
        set("heraldry_crest", Tables.get("family_crests").rows().indexOfFirst { it.rowId == crest.rowId } + 1)
    }

    private suspend fun Player.portraits() {
        npc<Quiz>("Mmm, well, there are a few portraits I can paint. I can only let you have one if you've got some connection with that person though. Who would you like?")
        choosePainting("portrait")
    }

    private suspend fun Player.landscapes() {
        npc<Quiz>("Mmm, well, I can paint a few places. Where have you had your adventures?")
        choosePainting("landscape")
    }

    private suspend fun Player.maps() {
        npc<Quiz>("Mmm, yes, ah, I have painted maps of the known world on several different sizes of parchment. Which would you like?")
        choosePainting("map")
    }

    private suspend fun Player.choosePainting(type: String) {
        choice {
            for (painting in Tables.get("herald_paintings").rows().filter { it.string("type") == type }) {
                option(painting.string("name")) {
                    buy(painting)
                }
            }
        }
    }

    private suspend fun Player.buy(painting: RowDefinition) {
        val quests = painting.stringListOrNull("quests") ?: emptyList()
        if (!quests.all { questCompleted(it) } || get("quest_points", 0) < painting.int("quest_points")) {
            npc<Confused>(painting.string("refuse"))
            statement(painting.string("requirement"))
            anotherPainting("Would you like a different painting?")
            return
        }
        val cost = painting.int("cost")
        npc<Neutral>("That will be, mmm, $cost coins please.")
        choice {
            option<Neutral>("All right.") {
                inventory.transaction {
                    remove("coins", cost)
                    add(painting.rowId)
                }
                when (inventory.transaction.error) {
                    TransactionError.None -> anotherPainting("There you go. Would you like another painting?")
                    is TransactionError.Full -> inventoryFull()
                    else -> message("You don't have enough coins to buy that.") // TODO proper message
                }
            }
            option<Neutral>("No thanks.") {
                anotherPainting("Well, mmm, maybe a different painting, mmm?")
            }
        }
    }

    private suspend fun Player.anotherPainting(text: String) {
        npc<Quiz>(text)
        choice {
            option("Yes - a portrait") { portraits() }
            option("Yes - a landscape") { landscapes() }
            option("Yes - a map") { maps() }
            option<Neutral>("No, thanks.") {
                npc<Neutral>("Mmm, well, see you some other time maybe.")
            }
        }
    }
}
