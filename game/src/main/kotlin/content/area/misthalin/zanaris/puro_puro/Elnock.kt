package content.area.misthalin.zanaris.puro_puro

import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit

class Elnock : Script {

    private val exchanges = mapOf(
        "imp_repellent" to listOf("baby_impling_jar" to 3, "young_impling_jar" to 2, "gourmet_impling_jar" to 1),
        "magic_butterfly_net" to listOf("gourmet_impling_jar" to 3, "earth_impling_jar" to 2, "essence_impling_jar" to 1),
        "jar_generator" to listOf("essence_impling_jar" to 3, "eclectic_impling_jar" to 2, "nature_impling_jar" to 1),
    )

    /**
     * Any one of these can be exchanged for empty jars, least valuable first
     */
    private val jarred = listOf("baby", "young", "gourmet", "earth", "essence", "eclectic", "spirit", "nature", "magpie", "ninja", "pirate", "dragon", "zombie", "kingly")
        .map { "${it}_impling_jar" }

    init {
        npcOperate("Talk-to", "elnock_inquisitor") {
            if (!get("puro_puro_starter_kit", false)) {
                starterKit() // TODO first time dialogue
                return@npcOperate
            }
            npc<Neutral>("Ah, good day, it's you again. Would you like to trade, or get an impling collector's scroll? Or can I help you some other way?")
            menu()
        }

        npcOperate("Quick-start", "elnock_inquisitor") {
            if (!get("puro_puro_starter_kit", false)) {
                starterKit()
                return@npcOperate
            }
            if (get("elnock_stored_jars", 0) == 0 && get("elnock_stored_net", 0) == 0 && get("elnock_stored_repellent", 0) == 0) {
                message("Elnock isn't storing any equipment for you.") // TODO proper message
                return@npcOperate
            }
            withdrawAll()
        }

        npcOperate("Trade", "elnock_inquisitor") {
            exchange()
        }

        npcOperate("Exchange", "elnock_inquisitor") {
            store()
        }

        interfaceOpened("elnock_exchange") {
            for (reward in listOf("imp_repellent", "magic_butterfly_net", "jar_generator")) {
                interfaces.sendItem("elnock_exchange", "${reward}_reward", Item(reward))
            }
            interfaces.sendItem("elnock_exchange", "impling_jars_reward", Item("impling_jar"))
        }

        interfaceOption("Select", "elnock_exchange:imp_repellent") {
            set("elnock_exchange_selection", "imp_repellent")
        }

        interfaceOption("Select", "elnock_exchange:magic_butterfly_net") {
            set("elnock_exchange_selection", "magic_butterfly_net")
        }

        interfaceOption("Select", "elnock_exchange:jar_generator") {
            set("elnock_exchange_selection", "jar_generator")
        }

        interfaceOption("Select", "elnock_exchange:impling_jars") {
            set("elnock_exchange_selection", "impling_jar")
        }

        interfaceOption(id = "elnock_exchange:confirm") {
            confirmExchange()
        }

        interfaceOption(id = "elnock_exchange:shop") {
            close("elnock_exchange")
            buy()
        }

        interfaceOpened("elnock_storage") {
            open("elnock_storage_side")
            sendStorage()
        }

        interfaceClosed("elnock_storage") {
            close("elnock_storage_side")
        }

        interfaceOption(id = "elnock_storage:impling_jar") {
            withdrawJars(amount(it.option) ?: return@interfaceOption)
        }

        interfaceOption(id = "elnock_storage:butterfly_net") {
            withdrawNet()
        }

        interfaceOption(id = "elnock_storage:imp_repellent") {
            withdrawRepellent()
        }

        interfaceOption(id = "elnock_storage:store_all") {
            storeJars(Int.MAX_VALUE)
            storeNet()
            storeRepellent()
        }

        interfaceOption(id = "elnock_storage:withdraw_all") {
            withdrawAll()
        }

        interfaceOption(id = "elnock_storage_side:impling_jar") {
            storeJars(amount(it.option) ?: return@interfaceOption)
        }

        interfaceOption(id = "elnock_storage_side:butterfly_net") {
            storeNet()
        }

        interfaceOption(id = "elnock_storage_side:imp_repellent") {
            storeRepellent()
        }
    }

