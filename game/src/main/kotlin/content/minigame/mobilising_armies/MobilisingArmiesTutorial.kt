package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.minigame.mobilising_armies.MobilisingArmiesLobby.Companion.options
import content.minigame.mobilising_armies.MobilisingArmiesLobby.Companion.select
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Tile

/**
 * Junior Cadet Mal's tutorial, which everyone has to finish before commanding an army: his battle against the
 * mercenaries ([TutorialBattle]), then officer training around the command centre - handing in a commodity, hiring ten
 * squads with the credits he adds, buying special units and a look at the scenario screens.
 * Tutorial progress (varbit 6348) picks who the client shows in the camp and which options Junior Cadet Mal has; once it
 * reaches [FINISHED] his five extra lessons can be taken one after another, each adding two.
 * The wording is from footage of July 2009 where it was filmed and the later transcript otherwise.
 */
class MobilisingArmiesTutorial : Script {

    init {
        npcOperate("Talk-to", "junior_cadet_mal*") {
            endTour()
            when (val progress = get("mobilising_armies_tutorial", 0)) {
                0 -> crisis()
                in 1 until TutorialBattle.VICTORY -> returned()
                TutorialBattle.VICTORY -> victory()
                TOUR, LIST -> resume(progress)
                COMMODITY -> commodity()
                SQUADS -> whatNow()
                RECRUITER -> squads()
                SPECIAL_UNITS -> specialUnits()
                SCENARIOS -> {
                    npc<Neutral>("Okay, let's take a look at the scenario setup you'll go through when starting a game.")
                    scenarios()
                }
                else -> help()
            }
        }

        entered("mobilising_armies_camp") {
            if (remove<Boolean>("mobilising_armies_tutorial_won") == true) {
                queue("mobilising_armies_tutorial_victory", 1) {
                    victory()
                }
            }
        }

        moved {
            endTour()
        }

        playerDespawn {
            TutorialBattle.returnGliders(this)
        }

        interfaceClosed("mobilising_armies_commodities") {
            if (remove<Boolean>("mobilising_armies_tutorial_list") == true) {
                queue("mobilising_armies_tutorial_list") {
                    mal("Please bring me at least one commodity from the list.")
                }
            }
        }

        variableSet("mobilising_armies_investment_credits") { _, from, to ->
            if (get("mobilising_armies_tutorial", 0) != COMMODITY || (to as? Int ?: 0) <= (from as? Int ?: 0)) {
                return@variableSet
            }
            // His first exchange done, on to the recruiters. The credits are added before he speaks so that walking off
            // mid-sentence doesn't lose them.
            set("mobilising_armies_tutorial", SQUADS)
            clear("mobilising_armies_tutorial_invest_shown")
            addCredits(Tables.int("mobilising_armies_tutorial.squad_credits.amount"))
            // A strong queue closes the exchange
            strongQueue("mobilising_armies_tutorial_exchange", 1) {
                mal("Good job! Now you have some investment credits, it's time to get some squads! Go to the squad recruiters in the south-west building of this compound.", "happy")
                mal("As you're doing so well, I've put 1,000 investment credits in your A.R.M.S account.")
            }
        }

        interfaceOption("Select", "mobilising_armies_tutorial:*") {
            val lesson = Rows.getOrNull("mobilising_armies_lessons.${it.component}") ?: return@interfaceOption
            val progress = get("mobilising_armies_tutorial", 0)
            if (progress < lesson.int("step")) {
                message("You'll need to take the lessons before that one first.") // TODO proper message
                return@interfaceOption
            }
            close("mobilising_armies_tutorial")
            for (line in lesson.stringList("lines")) {
                mal(line)
            }
            if (progress == lesson.int("step")) {
                set("mobilising_armies_tutorial", progress + LESSON)
                // The list is coloured as it opens, the new progress needs a tick to arrive first (clientscript 2477)
                delay(1)
            }
            open("mobilising_armies_tutorial")
        }

        adminCommand("ma_tutorial", stringArg("step", desc = "progress 0-38, done or reset"), desc = "Set Junior Cadet Mal's tutorial progress: 0 new, 2-12 his battle, 14-26 officer training, 28 done, 38 every lesson taken") { args ->
            val progress = when (args[0]) {
                "done" -> FINISHED
                "reset" -> 0
                else -> args[0].toIntOrNull()?.takeIf { it in 0..LESSONS_DONE }
            }
            if (progress == null) {
                message("Use a number from 0 to $LESSONS_DONE, done or reset.")
                return@adminCommand
            }
            set("mobilising_armies_tutorial", progress)
            clear("mobilising_armies_tutorial_invest_shown")
            message("Tutorial progress set to $progress.")
        }
    }

