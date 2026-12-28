package content.minigame.mobilising_armies

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.CAMP
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.contracts
import content.quest.closeTabs
import content.quest.openTabs
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.Minimap
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.minimap
import world.gregs.voidps.engine.client.sendInterfaceSettings
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * Getting into a battle: the briefing room entrance asks for the scenario, formation and stake, then the player waits
 * in the scenario's briefing room, where Junior Cadet Mina counts down to the next game and sends those waiting into it.
 */
class MobilisingArmiesLobby : Script {

    init {
        objectOperate("Climb-down", "mobilising_armies_briefing_room_entrance") {
            enter()
        }

        interfaceOpened("mobilising_armies_scenario_select") { id ->
            unlock(id, (1..SCENARIOS).map { "button$it" })
        }

        for (scenario in Tables.get("mobilising_armies_scenarios").rows()) {
            interfaceOption("Select", "mobilising_armies_scenario_select:button${scenario.int("id")}") {
                // Junior Cadet Mal's walk-through only shows the screens
                if (training()) {
                    return@interfaceOption
                }
                // The button of a locked scenario says so itself, clicking it does nothing (footage, 2012)
                if (scenario.int("id") > get("mobilising_armies_scenario_unlocked", 1)) {
                    return@interfaceOption
                }
                if (scenario.rowId !in MobilisingArmiesGame.scenarios) {
                    message("That scenario isn't available yet.") // TODO hoard and rescue
                    return@interfaceOption
                }
                set("mobilising_armies_scenario", scenario.rowId)
                set("mobilising_armies_stake", 0)
                options(scenario)
            }

            entered("mobilising_armies_${scenario.rowId}_briefing_room") {
                // Footage, 2010-2011: no map and only the social, options and music tabs down here
                closeTabs()
                tab(Tab.FriendsList)
                minimap(Minimap.HideMap)
                // Back from a battle the overlay waits for the results scroll to be put away
                if (!contains("mobilising_armies_debrief")) {
                    overlay(scenario)
                }
            }

            // Footage, 2009 and 2010: the overlay isn't drawn behind the results scroll or Scenario Scores
            for (screen in listOf("mobilising_armies_results", "mobilising_armies_scoreboard", "mobilising_armies_scenario_scores")) {
                interfaceOpened(screen) {
                    close("mobilising_armies_waiting_room")
                }

                interfaceClosed(screen) {
                    if (screen == "mobilising_armies_results") {
                        clear("mobilising_armies_debrief")
                    }
                    if (tile in Areas["mobilising_armies_${scenario.rowId}_briefing_room"] && !contains("mobilising_armies_debrief")) {
                        overlay(scenario)
                    }
                }
            }

            exited("mobilising_armies_${scenario.rowId}_briefing_room") {
                openTabs()
                clearMinimap()
                close("mobilising_armies_waiting_room")
                clear("mobilising_armies_waiting")
            }
        }

        // TODO estimate: no source says what the table by Junior Cadet Mal showed, here Back and Next turn through the islands
        objectOperate("View", "mobilising_armies_map_table*") {
            map(1)
        }

        interfaceClosed("mobilising_armies_scenario_options") {
            clear("mobilising_armies_map")
        }

        interfaceOption("Back", "mobilising_armies_scenario_options:back_button") {
            val island = get("mobilising_armies_map", 0)
            if (island > 0) {
                map(if (island == 1) SCENARIOS else island - 1)
                return@interfaceOption
            }
            select()
        }

        interfaceOption("Next", "mobilising_armies_scenario_options:next_button") {
            val island = get("mobilising_armies_map", 0)
            if (island > 0) {
                map(island % SCENARIOS + 1)
                return@interfaceOption
            }
            open("mobilising_armies_scenario_investment")
            interfaces.sendVisibility("mobilising_armies_scenario_investment", "confirm_layer", false)
        }

        interfaceOption("Choose formation", "mobilising_armies_scenario_options:formation_button") {
            if (contains("mobilising_armies_map")) {
                return@interfaceOption
            }
            set("mobilising_armies_formation_choice", get("mobilising_armies_formation", 1))
            open("mobilising_armies_formation")
        }

        interfaceOpened("mobilising_armies_formation") { id ->
            unlock(id, (1..FORMATIONS).flatMap { listOf("button$it", "text$it") })
        }

        for (formation in Tables.get("mobilising_armies_formations").rows()) {
            for (component in listOf("button", "text")) {
                interfaceOption("Select", "mobilising_armies_formation:$component${formation.int("id")}") {
                    // Formations above the player's rank are greyed out by the client (clientscript 2496)
                    if (get("mobilising_armies_rank", 0) >= formation.int("rank")) {
                        set("mobilising_armies_formation_choice", formation.int("id"))
                    }
                }
            }
        }

        interfaceOption("Accept Selection", "mobilising_armies_formation:okbutton") {
            set("mobilising_armies_formation", get("mobilising_armies_formation_choice", 1))
            options(Rows.get("mobilising_armies_scenarios.${get("mobilising_armies_scenario", "conflict")}"))
        }

        for ((component, amount) in listOf("offercount_0" to 0, "offercount_10" to 10, "offercount_100" to 100, "offercount_500" to 500, "offercount_1k" to 1000, "offercount_10k" to 10_000, "offercount_all" to Int.MAX_VALUE, "offercount_set" to -1)) {
            interfaceOption("Add Investment", "mobilising_armies_scenario_investment:$component") {
                invest(if (amount == -1) intEntry("Enter amount:") else amount)
            }
        }

        interfaceOption("Back", "mobilising_armies_scenario_investment:back_button") {
            options(Rows.get("mobilising_armies_scenarios.${get("mobilising_armies_scenario", "conflict")}"))
        }

        interfaceOption("Play", "mobilising_armies_scenario_investment:play_button") {
            if (get("mobilising_armies_stake", 0) == 0) {
                // "You have not invested anything for this scenario." with Play anyway and Invest
                // Footage, 2010: the warning has the frame to itself
                interfaces.sendVisibility("mobilising_armies_scenario_investment", "base_layer", false)
                interfaces.sendVisibility("mobilising_armies_scenario_investment", "confirm_layer", true)
                return@interfaceOption
            }
            play()
        }

        interfaceOption("Play", "mobilising_armies_scenario_investment:confirm_play") {
            play()
        }

        interfaceOption("Invest", "mobilising_armies_scenario_investment:confirm_invest") {
            interfaces.sendVisibility("mobilising_armies_scenario_investment", "confirm_layer", false)
            interfaces.sendVisibility("mobilising_armies_scenario_investment", "base_layer", true)
        }

        objectOperate("Climb-up", "mobilising_armies_stairs_up_2") {
            // The stake is only paid once a battle starts
            clear("mobilising_armies_waiting")
            clear("mobilising_armies_stake")
            clear("mobilising_armies_scenario")
            tele(CAMP)
        }

        npcSpawn("junior_cadet_mina") {
            softTimers.start("mobilising_armies_briefing")
        }

        npcTimerStart("mobilising_armies_briefing") { 1 }

        npcTimerTick("mobilising_armies_briefing") { briefing(this) }

        npcOperate("Talk-to", "junior_cadet_mina") {
            // Her greeting and the options are from footage of July 2009, none of her answers is recorded
            npc<Neutral>("Hello!")
            choice("Select an Option") {
                option("Where am I?") {
                    npc<Neutral>("This is the briefing room. Wait here and you'll be sent into the next battle of this scenario.") // TODO proper message
                }
                option("Who are you?") {
                    npc<Neutral>("I'm Junior Cadet Mina. I look after the commanders waiting for a battle.") // TODO proper message
                }
                option("How is the battle going?") {
                    if (contains("mobilising_armies_scores")) {
                        open("mobilising_armies_scenario_scores")
                    } else {
                        npc<Neutral>("You haven't fought in one yet. Come back to me when you have.") // TODO proper message
                    }
                }
                option("Can I take another mission?") {
                    npc<Neutral>("Go back up the stairs and pick a scenario, once your squads are fit to fight.") // TODO proper message
                }
                option("I forgot.")
            }
        }

        interfaceOpened("mobilising_armies_scenario_scores") { id ->
            val scores: List<String> = get("mobilising_armies_scores", emptyList())
            for ((index, components) in listOf("mob_colour", "mob_squad", "mob_kill", "mob_status").withIndex()) {
                for (team in 1..TEAMS) {
                    interfaces.sendText(id, "$components$team", scores.getOrNull((team - 1) * TEAMS + index) ?: "")
                }
            }
            // TODO the layout is unseen in a client, what these four show is unknown
            for (component in listOf("text_13", "text_14", "text_18", "mob_spear")) {
                interfaces.sendText(id, component, "")
            }
        }

        npcOperate("Talk-to", "operator_jen,operator_lil,operator_dor,operator_gron") {
            // Footage, December 2018
            player<Quiz>("Where am I?")
            npc<Neutral>("You're in the briefing room. You'll be summoned to start a game soon. Each time the 'Next game' counter in the corner of the screen reaches zero, a new game begins.")
            npc<Neutral>("If you're not chosen to be in the next game, you'll be given a higher priority in the next.")
        }
    }