    private suspend fun Player.starterKit() {
        if (inventory.spaces < 9) {
            npc<Neutral>("I have some equipment to get you started, but you'll need nine free spaces to carry it.") // TODO proper message
            return
        }
        set("puro_puro_starter_kit", true)
        inventory.add("butterfly_net")
        inventory.add("impling_jar", 7)
        inventory.add("impling_scroll")
        npc<Happy>("Here's a net, some jars and a scroll to get you started.") // TODO proper message
    }

    private suspend fun Player.menu() {
        choice("What would you like to say?") {
            catchImplings()
            option<Quiz>("Can I trade some jarred implings please?") {
                exchange()
            }
            option<Quiz>("Could you store some equipment for me?") {
                npc<Neutral>("I suppose I could keep hold of a net and a few empty jars for you. Just give me what you want me to hold.")
                store()
            }
            spareEquipment()
            option("More...") {
                more()
            }
        }
    }

    private suspend fun Player.more() {
        choice("What would you like to say?") {
            option("Can I have an impling collector's scroll, please?") {
                if (carriesItem("impling_scroll")) {
                    npc<Confused>("You've already got one with you - carrying more won't help! You can always get replacements from me if you lose it.")
                    return@option
                }
                if (inventory.add("impling_scroll")) {
                    item("impling_scroll", "Elnock gives you a scroll. If you check it whilst in the maze, you will see how many of each impling you have captured.")
                    menu()
                } else {
                    message("You don't have enough inventory space.")
                }
            }
            wheat()
            buyJars()
            thanks()
            option("Back...") {
                menu()
            }
        }
    }

    private fun ChoiceOption.spareEquipment() {
        option<Quiz>("Do you have some spare equipment I can use?") {
            npc<Happy>("I have already given you some equipment.")
            npc<Neutral>("If you are ready to start hunting implings, then enter the main part of the maze.")
            npc<Neutral>("Just push through the wheat that surrounds the centre of the maze and get catching!")
            choice("What would you like to say?") {
                wheat()
                thanks()
            }
        }
    }

    private fun ChoiceOption.wheat() {
        option<Quiz>("Can you tell me about the wheat?") {
            npc<Neutral>("The wheat here can be hard to push through and pushing through it can make you stronger. I found it easier to push through it for about half an hour just after coming through a temporary crop circle. I call it")
            npc<Neutral>("the Farmer's Affinity.")
            player<Quiz>("I want to become stronger pushing through the wheat.")
            choice("Turn wheat Strength XP ON?") {
                option("Yes") {
                    set("puro_puro_strength_xp", true)
                }
                option("No") {
                    set("puro_puro_strength_xp", false)
                }
            }
        }
    }

    private fun ChoiceOption.catchImplings() {
        option<Neutral>("Can you remind me how to catch implings again?") {
            npc<Neutral>("Certainly.")
            npc<Neutral>("Firstly you will need a butterfly net in which to catch them and at least one special impling jar to store an impling.")
            npc<Neutral>("You will also require some experience as a Hunter since these creatures are elusive. The more immature implings require less experience, but some of the rarer implings are extraordinarily hard to find and catch.")
            npc<Neutral>("Once you have caught one, you may break the jar open and obtain the object the impling is carrying. Alternatively, you may exchange certain combinations of jars with me. I will return the jars to my clients. In")
            npc<Neutral>("exchange I will be able to provide you with some equipment that may help you hunt butterflies more effectively.")
            npc<Neutral>("Also, beware. Those imps walking around the maze do not like the fact that their kindred spirits are being captured and will attempt to steal any full jars you have on you, setting the implings free.")
            choice("What would you like to say?") {
                jars()
                thievingImps()
                equipment("So what's this equipment you can give me then?")
                spareEquipment()
                buyJars()
            }
        }
    }

    private fun ChoiceOption.thievingImps() {
        option("Tell me more about these thieving imps.") {
            npc<Neutral>("Imps and implings appear to be related, and the imps here are quite protective of their smaller relations. If you allow them to get too close then they will attempt to steal jarred implings from your pack, if you have them.")
            npc<Neutral>("They will then set them free, dropping your jar on the floor. So, if you're quick, you may be able to catch it again.")
            npc<Neutral>("I have some impling deterrent which I may trade if you prove that you can catch implings well.")
            choice("What would you like to say?") {
                jars()
                equipment("So what's this equipment you can give me, then?")
                spareEquipment()
                buyJars()
                thanks()
            }
        }
    }