    private suspend fun Player.mal(text: String, expression: String = "neutral") {
        npc("junior_cadet_mal_talk", expression, text)
    }

    private suspend fun Player.crisis() {
        player<Quiz>("What's the matter?")
        mal("Oh, such a crisis here at A.R.M.S!", "sad")
        offer()
    }

    private suspend fun Player.offer() {
        choice {
            option<Quiz>("Can I help?") {
                mal("Really? Rebellious mercenaries have made away with a cache of A.R.M.S's battle supplies, and all the other commanders are fighting a far-away battle.")
                mal("I've been left to 'hold the fort', but, being just one man, I don't think I can retrieve the stolen supplies.", "sad")
                player<Neutral>("Don't worry, we'll sort this out.")
                mal("Great, let's go! There's no time to lose.", "happy")
                set("mobilising_armies_tutorial", TutorialBattle.CAMERA)
                battle()
            }
            option<Quiz>("What's A.R.M.S?") {
                mal("The Army Recruitment and Mobilisation Society. We're here to make sure all war heroes and warriors can earn a living through honourable combat.")
                offer()
            }
        }
    }

    /**
     * Back at the camp gate with the battle unfinished, it starts again from the step that was reached
     */
    private suspend fun Player.returned() {
        mal("You're back! I still need your help with the battle.")
        choice {
            option<Neutral>("Okay, let's do this.") {
                battle()
            }
            option<Neutral>("Maybe some other time.") {
                mal("Oh no, what am I to do?", "sad")
            }
        }
    }

    private fun Player.battle() {
        closeMenu()
        if (!contains("mobilising_armies_game")) {
            TutorialBattle.start(this)
        }
    }

    private suspend fun Player.victory() {
        player<Happy>("Victory!")
        // Footage, July 2009: the view is fixed on the gate from here until the tour of the buildings
        view(GATE_VIEW)
        mal("You did it! You showed some superb potential. They left the stolen supplies behind; just in time, too, as the other officers have returned. I was hoping you'd let me train you to become an officer and lead more battles!", "happy")
        player<Happy>("Most definitely.")
        set("mobilising_armies_tutorial", TOUR)
        mal("Great!", "happy")
        tour()
    }

    private suspend fun Player.resume(progress: Int) {
        choice {
            option<Quiz>("So, can I continue with the officer training?") {
                mal("Certainly!", "happy")
                if (progress == TOUR) {
                    tour()
                } else {
                    commodities()
                }
            }
            option<Neutral>("Sorry, wrong person.") {
                mal("Oh, okay.")
            }
        }
    }

    /**
     * The view visits each building as he names it
     */
    private suspend fun Player.tour() {
        mal("This is the A.R.M.S Command Centre for Mobilising Armies.")
        mal("Our mercenaries are all war heroes. They desire money, adrenaline, combat and glory to such a degree that they'll fight for anyone.")
        mal("We set this centre up to make best use of their qualities, launching dangerous missions to outlying islands in search of treasure and fame.")
        player<Quiz>("Fair enough. So, what are all these buildings used for?")
        val lines = listOf(
            "First, there is the recruitment room, where you can recruit and manage your army.",
            "With an army, you'll be ready to proceed to the briefing rooms where you wait to join Mobilising Armies games.",
            "The special unit tent's where you can purchase special units to aid your squads.",
            "Finally, there's the officer tower. Through victory, you can climb the floors and claim the rewards that you are due.",
        )
        for ((index, line) in lines.withIndex()) {
            view(index)
            mal(line)
        }
        endTour()
        set("mobilising_armies_tutorial", LIST)
        commodities()
    }