    /**
     * Scenario options of the scenario numbered [island] to look at only, without a formation to choose
     */
    private suspend fun Player.map(island: Int) {
        val scenario = Tables.get("mobilising_armies_scenarios").rows().first { it.int("id") == island }
        options(scenario)
        for (component in formation) {
            interfaces.sendVisibility("mobilising_armies_scenario_options", component, false)
        }
        set("mobilising_armies_map", island)
    }

    /**
     * Only worn items, squad contracts and the special unit contract may be taken into the briefing rooms, and it takes
     * ten squads fit to fight to play.
     */
    private suspend fun Player.enter() {
        val types = Tables.get("mobilising_armies_squads").rows()
        val defeated = types.map { it.item("defeated") }
        val allowed = types.map { it.item("contract") } + "special_unit_contract"
        val squads = Tables.int("mobilising_armies_costs.squad_limit.amount")
        // Footage, December 2018: a pack with anything else in it and fewer than ten contracts
        when {
            training() -> statement("You should finish Junior Cadet Mal's training before going down to the briefing rooms.") // TODO proper message
            inventory.items.any { it.id in defeated } -> statement("You'll have to resupply your defeated squads first.")
            inventory.items.any { it.isNotEmpty() && it.id !in allowed } -> statement("You must only have squad and special unit contracts in your inventory if you wish to play.")
            contracts(this).size != squads -> statement("You need $squads squad contracts in order to play a game.")
            follower != null -> statement("You can't take a follower down to the briefing rooms.") // TODO proper message
            else -> {
                if (get("mobilising_armies_scenario_unlocked", 0) < 1) {
                    set("mobilising_armies_scenario_unlocked", 1)
                }
                select()
            }
        }
    }