    private fun ChoiceOption.jars() {
        option("Tell me more about these jars.") {
            npc<Neutral>("You cannot use an ordinary butterfly jar as a container as the implings will escape from them with ease. However, I have done some investigation and have come up with a solution - if a butterfly jar is coated")
            npc<Neutral>("with a thin layer of a substance noxious to them they become incapable of escape.")
            player<Quiz>("What substance is that, then?")
            npc<Neutral>("I have tried a few experiments with the help of a friend back home, and it turns out that a combination of anchovy oil and flowers - marigolds, rosemary or nasturtiums - will work.")
            player<Quiz>("How do you make anchovy oil then?")
            npc<Neutral>("I'd grind up some cooked anchovies and pass them through a sieve.")
            player<Quiz>("Where do I make these jars?")
            npc<Neutral>("Well, I believe there is a chemist in Rimmington that has a small still that you could use.")
            player<Quiz>("Is there anywhere I can buy these jars?")
            npc<Neutral>("Well I may be able to let you have a few - if it means you will start hunting these implings - although I do not have an infinite supply.")
            npc<Neutral>("Would you like to buy some?")
            choice("Would you like to buy some impling jars?") {
                option("Yes") {
                    buy()
                }
                option("No") {
                    choice("What would you like to say?") {
                        thievingImps()
                        equipment("So what's this equipment you can give me, then?")
                        spareEquipment()
                        buyJars()
                        thanks()
                    }
                }
            }
        }
    }

    private fun ChoiceOption.buyJars() {
        option<Neutral>("Can I buy a few impling jars?") {
            buy()
        }
    }

    private fun ChoiceOption.equipment(text: String) {
        option<Quiz>(text) {
            npc<Neutral>("I have been given permission by my clients to give three pieces of equipment to able hunters.")
            npc<Neutral>("Firstly, I have some imp deterrent. If you bring me three baby implings, two young implings and one gourmet impling already jarred, I will give you a vial. Imps don't like the smell, so they will be less likely to")
            npc<Neutral>("steal jarred implings from you.")
            npc<Neutral>("Secondly, I have magical butterfly nets. If you bring me three gourmet implings, two earth implings and one essence impling I will give you a new net. It will help you catch both implings and butterflies.")
            npc<Neutral>("Lastly, I have magical jar generators. If you bring me three essence implings, two eclectic implings and one nature impling I will give you a jar generator. This object will create either butterfly or impling jars (up to")
            npc<Neutral>("a limited number of charges) without having to carry a pack full of them.")
            choice("What would you like to say?") {
                jars()
                thievingImps()
                spareEquipment()
                buyJars()
                thanks()
            }
        }
    }

    private fun ChoiceOption.thanks() {
        option<Happy>("Thanks, I'll get going.")
    }

    /*
        Buying jars
     */

    private suspend fun Player.buy() {
        val today = TimeUnit.SECONDS.toDays(epochSeconds().toLong()).toInt()
        val bought = if (get("elnock_jar_day", 0) == today) get("elnock_jars_bought", 0) else 0
        val available = JARS_PER_DAY - bought
        if (available <= 0) {
            npc<Neutral>("You've already purchased 10 jars today, that's enough. Please come back tomorrow if you'd like to buy more.")
            return
        }
        npc<Neutral>("I usually prefer trading these jars for implings, but if you desperately need them I'm willing to sell you up to 10 jars per day.")
        npc<Neutral>("I will sell these jars for 2,000 coins each. How many would you like to purchase?")
        val jars = intEntry("How many jars would you like to purchase? (1 - $available)").coerceAtMost(available)
        if (jars <= 0) {
            return
        }
        val cost = jars * JAR_COST
        npc<Neutral>("So you would like to purchase $jars ${"jar".plural(jars)}, costing you a total of ${cost.toDigitGroupString()} coins. Is that correct?")
        choice("Purchase $jars impling ${"jar".plural(jars)} for ${cost.toDigitGroupString()} coins?") {
            option("Yes") {
                inventory.transaction {
                    remove("coins", cost)
                    add("impling_jar", jars)
                }
                when (inventory.transaction.error) {
                    is TransactionError.Deficient -> npc<Neutral>("You don't seem to have brought enough coins, please come back with ${cost.toDigitGroupString()} coins if you'd like to buy the jars.")
                    is TransactionError.Full -> message("You don't have enough inventory space.")
                    TransactionError.None -> {
                        set("elnock_jar_day", today)
                        set("elnock_jars_bought", bought + jars)
                        npc<Neutral>("Here you go. You can come back if you need more and tomorrow I will have another 10 jars ready for purchase.")
                    }
                    else -> {}
                }
            }
            option("No") {
                npc<Neutral>("My time is valuable, please give me a serious offer next time.")
            }
        }
    }