    /**
     * Fixes the view on one of the [views]
     * TODO estimate: where the view stands for each, set by eye against footage
     */
    private fun Player.view(index: Int) {
        val (from, to) = views[index]
        set("mobilising_armies_tutorial_tour", true)
        moveCamera(from, heights[index])
        turnCamera(to, LOOK_HEIGHT)
    }

    private fun Player.endTour() {
        if (remove<Boolean>("mobilising_armies_tutorial_tour") == true) {
            clearCamera()
        }
    }

    private suspend fun Player.commodities() {
        mal("Commanding an army isn't cheap, so we trade in commodities that help our armies in battle.")
        mal("Basically, if you can make a tradeable item, we'll exchange it for investment credit. This credit can be spent around the command centre to set up battles and claim your due rewards. Here's the list...")
        set("mobilising_armies_tutorial", COMMODITY)
        set("mobilising_armies_tutorial_list", true)
        open("mobilising_armies_commodities")
    }

    private suspend fun Player.commodity() {
        if (get("mobilising_armies_tutorial_invest_shown", false)) {
            player<Quiz>("Can I invest now, please?")
            mal("Go ahead.")
            open("mobilising_armies_invest")
            return
        }
        // Footage of July 2009, the later transcript has "So, brought me any commodities?"
        mal("Have you found any commodities?", "quiz")
        if (inventory.items.none { it.isNotEmpty() && JuniorCadetMal.commodity(it) }) {
            choice {
                option("Not yet. Can I see the list please?") {
                    open("mobilising_armies_commodities")
                }
                option<Neutral>("Not yet. I'll be right back.")
            }
            return
        }
        player<Neutral>("Yes.")
        mal("Then let me show you how to invest.")
        open("mobilising_armies_tutorial_invest")
        // Split by hand: a colour tag spills over the lines that follow when the text is wrapped for it
        statement("Your items will be exchanged for <col=ff0000>investment credit</col>, which can be\nused to buy things around the command centre. We'll keep a record\nof your credit, so you can keep your mind on more important\nthings.")
        statement("You can simply select items from your inventory and then click on the Exchange button to invest. There's no going back, though, so make sure you're willing to give us the items you choose to exchange.")
        statement("At the bottom of the screen, you'll see items that are available in large quantities on the Grand Exchange. So, if you're looking to buy commodities, you'll find plenty of those items there. Talk to Mal next to make an investment.")
        close("mobilising_armies_tutorial_invest")
        set("mobilising_armies_tutorial_invest_shown", true)
        statement("Talk to Mal to start an investment.")
    }

    private suspend fun Player.whatNow() {
        player<Quiz>("What should I be doing now?")
        mal("It's time to go get some squads! Go to the squad recruiters in the south-west building of this compound. I've already given you 1,000 investment credits, which should cover the expense.")
    }

    private suspend fun Player.squads() {
        mal("Got 10 squads?", "quiz")
        val needed = Tables.int("mobilising_armies_costs.squad_limit.amount") - held()
        val cost = needed * Tables.int("mobilising_armies_costs.hire.amount")
        when {
            needed <= 0 -> {
                player<Happy>("Yep!")
                // 4,000 in footage of July 2009; the later transcript's 2,000 buys five of anything up to a glider
                addCredits(Tables.int("mobilising_armies_tutorial.special_unit_credits.amount"))
                set("mobilising_armies_tutorial", SPECIAL_UNITS)
                mal("Okay, go get some special units. I'll add 2,000 investment credits to your A.R.M.S account.")
            }
            get("mobilising_armies_investment_credits", 0) < cost -> {
                player<Sad>("Nope, and I think I'll need some more investment credit.")
                // TODO estimate: how much he adds, here what the missing squads cost
                set("mobilising_armies_investment_credits", cost)
                mal("Okay, I'll add some extra credit to your account. You need 10 squads in total from the recruiters.")
            }
            else -> {
                player<Quiz>("Nope, where do I get them from?")
                // The game's own slip, the recruiters are in the south-west
                mal("Go to the squad recruiters in the north-east corner of this compound.")
            }
        }
    }