    /**
     * Adds [amount] to the stake as the keypad does on the client: never more than the player has or their rank allows
     * (clientscript 2508)
     */
    private fun Player.invest(amount: Int) {
        val rank = get("mobilising_armies_rank", 0)
        val limit = Tables.get("mobilising_armies_ranks").rows().last { rank >= it.int("rank") }.int("stake").coerceAtMost(get("mobilising_armies_investment_credits", 0))
        val stake = get("mobilising_armies_stake", 0)
        set(
            "mobilising_armies_stake",
            when {
                amount <= 0 -> 0
                amount == Int.MAX_VALUE -> limit
                stake + amount <= limit -> stake + amount
                else -> stake
            },
        )
    }

    private fun Player.training() = get("mobilising_armies_tutorial", 0) < Tables.int("mobilising_armies_battle.tutorial_finished.amount")

    private fun Player.play() {
        if (training()) {
            return
        }
        val scenario = Rows.get("mobilising_armies_scenarios.${get("mobilising_armies_scenario", "conflict")}")
        closeMenu()
        if (get("mobilising_armies_stake", 0) > get("mobilising_armies_investment_credits", 0)) {
            message("You don't have enough investment credits.")
            set("mobilising_armies_stake", 0)
            return
        }
        set("mobilising_armies_waiting", true)
        tele(scenario.tile("briefing_room"))
    }

    private fun Player.unlock(id: String, components: List<String>) {
        for (name in components) {
            val component = InterfaceDefinitions.getComponent(id, name) ?: continue
            sendInterfaceSettings(component.id, -1, -1, OPTION_1)
        }
    }