    /*
        Exchange
     */

    private fun Player.exchange() {
        clear("elnock_exchange_selection")
        open("elnock_exchange")
    }

    private fun Player.confirmExchange() {
        val selection: String = get("elnock_exchange_selection") ?: return
        val required = if (selection == "impling_jar") {
            listOf((jarred.firstOrNull { inventory.contains(it) } ?: "baby_impling_jar") to 1)
        } else {
            exchanges.getValue(selection)
        }
        val amount = if (selection == "impling_jar") 3 else 1
        inventory.transaction {
            for ((id, count) in required) {
                remove(id, count)
            }
            add(selection, amount)
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                if (selection == "jar_generator") {
                    clear("jar_generator_charges")
                }
                close("elnock_exchange")
            }
            is TransactionError.Full -> message("You don't have enough inventory space.")
            else -> message("You don't have the required implings in jars to trade for this.")
        }
    }

    /*
        Storage
     */

    private fun Player.store() {
        open("elnock_storage")
        tab(Tab.Inventory)
    }

    private fun Player.withdrawAll() {
        withdrawJars(Int.MAX_VALUE)
        withdrawNet()
        withdrawRepellent()
    }

    private fun Player.sendStorage() {
        for (variable in listOf("elnock_stored_jars", "elnock_stored_net", "elnock_stored_repellent")) {
            sendVariable(variable)
        }
    }

    private suspend fun Player.amount(option: String): Int? = when (option.substringAfter(' ')) {
        "1" -> 1
        "5" -> 5
        "All" -> Int.MAX_VALUE
        "X" -> intEntry("Enter amount:").takeIf { it > 0 }
        else -> null
    }

    private fun Player.storeJars(amount: Int) {
        val stored = get("elnock_stored_jars", 0)
        val count = minOf(amount, inventory.count("impling_jar"), MAX_STORED_JARS - stored)
        if (count > 0 && inventory.remove("impling_jar", count)) {
            set("elnock_stored_jars", stored + count)
        }
    }

    private fun Player.withdrawJars(amount: Int) {
        val stored = get("elnock_stored_jars", 0)
        val count = minOf(amount, stored, inventory.spaces)
        if (count > 0 && inventory.add("impling_jar", count)) {
            set("elnock_stored_jars", stored - count)
        }
    }

    private fun Player.storeNet() {
        if (get("elnock_stored_net", 0) != 0) {
            return
        }
        if (inventory.remove("magic_butterfly_net")) {
            set("elnock_stored_net", 2)
        } else if (inventory.remove("butterfly_net")) {
            set("elnock_stored_net", 1)
        }
    }

    private fun Player.withdrawNet() {
        val net = when (get("elnock_stored_net", 0)) {
            1 -> "butterfly_net"
            2 -> "magic_butterfly_net"
            else -> return
        }
        if (inventory.add(net)) {
            set("elnock_stored_net", 0)
        }
    }

    private fun Player.storeRepellent() {
        if (get("elnock_stored_repellent", 0) == 0 && inventory.remove("imp_repellent")) {
            set("elnock_stored_repellent", 1)
        }
    }

    private fun Player.withdrawRepellent() {
        if (get("elnock_stored_repellent", 0) == 1 && inventory.add("imp_repellent")) {
            set("elnock_stored_repellent", 0)
        }
    }

    companion object {
        private const val JARS_PER_DAY = 10
        private const val JAR_COST = 2000
        private const val MAX_STORED_JARS = 127
    }
}