    private suspend fun Player.specialUnits() {
        mal("Got some special units?", "quiz")
        if (Tables.get("mobilising_armies_special_units").rows().none { get("mobilising_armies_${it.rowId}", 0) > 0 }) {
            player<Quiz>("Nope, where do I get them from?")
            // As filmed in July 2009, the later transcript has "Go to the tables"
            mal("Go the tables under the tent in the north-east corner of this compound.")
            return
        }
        player<Happy>("Yep!")
        mal("Fantastic. Now, let's take a look at the scenario setup you'll see upon starting a game.", "happy")
        set("mobilising_armies_tutorial", SCENARIOS)
        scenarios()
    }

    /**
     * The three screens the briefing room stairs lead through, each explained in the chat box
     */
    private suspend fun Player.scenarios() {
        select()
        statement("Once you go down the briefing room stairs (south of Mal) you will be presented with this screen. From here, you can select which scenario you wish to play and see how many players are waiting to play each.")
        options(Rows.get("mobilising_armies_scenarios.conflict"))
        statement("Upon selecting a scenario, you'll be given information about it - including how to play and how to win. It's on here that you'll also be able to select your squad formation.")
        open("mobilising_armies_scenario_investment")
        interfaces.sendVisibility("mobilising_armies_scenario_investment", "confirm_layer", false)
        statement("On the next screen, you'll see the investment credit that you previously handed to Mal.")
        statement("If you wish, you can invest some credit in the scenario. The amount you invest has no effect on the battle itself, but the more you invest, the greater your possible rewards.")
        close("mobilising_armies_scenario_investment")
        set("mobilising_armies_tutorial", FINISHED)
        mal("After the set up, you'll find yourself in a briefing room - just wait and the next game will begin if there are enough players. I can give you extra lessons on rewards and special activities you can perform in some scenarios: just talk to me further if you want to see them. Now you're all ready for battle - congratulations!", "happy")
    }

    private suspend fun Player.help() {
        mal("How might I help you?", "quiz")
        choice("Select an Option") {
            option("Extra training.") {
                mal("These are optional, remember.")
                open("mobilising_armies_tutorial")
            }
            option("Invest commodities.") {
                open("mobilising_armies_invest")
            }
            option("What are commodities?") {
                open("mobilising_armies_commodities")
            }
            option<Neutral>("Nothing, thanks.")
        }
    }

    private fun Player.held(): Int {
        val contracts = Tables.get("mobilising_armies_squads").rows().flatMap { listOf(it.item("contract"), it.item("defeated")) }
        return inventory.items.count { it.id in contracts } + bank.items.count { it.id in contracts }
    }

    private fun Player.addCredits(amount: Int) {
        set("mobilising_armies_investment_credits", (get("mobilising_armies_investment_credits", 0) + amount).coerceAtMost(Tables.int("mobilising_armies_costs.investment_limit.amount")))
    }

    companion object {
        // Tutorial progress (varbit 6348) through officer training. The client shows Junior Cadet Mal's Commodities option
        // from 20, Invest from 22 and Training from 28, and colours the extra lessons by the even values 28-38
        // (clientscript 2477).
        // TODO estimate: which value the other steps had
        internal const val TOUR = 16
        internal const val LIST = 18
        internal const val COMMODITY = 20
        internal const val SQUADS = 22
        internal const val RECRUITER = 23
        internal const val SPECIAL_UNITS = 24
        internal const val SCENARIOS = 26
        internal const val FINISHED = 28
        private const val LESSON = 2
        private const val LESSONS_DONE = 38
        private const val LOOK_HEIGHT = 200
        private const val GATE_VIEW = 4

        // Where the view stands and what it looks at: recruitment room, briefing room entrance, special unit tent,
        // officer tower, camp gate
        private val views = listOf(
            Tile(2410, 2836) to Tile(2402, 2826),
            Tile(2412, 2832) to Tile(2412, 2824),
            Tile(2424, 2828) to Tile(2424, 2841),
            Tile(2427, 2828) to Tile(2427, 2841),
            Tile(2413, 2840) to Tile(2413, 2848),
        )
        private val heights = listOf(2200, 1000, 1100, 1100, 1300)
    }
}