    /**
     * Junior Cadet Mina's count down in a briefing room. When it ends those waiting are sent into a game, if there are
     * enough of them; with more players than seats the ones left behind are more likely to join the next.
     */
    private fun briefing(mina: NPC): Int {
        val scenario = Tables.get("mobilising_armies_scenarios").rows().firstOrNull { mina.tile in Areas["mobilising_armies_${it.rowId}_briefing_room"] } ?: return Timer.CANCEL
        val total = Settings["mobilisingArmies.lobbyMinutes", 1] * TICKS_PER_MINUTE
        var remaining = mina["mobilising_armies_countdown", total] - 1
        var waiting = waiting(scenario)
        val needed = Settings["mobilisingArmies.minPlayers", 1]
        val fill = Settings["mobilisingArmies.botFill", true]
        if (remaining <= 0) {
            remaining = total
            // A battle takes two teams
            if (waiting.isNotEmpty() && waiting.size >= needed && (fill || waiting.size > 1) && scenario.rowId in MobilisingArmiesGame.scenarios) {
                val chosen = waiting.shuffled(random).sortedByDescending { it["mobilising_armies_priority", 0] }.take(scenario.stringList("teams").size)
                for (player in waiting - chosen.toSet()) {
                    val priority = player.inc("mobilising_armies_priority")
                    player.message("You have been given a priority rating of $priority, making it more likely that you will join the next game.")
                }
                // Bots take the seats left over, never one a waiting player could have
                MobilisingArmiesGame.start(scenario.rowId, if (fill) chosen + MobilisingArmiesBot.fill(scenario.rowId, chosen) else chosen)
                waiting = waiting(scenario)
            }
        }
        mina["mobilising_armies_countdown"] = remaining
        // TODO estimate: the count down is shown in minutes, footage of it is too edited to tell
        val text = "${(remaining + TICKS_PER_MINUTE - 1) / TICKS_PER_MINUTE}|${waiting.size} (need: $needed)"
        val area = Areas["mobilising_armies_${scenario.rowId}_briefing_room"]
        for (player in Players) {
            if (player.tile !in area || player["mobilising_armies_overlay", ""] == text) {
                continue
            }
            player["mobilising_armies_overlay"] = text
            player.interfaces.sendText("mobilising_armies_waiting_room", "time", text.substringBefore("|"))
            player.interfaces.sendText("mobilising_armies_waiting_room", "players", text.substringAfter("|"))
        }
        return Timer.CONTINUE
    }

    private fun Player.overlay(scenario: RowDefinition) {
        open("mobilising_armies_waiting_room")
        interfaces.sendText("mobilising_armies_waiting_room", "scenario_name", scenario.string("name"))
        // Junior Cadet Mina fills in the rest on her next tick
        clear("mobilising_armies_overlay")
    }

    companion object {
        /**
         * Scenario Selection lists how many players wait in each scenario's briefing room, the variables it reads need a
         * tick to arrive before it opens (clientscript 2486)
         */
        internal suspend fun Player.select() {
            closeMenu()
            for (scenario in Tables.get("mobilising_armies_scenarios").rows()) {
                set("mobilising_armies_players_${scenario.rowId}", waiting(scenario).size)
                sendVariable("mobilising_armies_players_${scenario.rowId}")
            }
            delay(1)
            open("mobilising_armies_scenario_select")
        }

        /**
         * Scenario options: the winning conditions and story, the island and the formation to line up in (clientscripts 2502-2504)
         */
        internal suspend fun Player.options(scenario: RowDefinition) {
            closeMenu()
            if (get("mobilising_armies_formation", 0) < 1) {
                set("mobilising_armies_formation", 1)
            }
            set("mobilising_armies_client_scenario", scenario.int("id"))
            set("mobilising_armies_client_formation", get("mobilising_armies_formation", 1))
            set("mobilising_armies_scenario_text", headings(scenario.string("conditions")))
            set("mobilising_armies_scenario_story", headings(scenario.string("story")))
            for (variable in listOf("client_scenario", "client_formation", "scenario_text", "scenario_story")) {
                sendVariable("mobilising_armies_$variable")
            }
            delay(1)
            open("mobilising_armies_scenario_options")
            interfaces.sendText("mobilising_armies_scenario_options", "title", "Scenario options: ${scenario.string("name")}")
            sendScript("mobilising_armies_scenario_map")
            sendScript("mobilising_armies_scenario_text")
            sendScript("mobilising_armies_formation_text")
        }

        /**
         * "Winning conditions:", "Special tasks:" and "Story:" are paler than the text under them (footage, 2009-2012)
         */
        private fun headings(text: String) = text.replace(headings, "<col=fcaf61>$0</col>")

        private fun waiting(scenario: RowDefinition): List<Player> {
            val area = Areas["mobilising_armies_${scenario.rowId}_briefing_room"]
            return Players.filter { it["mobilising_armies_waiting", false] && it.tile in area && !it.contains("mobilising_armies_game") }
        }

        private val headings = Regex("(Winning conditions|Special tasks|Story):")
        private val formation = listOf("formation_title", "formation_text", "formation_button", "formation_icon")
        private const val SCENARIOS = 4
        private const val FORMATIONS = 9
        private const val TEAMS = 4
        private const val TICKS_PER_MINUTE = 100

        // Lets the client send the first option of a component
        private const val OPTION_1 = 1 shl 1
    }
}
