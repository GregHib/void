package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.minigame.mobilising_armies.Squads.Companion.selected
import content.minigame.mobilising_armies.Squads.Companion.showCommands
import content.quest.clearInstance
import content.quest.closeTabs
import content.quest.joinInstance
import content.quest.openTabs
import content.quest.setInstanceLogout
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.command.intArg
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.instruction.instruction
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.client.instruction.MovedCamera
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.Delta
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * A battle of Mobilising Armies: two to four teams of ten squads fight over a private copy of the scenario's island
 * until one team is left, the scenario's objective is met or time runs out.
 *
 * Each battle has a controller npc in the corner of its island whose timer drives the rounds and whose
 * "mobilising_armies_*" variables hold its state: scenario, ticks played, teams, and per team colour its commander
 * (account name, a [MobilisingArmiesBot] for a seat no player took), status (playing, defeated, forfeit, won) and kills.
 * Commanders are hidden, see the island through a free camera and order their squads about, see [Squads].
 */
class MobilisingArmiesGame : Script {

    init {
        for (scenario in scenarios.keys - "tutorial") {
            adminCommand("ma_$scenario", desc = "Start a Mobilising Armies ${scenario.replaceFirstChar { it.uppercase() }} against bots") {
                if (contains("mobilising_armies_game")) {
                    message("You are already in a battle.")
                    return@adminCommand
                }
                if (contracts(this).size < SQUADS) {
                    message("You need ten squad contracts, see ::ma_contracts.")
                    return@adminCommand
                }
                // Bots can't log in while the players are being gone through for their commands
                val account = accountName
                World.queue("mobilising_armies_$scenario") {
                    val player = Players.findByAccount(account) ?: return@queue
                    start(scenario, listOf(player) + MobilisingArmiesBot.fill(scenario, listOf(player)))
                }
            }
        }

        adminCommand("ma_contracts", desc = "Replace the inventory with ten Mobilising Armies squad contracts") {
            inventory.clear()
            for (type in Tables.stringList("mobilising_armies_bot_armies.balanced.squads")) {
                inventory.add(Rows.get("mobilising_armies_squads.$type").item("contract"))
            }
        }

        adminCommand("ma_var", stringArg("name"), intArg("value"), desc = "Set a number of the battle being commanded, e.g. gold_red or cave_gold_0 in Hoard, tzhaar_red in Rescue") { args ->
            game()?.set("mobilising_armies_${args[0]}", args[1].toInt())
        }

        adminCommand("ma_rank", intArg("rank"), desc = "Set Mobilising Armies rank") { args ->
            set("mobilising_armies_rank", args[0].toInt())
            clear("mobilising_armies_rank_gained")
        }

        adminCommand("ma_credits", intArg("amount"), desc = "Set Mobilising Armies reward credits") { args ->
            set("mobilising_armies_reward_credits", args[0].toInt())
        }

        // Everything on the island is measured from where the controller stands: it must not stroll off
        npcDefaultMode("mobilising_armies_game_controller") { EmptyMode }

        npcTimerStart("mobilising_armies_game") { 1 }

        npcTimerTick("mobilising_armies_game") { tick(this) }

        playerDespawn {
            val game = game() ?: return@playerDespawn
            when {
                get("mobilising_armies_settled", false) -> {
                    val loot: Map<String, Int> = get("mobilising_armies_loot", emptyMap())
                    leave(CAMP)
                    collect(loot)
                }
                // A battle the server cuts short costs nobody anything
                World.shuttingDown -> {
                    inc("mobilising_armies_investment_credits", get("mobilising_armies_stake", 0))
                    leave(CAMP)
                }
                else -> forfeit(game)
            }
        }

        interfaceOption("Forfeit game", "mobilising_armies_side_forfeit:forfeit_button") {
            // The question takes the button's place
            interfaces.sendVisibility("mobilising_armies_side_forfeit", "forfeit_button", false)
            interfaces.sendVisibility("mobilising_armies_side_forfeit", "confirm_layer", true)
        }

        interfaceOption("Decline forfeit", "mobilising_armies_side_forfeit:decline") {
            interfaces.sendVisibility("mobilising_armies_side_forfeit", "confirm_layer", false)
            interfaces.sendVisibility("mobilising_armies_side_forfeit", "forfeit_button", true)
        }

        interfaceOption("Confirm forfeit", "mobilising_armies_side_forfeit:confirm") {
            val game = game() ?: return@interfaceOption
            if (!get("mobilising_armies_settled", false)) {
                forfeit(game)
            }
        }

        for ((index, phrase) in Tables.stringList("mobilising_armies_phrases.battle.lines").withIndex()) {
            interfaceOption("Select", "mobilising_armies_chat:text${index + 1}") {
                val game = game() ?: return@interfaceOption
                val text = when (index) {
                    INVESTED_PHRASE -> "$phrase ${get("mobilising_armies_stake", 0)}"
                    RANK_PHRASE -> "$phrase ${get("mobilising_armies_rank", 0)}"
                    else -> phrase
                }
                // The speaker's name and line are in their team's colour with a space before the colon
                val line = "<col=${colours[get("mobilising_armies_team", "none")] ?: "ffffff"}>$name : $text"
                for (commander in commanders(game)) {
                    commander.battleMessage(line)
                }
            }
        }

        for (id in listOf("mobilising_armies_status_overlay", "mobilising_armies_side_camera")) {
            // The higher the step the further out the view is (clientscript 2612, seen in the client)
            interfaceOption(id = "$id:plus") {
                zoom(-1)
            }

            interfaceOption(id = "$id:minus") {
                zoom(1)
            }

            // Forward, right, back and left are a quarter turn apart
            for ((index, button) in listOf("n", "e", "s", "w").withIndex()) {
                interfaceOption("View", "$id:$button") {
                    pan(index * 2)
                }
            }
        }

        instruction<MovedCamera> { player ->
            val game = player.game() ?: return@instruction
            val before = player.facing()
            player["mobilising_armies_camera_yaw"] = yaw
            // The client reports a turn of its view at most once in 20 cycles, so a button pressed straight after a
            // turn gets here ahead of the direction it was pressed in (client, packet 55): the first report to follow
            // a slide is the way the view faced, and the slide is made again from where it began
            val pans: List<Int> = player.remove("mobilising_armies_pans") ?: return@instruction
            val from: Tile = player.remove("mobilising_armies_pan_from") ?: return@instruction
            if (GameLoop.tick <= player["mobilising_armies_pan_tick", 0] + 1 && player.facing() != before) {
                player.slide(game, from, pans)
            }
        }

        interfaceOption("Reset view", "mobilising_armies_status_overlay:component_2") {
            resetView()
        }

        interfaceOption("Reset view", "mobilising_armies_side_camera:reset") {
            resetView()
        }

        interfaceOption("Show breakdown", "mobilising_armies_results:show_breakdown") {
            showResults(breakdown = true)
        }

        interfaceOption("Show overview", "mobilising_armies_results:show_main") {
            showResults(breakdown = false)
        }
    }

    private fun Player.zoom(change: Int) {
        if (game() == null) {
            return
        }
        // The script that applies the step re-centres the camera on the commander
        set("mobilising_armies_camera_zoom", (get("mobilising_armies_camera_zoom", 0) + change).coerceIn(0, ZOOM_STEPS))
        sendVariable("mobilising_armies_camera_zoom")
        set("mobilising_armies_camera_moved", 1)
    }

    /**
     * The client slides its own view five tiles a click (clientscripts 2613-2616) but only ever knows the squads
     * within 15 tiles of its player, so the unseen commander goes where the view went. The slide runs along the
     * compass point the camera faces, a quarter [turn]s round from it.
     */
    private fun Player.pan(turn: Int) {
        val game = game() ?: return
        val pans: MutableList<Int> = getOrPut("mobilising_armies_pans") { mutableListOf() }
        if (pans.isEmpty() || GameLoop.tick > get("mobilising_armies_pan_tick", 0) + 1) {
            pans.clear()
            set("mobilising_armies_pan_from", tile)
        }
        pans.add(turn)
        set("mobilising_armies_pan_tick", GameLoop.tick)
        slide(game, tile, listOf(turn))
    }

    /**
     * Moves the commander from [from] a slide for each of the quarter [turns], stopping at the island's edge
     */
    private fun Player.slide(game: NPC, from: Tile, turns: List<Int>) {
        val island = game.tile.region.tile
        var to = from
        for (turn in turns) {
            val (x, y) = PAN[(facing() + turn) % PAN.size]
            to = to.copy(x = (to.x + x).coerceIn(island.x, island.x + ISLAND_EDGE), y = (to.y + y).coerceIn(island.y, island.y + ISLAND_EDGE))
        }
        tele(to)
        // The client forgets its own slide half a second on unless it is told the same
        sendCamera()
        set("mobilising_armies_camera_moved", 2)
    }

    /**
     * The compass point the view faces of the eight the client splits its camera's turn into, clockwise from north
     * (clientscript 2617)
     */
    private fun Player.facing(): Int {
        val yaw = get("mobilising_armies_camera_yaw", 0)
        return when {
            yaw < 128 || yaw >= 1920 -> 0
            yaw < 384 -> 7
            yaw < 650 -> 6
            yaw < 896 -> 5
            yaw < 1152 -> 4
            yaw < 1408 -> 3
            yaw < 1664 -> 2
            else -> 1
        }
    }

    /**
     * Where the view is centred and the map square it may slide about in. The client's camera buttons look 16 tiles
     * north-east of the coordinate (clientscript 2612), so the square is the one that coordinate is in.
     */
    private fun Player.sendCamera() {
        val corner = tile.minus(CAMERA_OFFSET, CAMERA_OFFSET)
        set("mobilising_armies_camera_coord", (tile.level shl 28) or (corner.x shl 14) or corner.y)
        set("mobilising_armies_camera_map_x", corner.region.x)
        set("mobilising_armies_camera_map_y", corner.region.y)
    }

    private fun Player.resetView() {
        if (game() == null) {
            return
        }
        set("mobilising_armies_camera_zoom", Tables.int("mobilising_armies_battle.camera_zoom.amount"))
        sendVariable("mobilising_armies_camera_zoom")
        set("mobilising_armies_camera_reset", true)
        set("mobilising_armies_camera_moved", 1)
    }

    private fun tick(game: NPC): Int {
        val ticks = game.inc("mobilising_armies_ticks")
        val commanders = commanders(game)
        for (commander in commanders) {
            commander.flush()
        }
        if (game["mobilising_armies_over", false]) {
            if (commanders.isNotEmpty()) {
                return Timer.CONTINUE
            }
            for (npc in NPCs.at(game.tile.regionLevel)) {
                if (npc["mobilising_armies_game", -1] == game.index) {
                    NPCs.remove(npc)
                }
            }
            SpecialUnits.clear(game)
            NPCs.remove(game)
            return Timer.CANCEL
        }
        SpecialUnits.tick(game, ticks)
        Squads.tick(game, ticks)
        scenarios[game["mobilising_armies_scenario", ""]]?.tick(game, ticks)
        if (ticks % Tables.int("mobilising_armies_battle.round_ticks.amount") == 0) {
            SquadCombat.round(game)
            scenarios[game["mobilising_armies_scenario", ""]]?.round(game)
            judge(game)
            for (commander in commanders(game)) {
                commander.hud(game)
            }
        }
        if (!game["mobilising_armies_over", false] && ticks >= gameTicks()) {
            finish(game, winner = null, reason = "")
        }
        return Timer.CONTINUE
    }

    /**
     * Knocks out teams with no squads left and ends the battle once it is decided
     */
    private fun judge(game: NPC) {
        val scenario = scenarios[game["mobilising_armies_scenario", ""]]
        // Before anyone is knocked out: an army can complete the objective in the round it loses its last squad
        val objective = scenario?.objective(game)
        if (objective != null) {
            finish(game, objective, scenario.objectiveReason)
            return
        }
        for (colour in playing(game)) {
            if (Squads.squads(game, colour).isNotEmpty()) {
                continue
            }
            game["mobilising_armies_status_$colour"] = "defeated"
            announce(game, colour, "was defeated!")
            val commander = commander(game, colour) ?: continue
            commander.settle(game, "lost", "All of your units were defeated.")
            commander.depart(game)
        }
        val remaining = playing(game)
        when {
            remaining.size <= 1 -> finish(game, remaining.firstOrNull(), LAST_ARMY)
            // Nobody is left to command the squads still standing
            remaining.none { game.contains("mobilising_armies_commander_$it") } -> finish(game, null, "")
        }
    }

    /**
     * Ends the battle for every team still playing, [winner] is null when time ran out
     */
    private fun finish(game: NPC, winner: String?, reason: String) {
        game["mobilising_armies_over"] = true
        game["mobilising_armies_objective"] = winner != null && reason != LAST_ARMY
        for (colour in playing(game)) {
            game["mobilising_armies_status_$colour"] = if (colour == winner) {
                "won"
            } else if (winner == null) {
                "timeout"
            } else {
                "lost"
            }
        }
        for (colour in game["mobilising_armies_teams", emptyList<String>()]) {
            val commander = commander(game, colour) ?: continue
            if (commander["mobilising_armies_settled", false]) {
                continue
            }
            when (winner) {
                colour -> commander.settle(game, if (reason == LAST_ARMY) "won" else "objective", reason)
                null -> commander.settle(game, "timeout", "The battle ran out of time.") // TODO proper message
                else -> commander.settle(game, "lost", "Another army completed the objective.") // TODO proper message
            }
            commander.depart(game)
        }
        // A commander knocked out by the strike that ended the battle sees how it ended for the others too
        for (commander in commanders(game)) {
            commander["mobilising_armies_scores"] = scores(game)
        }
    }

    private fun announce(game: NPC, colour: String, event: String) {
        for (commander in commanders(game)) {
            commander.battleMessage("Game: Team ${TEAMS.indexOf(colour) + 1} $event")
        }
    }

    /**
     * Leaving early: the commander loses every squad, their special units and their stake, and gains nothing
     */
    private fun Player.forfeit(game: NPC) {
        val colour: String = get("mobilising_armies_team", "none")
        settle(game, "forfeit", "")
        message("You decided to forfeit the game. You therefore have lost your squads and special units.")
        for (squad in Squads.squads(game, colour)) {
            NPCs.remove(squad)
        }
        if (game["mobilising_armies_status_$colour", ""] == "playing") {
            game["mobilising_armies_status_$colour"] = "forfeit"
            announce(game, colour, "left the game.")
        }
        // TODO estimate: where a commander who forfeits is put, everyone else returns to the briefing room
        leave(CAMP)
    }

    /**
     * Works out what the battle cost and earned the commander straight away, so nothing is lost or repeated should they
     * log out before the results are shown. [outcome] is won, objective, lost, timeout or forfeit.
     */
    private fun Player.settle(game: NPC, outcome: String, reason: String) {
        set("mobilising_armies_settled", true)
        MobilisingArmiesRating.record(this, game)
        val colour: String = get("mobilising_armies_team", "none")
        val scenario = Rows.get("mobilising_armies_scenarios.${game["mobilising_armies_scenario", "conflict"]}")
        val standing = if (outcome == "forfeit") emptySet() else Squads.squads(game, colour).map { it["mobilising_armies_slot", 0] }.toSet()
        // Defeated squads have to be resupplied, the survivors are restored for free
        // TODO estimate: a forfeit leaves all ten contracts defeated, "lose all your squads" could also mean they are taken away
        val slots: List<Int> = get("mobilising_armies_contract_slots", emptyList())
        val types: List<String> = get("mobilising_armies_contract_types", emptyList())
        for ((index, slot) in slots.withIndex()) {
            if (index + 1 in standing) {
                continue
            }
            val row = Rows.get("mobilising_armies_squads.${types[index]}")
            inventory.replace(slot, row.item("contract"), row.item("defeated"))
        }
        if (outcome == "forfeit") {
            for (unit in Tables.get("mobilising_armies_special_units").rows()) {
                set("mobilising_armies_${unit.rowId}", 0)
            }
            inventory.remove("special_unit_contract")
            return
        }
        val stake = get("mobilising_armies_stake", 0)
        val kills = get("mobilising_armies_squads_defeated", 0)
        val ticks = game["mobilising_armies_ticks", 0]
        val won = outcome == "won" || outcome == "objective"

        val commanded = get("mobilising_armies_orders", 0) >= Tables.int("mobilising_armies_battle.rank_orders.amount")
        var gain = 0
        if (ticks >= Tables.int("mobilising_armies_battle.rank_minutes.amount") * TICKS_PER_MINUTE && commanded) {
            gain = gainRank(Tables.int(if (won) "mobilising_armies_battle.rank_win.amount" else "mobilising_armies_battle.rank_played.amount"))
        }

        val rank = get("mobilising_armies_rank", 0)
        // The stake limit's tier also sets the rank modifier and the least a battle pays, from the rank it was fought at
        val tier = Tables.get("mobilising_armies_ranks").rows().last { rank - gain >= it.int("rank") }
        val rankModifier = tier.int("modifier")
        val endModifier = when (outcome) {
            "objective" -> scenario.int("objective_modifier")
            "won" -> scenario.int("kill_modifier")
            else -> Tables.int("mobilising_armies_battle.loss_modifier.amount")
        }
        val time = timeModifier(ticks)
        val killModifier = kills * scenario.int("kill_reward")
        // Fits 34 results in footage of 2009-2018 to the credit. Too few commands earn nothing (footage, 2010 and 2018)
        val earned = if (commanded) tier.int("base") + (time + killModifier + stake * rankModifier * endModifier / 10000).coerceAtLeast(0) else 0
        if (!commanded) {
            val quit = outcome == "won" && game["mobilising_armies_teams", emptyList<String>()].all { it == colour || game["mobilising_armies_status_$it", ""] == "forfeit" }
            if (quit) {
                inc("mobilising_armies_investment_credits", stake)
                set("mobilising_armies_result_idle", "The game ended as your opponent quit,<br>and you didn't issue enough commands,<br>so your investment has been refunded.")
            } else {
                set("mobilising_armies_result_idle", "You didn't do enough commanding in that game<br>to earn a reward - you need to<br>issue at least ${Tables.int("mobilising_armies_battle.rank_orders.amount")} commands.")
            }
        }
        val credits = inc("mobilising_armies_reward_credits", earned)

        // The scenarios unlock one after another, win or lose
        set("mobilising_armies_scenario_unlocked", maxOf(get("mobilising_armies_scenario_unlocked", 1), (scenario.int("id") + 1).coerceAtMost(Tables.get("mobilising_armies_scenarios").rows().size)))
        MobilisingArmiesScoreboard.record(this)
        MobilisingArmiesRewards.rechargeLocator(this)
        MobilisingArmiesRewards.refillQuestKit(this)

        set("mobilising_armies_result_title", if (won) "YOU WON" else "YOU LOST") // TODO proper message: the title when time runs out
        set("mobilising_armies_result_reason", reason)
        // Footage: "You gained a Rank." (2010-11), "You gained 2 Rank points." (2010) and, of a battle that gave none, only
        // "You have 9,250 Rank points." (2012)
        val gained = when (gain) {
            0 -> "You have ${rank.toDigitGroupString()} Rank points."
            1 -> "You gained a Rank.<br>You now have ${rank.toDigitGroupString()} Rank points."
            else -> "You gained $gain Rank points.<br>You now have ${rank.toDigitGroupString()} Rank points."
        }
        set("mobilising_armies_result_rank", gained)
        set("mobilising_armies_result_reward", "Scenario investment: ${stake.toDigitGroupString()}<br>Reward credits earned: ${earned.toDigitGroupString()}<br>Current reward credits: ${credits.toDigitGroupString()}")
        // Footage, September 2011: no squad level line since squad levels went in August 2009
        set("mobilising_armies_result_breakdown", "Scenario investment: ${stake.toDigitGroupString()}<br>End condition modifier: $endModifier%<br>Player Rank modifier: $rankModifier%<br>Time modifier: $time<br>Kill count modifier: ${killModifier.toDigitGroupString()}")
        set("mobilising_armies_result_earned", earned)
        set("mobilising_armies_scores", scores(game))
        set("mobilising_armies_winner", won)
    }

    /**
     * Adds up to [amount] rank, no more than the hourly limit allows
     * @return the rank gained
     */
    private fun Player.gainRank(amount: Int): Int {
        val now = epochSeconds()
        if (now - get("mobilising_armies_rank_hour", 0) >= SECONDS_PER_HOUR) {
            // TODO estimate: the hour is counted from the first rank gained in it
            set("mobilising_armies_rank_hour", now)
            set("mobilising_armies_rank_gained", 0)
        }
        val gain = amount.coerceAtMost(Settings["mobilisingArmies.rankPerHour", 12] - get("mobilising_armies_rank_gained", 0)).coerceAtLeast(0)
        if (gain < amount) {
            val minutes = ((get("mobilising_armies_rank_hour", 0) + SECONDS_PER_HOUR - now + 59) / 60).coerceAtLeast(1)
            message("You need to wait another $minutes ${if (minutes == 1) "minute" else "minutes"} before you can gain more rank.")
        }
        inc("mobilising_armies_rank_gained", gain)
        inc("mobilising_armies_rank", gain)
        return gain
    }

    /**
     * The four cells of Scenario Scores: team, squads left, squads defeated and how its battle ended
     */
    private fun scores(game: NPC): List<String> {
        val teams: List<String> = game["mobilising_armies_teams", emptyList()]
        val siege = game["mobilising_armies_scenario", ""] == "siege"
        return TEAMS.flatMap { colour ->
            if (colour !in teams) {
                return@flatMap listOf("", "", "", "")
            }
            val status = when (game["mobilising_armies_status_$colour", ""]) {
                // Footage, 2009: "Won - captured the castle", "Lost - another team captured the castle", "Won - last team on the field", "Lost - all units defeated" and "Not available"
                "won" -> if (game["mobilising_armies_objective", false]) (if (siege) "Won - captured the castle" else "Won - objective completed") else "Won - last team on the field" // TODO proper message: Hoard and Rescue
                "defeated" -> "Lost - all units defeated"
                "forfeit" -> "Lost - forfeited" // TODO proper message
                "lost" -> if (siege) "Lost - another team captured the castle" else "Lost - objective completed by another team" // TODO proper message: Hoard and Rescue
                "timeout" -> "Lost - out of time" // TODO proper message
                else -> "Not available"
            }
            listOf(
                // Footage, 2009: each team's name is in its colour
                "<col=${colours[colour]}>${colour.replaceFirstChar { it.uppercase() }} team",
                "Squads left: ${Squads.squads(game, colour).size}/$SQUADS",
                "Squads defeated by army: ${game["mobilising_armies_kills_$colour", 0]}",
                "End status: $status",
            )
        }
    }

    /**
     * A couple of seconds after the battle is over for them the commander is back in the briefing room, where the
     * results scroll opens a few seconds later (footage, August 2010)
     */
    private fun Player.depart(game: NPC) {
        val room = Rows.get("mobilising_armies_scenarios.${game["mobilising_armies_scenario", "conflict"]}").tile("briefing_room")
        // An open message box would hold the way back up
        closeDialogue()
        queue("mobilising_armies_end", END_TICKS) {
            if (!contains("mobilising_armies_game")) {
                return@queue
            }
            val colour: String = get("mobilising_armies_team", "none")
            val loot: Map<String, Int> = get("mobilising_armies_loot", emptyMap())
            // Footage, 2009 and 2010: the room's "Players waiting" overlay isn't there on the way back from a battle
            set("mobilising_armies_debrief", true)
            leave(room)
            collect(loot)
            val mina = NPCs.at(room.regionLevel).firstOrNull { it.id == "junior_cadet_mina" }
            // Footage, 2010 and 2012: yellow overhead text, the welcome stands over the cadet at the briefing room's table
            if (get("mobilising_armies_winner", false)) {
                mina?.say("$name of the ${colour.replaceFirstChar { it.uppercase() }} team was the winner.")
            } else {
                mina?.say("Here's $name of the ${colour.replaceFirstChar { it.uppercase() }} team. Welcome to the briefing room.")
            }
            delay(SCROLL_TICKS)
            showResults(breakdown = false)
        }
    }

    /**
     * Hands over what the squads found exploring, commanders carry nothing but contracts into a battle
     * TODO estimate: a find there is no room for goes whole to the bank, or failing that the floor
     */
    private fun Player.collect(loot: Map<String, Int>) {
        for ((item, amount) in loot) {
            val name = ItemDefinitions.get(item).name.lowercase()
            when {
                inventory.add(item, amount) -> continue
                bank.add(item, amount) -> message("You can't carry the $name your squads found, it has been sent to your bank.") // TODO proper message
                else -> {
                    FloorItems.add(tile, item, amount, revealTicks = 100, disappearTicks = 200, owner = this)
                    message("You can't carry the $name your squads found, it has been left on the floor.") // TODO proper message
                }
            }
        }
    }

    private fun Player.showResults(breakdown: Boolean) {
        if (!contains("mobilising_armies_result_title")) {
            return
        }
        open("mobilising_armies_results")
        // The scroll's second layer only holds the button back to the overview
        interfaces.sendVisibility("mobilising_armies_results", "breakdown_layer", breakdown)
        interfaces.sendVisibility("mobilising_armies_results", "show_breakdown", !breakdown)
        interfaces.sendText("mobilising_armies_results", "reasoning", "")
        if (breakdown) {
            // Footage, September 2011: small print with the numbers in green, a time modifier below zero in red and what
            // was earned set apart
            val lines = get("mobilising_armies_result_breakdown", "").split("<br>").map {
                val value = it.substringAfter(": ")
                "${it.removeSuffix(value)}<col=${if (value.startsWith("-")) "c00000" else "005000"}>$value</col>"
            }
            interfaces.sendText("mobilising_armies_results", "main_title", "")
            interfaces.sendText("mobilising_armies_results", "result", "")
            interfaces.sendText("mobilising_armies_results", "reward", "")
            interfaces.sendText("mobilising_armies_results", "reasoning", get("mobilising_armies_result_idle") ?: "~ Reward credit breakdown ~<br><br>${lines.joinToString("<br>")}<br><br>Reward credits earned: ${get("mobilising_armies_result_earned", 0).toDigitGroupString()}")
        } else {
            interfaces.sendText("mobilising_armies_results", "main_title", get("mobilising_armies_result_title", ""))
            interfaces.sendText("mobilising_armies_results", "result", get("mobilising_armies_result_reason", ""))
            interfaces.sendText("mobilising_armies_results", "reward", get("mobilising_armies_result_idle") ?: "${get("mobilising_armies_result_rank", "")}<br>${get("mobilising_armies_result_reward", "")}")
        }
    }

    /**
     * Sends what was held back a tick: the client applies variables and text later than it runs scripts, so a script
     * that reads them has to follow a tick behind, and the camera follows where the client believes the player is.
     */
    private fun Player.flush() {
        for (script in remove<List<String>>("mobilising_armies_scripts") ?: emptyList()) {
            sendScript(script)
        }
        val next: List<String>? = remove("mobilising_armies_scripts_next")
        if (next != null) {
            set("mobilising_armies_scripts", next)
        }
        // The chat box adds the line itself when it arrives (clientscript 2622), one a tick so none are skipped
        val lines: MutableList<String>? = get("mobilising_armies_chat")
        if (!lines.isNullOrEmpty()) {
            set("mobilising_armies_chat_line", lines.removeAt(0))
            sendVariable("mobilising_armies_chat_line")
        }
        val camera = get("mobilising_armies_camera_moved", 0)
        if (camera == 1) {
            sendCamera()
            val reset = remove<Boolean>("mobilising_armies_camera_reset") == true
            if (reset) {
                // The script turns the view back to face north
                set("mobilising_armies_camera_yaw", 0)
            }
            sendScript("camera_unlock", get("mobilising_armies_camera_zoom", 0), if (reset) 1 else 0)
            // The star on the camera tab's "My location" box, a pixel a tile with north at the top
            val island = tile.region.tile
            interfaces.sendPosition("mobilising_armies_side_camera", "player_location", tile.x - island.x - STAR_CENTRE, ISLAND_EDGE - (tile.y - island.y) - STAR_CENTRE)
        }
        if (camera > 0) {
            set("mobilising_armies_camera_moved", camera - 1)
        }
    }

    companion object {
        /**
         * The scenarios that can be played, by row of the mobilising_armies_scenarios table, and Junior Cadet Mal's
         * tutorial battle which has no row
         */
        internal val scenarios: Map<String, Scenario> = mapOf("conflict" to Conflict, "siege" to Siege, "hoard" to Hoard, "rescue" to Rescue, "tutorial" to TutorialBattle)

        // Where the stairs out of a briefing room lead, by the briefing room entrance
        val CAMP = Tile(2412, 2826)

        // Team numbers of "Game: Team 3 was defeated!" and the team varbit
        private val TEAMS = listOf("red", "green", "blue", "yellow")
        private val colours = mapOf("red" to "ff0000", "green" to "00ff00", "blue" to "0000ff", "yellow" to "ffff00")
        internal val tabs = listOf("mobilising_armies_side_camera", "mobilising_armies_side_command", "mobilising_armies_side_special", "mobilising_armies_side_units", "mobilising_armies_side_forfeit")
        private val results = listOf("title", "reason", "rank", "reward", "breakdown", "earned", "idle")

        // The pictures on the scenario's own Squad Commands buttons, hidden until shown
        internal val icons = mapOf("siege" to listOf("button4_icon_wall", "button5_collect"), "hoard" to listOf("button4_icon_cave_collect"), "rescue" to listOf("button4_icon_rescue", "button5_steal"))
        private const val SQUADS = 10
        private const val SQUAD_SIZE = 2
        private const val TICKS_PER_MINUTE = 100
        private const val SECONDS_PER_HOUR = 3600
        private const val ZOOM_STEPS = 4
        private const val CAMERA_OFFSET = 16
        private const val ISLAND_EDGE = 63
        private const val ISLAND_MIDDLE = 32
        private const val STAR_CENTRE = 4

        // Five tiles a click, four each way on a diagonal, clockwise from north (clientscripts 2613-2616)
        private val PAN = listOf(0 to 5, 4 to 4, 5 to 0, 4 to -4, 0 to -5, -4 to -4, -5 to 0, -4 to 4)
        private const val CAMERA_PITCH = 180
        private const val LAST_ARMY = "You were leading the last surviving army."
        private const val INVESTED_PHRASE = 2
        private const val RANK_PHRASE = 3

        // Footage, August 2010 and January 2011: the loading card lasts about 3 seconds, a finished battle stays on screen
        // for about 2 seconds and the results scroll opens about 4 seconds after arriving in the briefing room
        private const val CARD_TICKS = 5
        private const val END_TICKS = 3
        private const val SCROLL_TICKS = 6

        fun Player.game(): NPC? = NPCs.indexed(get("mobilising_armies_game", -1))?.takeIf { it.id == "mobilising_armies_game_controller" }

        /**
         * The player commanding [colour]'s team, null once they have left
         */
        fun commander(game: NPC, colour: String): Player? {
            val account: String = game["mobilising_armies_commander_$colour"] ?: return null
            return Players.findByAccount(account)?.takeIf { it["mobilising_armies_game", -1] == game.index }
        }

        fun commanders(game: NPC): List<Player> = game["mobilising_armies_teams", emptyList<String>()].mapNotNull { commander(game, it) }

        /**
         * Colours of the teams still in the battle
         */
        fun playing(game: NPC): List<String> = game["mobilising_armies_teams", emptyList<String>()].filter { game["mobilising_armies_status_$it", ""] == "playing" }

        /**
         * Squad contracts carried, as rows of the mobilising_armies_squads table paired with their inventory slot
         */
        fun contracts(player: Player): List<Pair<String, Int>> {
            val types = Tables.get("mobilising_armies_squads").rows().associate { it.item("contract") to it.rowId }
            return player.inventory.items.withIndex().mapNotNull { (slot, item) -> types[item.id]?.let { it to slot } }
        }

        /**
         * Adds a line to the battle chat, which covers the chat box for as long as the battle lasts
         */
        fun Player.battleMessage(text: String) {
            getOrPut("mobilising_armies_chat") { mutableListOf<String>() }.add(text)
        }

        /**
         * Shows a commander what they examined in a message box, as the battle chat covers the chat box (footage, August
         * and September 2010). Not in the tutorial's battle, where Junior Cadet Mal is talking in its place.
         * @return whether [player] is in such a battle
         */
        internal fun examine(player: Player, text: String): Boolean {
            val game = player.game() ?: return false
            if (game["mobilising_armies_scenario", ""] == "tutorial" || player["mobilising_armies_settled", false]) {
                return false
            }
            player.closeDialogue()
            player.weakQueue("mobilising_armies_examine") {
                statement(text)
            }
            return true
        }

        /**
         * Runs a client script next tick, once the variables it reads have arrived
         */
        fun Player.laterScript(id: String) {
            val scripts = getOrPut("mobilising_armies_scripts_next") { mutableListOf<String>() }
            if (id !in scripts) {
                scripts.add(id)
            }
        }

        /**
         * Starts a battle of [scenario] between [players], who are seated at random. Seats left over stay empty, see
         * [MobilisingArmiesBot.fill].
         * @return the battle's controller
         */
        fun start(scenario: String, players: List<Player>): NPC {
            val row = Rows.get("mobilising_armies_scenarios.$scenario")
            val region = Region(row.int("region"))
            val instance = Instances.small()
            get<DynamicZones>().copy(region, instance, levels = 1)
            val offset = instance.offset(region)
            val game = NPCs.add("mobilising_armies_game_controller", instance.tile)
            game["mobilising_armies_scenario"] = scenario
            val teams = row.stringList("teams")
            val tents = row.tileList("tents")
            val seated = mutableListOf<String>()
            for ((index, seat) in teams.indices.shuffled(random).withIndex()) {
                val player = players.getOrNull(index) ?: continue
                val colour = teams[seat]
                seated.add(colour)
                MobilisingArmiesRating.seat(game, colour, player)
                game["mobilising_armies_status_$colour"] = "playing"
                val contracts = contracts(player).take(SQUADS)
                val formation = Tables.get("mobilising_armies_formations").rows().firstOrNull { it.int("id") == player["mobilising_armies_formation", 1] }?.rowId ?: "wedge"
                val squads = deploy(game, colour, contracts.map { it.first }, formation, tents[seat].add(offset), scenarios[scenario]?.start(colour)?.add(offset))
                game["mobilising_armies_commander_$colour"] = player.accountName
                player["mobilising_armies_contract_slots"] = contracts.map { it.second }
                player["mobilising_armies_contract_types"] = contracts.map { it.first }
                player.join(game, instance, offset, colour, squads)
            }
            game["mobilising_armies_teams"] = teams.filter { it in seated }
            scenarios[scenario]?.setup(game)
            game.softTimers.start("mobilising_armies_game")
            return game
        }

        /**
         * A squad was defeated by [colour]'s team with [cause], "squad" or a special unit, called before it is removed
         */
        internal fun defeated(game: NPC, squad: NPC, colour: String, cause: String) {
            scenarios[game["mobilising_armies_scenario", ""]]?.defeated(game, squad, colour, cause)
            // Cannons and chinchompas strike the squads of their own army too, which is no achievement
            if (squad["mobilising_armies_team", ""] != colour) {
                game.inc("mobilising_armies_kills_$colour")
                val killer = commander(game, colour)
                if (killer != null) {
                    // "Squads defeated" on the overlay
                    killer.inc("mobilising_armies_squads_defeated")
                    killer.battleMessage("You defeated a squad.")
                }
            }
            val owner = commander(game, squad["mobilising_armies_team", ""]) ?: return
            owner.battleMessage("One of your squads has been defeated.")
            // My Squads crosses the squad out in the colour of the team that defeated it
            val slot = squad["mobilising_armies_slot", 1]
            // TODO estimate: a squad the castle's mages finish off is crossed out in red
            owner["mobilising_armies_unit_cross_$slot"] = (TEAMS.indexOf(colour) + 1).coerceAtLeast(1)
            owner.laterScript("mobilising_armies_unit_cross_$slot")
            if (owner["mobilising_armies_selected", -1] == squad.index) {
                owner.clear("mobilising_armies_selected")
                owner.clearHint(HintType.NPC)
                Squads.clearCommands(owner)
            }
        }

        /**
         * Reward credit time modifier of a battle that lasted [ticks], by the whole minutes played
         */
        internal fun timeModifier(ticks: Int): Int {
            val modifiers = Tables.intList("mobilising_armies_time_modifiers.minutes.modifiers")
            return modifiers[(ticks / TICKS_PER_MINUTE).coerceAtMost(modifiers.lastIndex)]
        }

        private fun gameTicks() = Settings["mobilisingArmies.gameMinutes", 30] * TICKS_PER_MINUTE

        /**
         * Lines [types] up in [formation] in front of the command tent at [tent], facing the middle of the island.
         * The middle of the back row is at [back], or straight out from the tent.
         */
        private fun deploy(game: NPC, colour: String, types: List<String>, formation: String, tent: Tile, back: Tile?): List<NPC> {
            val x = game.tile.x + 32 - tent.x
            val y = game.tile.y + 32 - tent.y
            val facing = when {
                abs(y) >= abs(x) -> if (y > 0) Direction.NORTH else Direction.SOUTH
                else -> if (x > 0) Direction.EAST else Direction.WEST
            }
            val right = when (facing) {
                Direction.NORTH -> Direction.EAST
                Direction.EAST -> Direction.SOUTH
                Direction.SOUTH -> Direction.WEST
                else -> Direction.NORTH
            }
            val row = Rows.get("mobilising_armies_formations.$formation")
            val across = row.intList("across")
            val forward = row.intList("forward")
            val distance = Tables.int("mobilising_armies_battle.back_row.amount")
            val rear = back ?: tent.add(facing.delta.x * distance, facing.delta.y * distance)
            val starts = forward.map { rear.add(Delta(facing.delta.x * it, facing.delta.y * it)) }
            // A tent in a corner of its island hasn't the room for a wide formation on one side: the formation moves
            // along by as many tiles as its end squads fall short of the shore or the island's edge
            val short = types.indices.map { abs(across[it]) - reach(game, starts[it], if (across[it] > 0) right else right.inverse(), abs(across[it])) }
            val shift = (types.indices.filter { across[it] < 0 }.maxOfOrNull { short[it] } ?: 0) - (types.indices.filter { across[it] > 0 }.maxOfOrNull { short[it] } ?: 0)
            return types.mapIndexed { index, type ->
                // Each squad stands as far out from the middle of its row as it could have walked
                val wanted = across[index] + shift
                val side = if (wanted > 0) right else right.inverse()
                val steps = reach(game, starts[index], side, abs(wanted))
                Squads.spawn(game, colour, index + 1, type, starts[index].add(Delta(side.delta.x * steps, side.delta.y * steps)), facing)
            }
        }

        /**
         * How many of [limit] steps to the [side] a squad could walk from [start] without leaving the island
         */
        private fun reach(game: NPC, start: Tile, side: Direction, limit: Int): Int {
            val steps: StepValidator = get()
            val island = game.tile.region
            var tile = start
            for (step in 0 until limit) {
                val next = tile.add(side)
                if (next.region != island || next.add(SQUAD_SIZE - 1, SQUAD_SIZE - 1).region != island || !steps.canTravel(tile.level, tile.x, tile.y, side.delta.x, side.delta.y, SQUAD_SIZE)) {
                    return step
                }
                tile = next
            }
            return limit
        }

        /**
         * Puts the player in command of [colour]'s team: unseen, with the stake paid and the battle's tabs for the camera,
         * squad commands, special units, squads and forfeiting in place of their own.
         */
        internal fun Player.join(game: NPC, instance: Region, offset: Delta, colour: String, squads: List<NPC>) {
            close("mobilising_armies_waiting_room")
            clear("mobilising_armies_waiting")
            clear("mobilising_armies_priority")
            for (result in results) {
                clear("mobilising_armies_result_$result")
            }
            dec("mobilising_armies_investment_credits", get("mobilising_armies_stake", 0).coerceAtLeast(0))
            joinInstance(instance)
            set("instance_offset", offset.id)
            set("instance_logout", true)
            setInstanceLogout(CAMP)
            set("mobilising_armies_game", game.index)
            set("mobilising_armies_team", colour)
            set("mobilising_armies_scenario", game["mobilising_armies_scenario", "conflict"])
            set("mobilising_armies_squads_defeated", 0)
            set("remote_interact", true)
            // Hides the player from everyone including themselves, except staff (rights >= 2) who always see players
            appearance.hidden = true
            flagAppearance()
            // Loaded from its middle the whole island is in the client's scene, which rebuilds with a freeze whenever its
            // player comes near the edge of it
            tele(instance.tile.add(ISLAND_MIDDLE, ISLAND_MIDDLE))
            // The view opens on the middle of the formation
            tele(squads.first().tile.copy(x = squads.sumOf { it.tile.x } / squads.size, y = squads.sumOf { it.tile.y } / squads.size))
            queue("mobilising_armies_start") {
                intro(game, squads)
            }
        }

        private suspend fun Player.intro(game: NPC, squads: List<NPC>) {
            val scenario: String = game["mobilising_armies_scenario", "conflict"]
            val colour: String = get("mobilising_armies_team", "none")
            closeTabs()
            for (squad in squads) {
                val slot = squad["mobilising_armies_slot", 1]
                val race = Rows.get("mobilising_armies_races.${Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")}")
                set("mobilising_armies_unit_head_$slot", race.int("id"))
                set("mobilising_armies_unit_cross_$slot", 0)
            }
            set("mobilising_armies_camera_zoom", Tables.int("mobilising_armies_battle.camera_zoom.amount"))
            // The chat box would open with the last line of the battle before
            set("mobilising_armies_chat_line", "")
            sendVariable("mobilising_armies_chat_line")
            val rules = scenarios[scenario]
            // Loading card: the scenario's name and "You're the Red team"
            if (rules?.card != false) {
                open("mobilising_armies_${scenario}_scenario")
                interfaces.sendText("mobilising_armies_${scenario}_scenario", "team", "You're the ${colour.replaceFirstChar { it.uppercase() }} team")
            }
            delay(1)
            if (get("mobilising_armies_game", -1) != game.index) {
                return
            }
            // The tabs take the place of the task list, stats, quests, inventory and worn equipment, whose icons change to match
            set("camera_tab", true)
            // The arrow keys slide the view through the camera buttons' key bindings and turn it only with Ctrl held
            // (interface 37's key bindings); this stops the gameframe turning it on the plain keys as well (seen in the client)
            set("camera_control_mode", true)
            set("stat_tab", "squad_commands")
            set("quest_tab", "special_units")
            set("inventory_tab", "my_squads")
            set("equipment_tab", "forfeit")
            for (tab in tabs.take(rules?.tabs(this) ?: tabs.size)) {
                open(tab)
            }
            // The chat box is replaced for the battle: it starts with "Welcome to Mobilising Armies." (clientscript 2623)
            open("mobilising_armies_chat")
            interfaces.sendVisibility("mobilising_armies_side_forfeit", "confirm_layer", false)
            for (squad in squads) {
                val race = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")
                interfaces.sendText("mobilising_armies_side_units", "race_${squad["mobilising_armies_slot", 1]}", Rows.get("mobilising_armies_races.$race").string("name"))
            }
            SpecialUnits.refresh(this)
            delay(CARD_TICKS)
            if (get("mobilising_armies_game", -1) != game.index) {
                return
            }
            close("mobilising_armies_${scenario}_scenario")
            open("mobilising_armies_status_overlay")
            hud(game)
            set("mobilising_armies_camera_reset", true)
            set("mobilising_armies_camera_moved", 1)
            tab(Tab.Stats)
            // The client turns to another tab by itself when a battle's tabs close
            sendVariable("tab")
            // Squad Commands opens with placeholder text and pictures, which it only gives up once it has loaded
            Squads.clearCommands(this)
            // Siege and Rescue have two commands of their own, Hoard one and Conflict none (clientscript 2626, footage)
            interfaces.sendVisibility("mobilising_armies_side_command", "button4", scenario != "conflict")
            interfaces.sendVisibility("mobilising_armies_side_command", "button5", scenario == "siege" || scenario == "rescue")
            for (icon in icons[scenario] ?: emptyList()) {
                interfaces.sendVisibility("mobilising_armies_side_command", icon, true)
            }
            val squad = selected()
            if (squad != null) {
                showCommands(squad)
            }
            rules?.started(this, game)
        }

        /**
         * The battle overlay: "Players: 2", "Time remaining: 29 mins", "Your squads: 10 / 10", "Team: Red" and the scenario's own rows
         */
        private fun Player.hud(game: NPC) {
            val id = "mobilising_armies_status_overlay"
            val colour: String = get("mobilising_armies_team", "none")
            interfaces.sendText(id, "remaining_players", playing(game).size.toString())
            interfaces.sendText(id, "remaining_time", "${((gameTicks() - game["mobilising_armies_ticks", 0] - 1) / TICKS_PER_MINUTE).coerceAtLeast(0)} mins")
            interfaces.sendText(id, "remaining_squads", "${Squads.squads(game, colour).size} / $SQUADS")
            interfaces.sendText(id, "team", colour.replaceFirstChar { it.uppercase() })
            scenarios[game["mobilising_armies_scenario", ""]]?.hud(this, game)
        }

        /**
         * Takes the player out of the battle and gives them back their own view, tabs and chat box
         */
        internal fun Player.leave(tile: Tile) {
            val scenario: String = get("mobilising_armies_scenario", "conflict")
            game()?.clear("mobilising_armies_commander_${get("mobilising_armies_team", "none")}")
            queue.clear("mobilising_armies_start")
            close("mobilising_armies_${scenario}_scenario")
            close("mobilising_armies_status_overlay")
            close("mobilising_armies_chat")
            // The client keeps these and the Squad Commands tab writes "Idle", "Light" or "Heavy" from them as it loads
            // and whenever one arrives (clientscripts 2626, 2628 and 2638): values the scripts have no words for
            for (variable in listOf("command_head", "command_weight", "command_status", "command_mode")) {
                set("mobilising_armies_$variable", -1)
                sendVariable("mobilising_armies_$variable")
            }
            for (tab in tabs) {
                close(tab)
            }
            for (variable in listOf("camera_tab", "camera_control_mode", "stat_tab", "quest_tab", "inventory_tab", "equipment_tab")) {
                clear(variable)
            }
            openTabs()
            for (variable in listOf("game", "team", "scenario", "selected", "orders", "stake", "squads_defeated", "settled", "contract_slots", "contract_types", "scripts", "scripts_next", "chat", "camera_moved", "camera_reset", "camera_yaw", "pans", "pan_from", "pan_tick", "loot", "siege_wheels", "siege_metal_limbs", "siege_logs", "siege_rope", "siege_rocks")) {
                clear("mobilising_armies_$variable")
            }
            clear("remote_interact")
            clearHint(HintType.NPC)
            appearance.hidden = false
            flagAppearance()
            sendScript("mobilising_armies_camera_reset")
            clearCamera()
            // The battle's view from straight above would otherwise stay
            turnCamera(CAMERA_PITCH, 0)
            clearInstance()
            tele(tile)
        }
    }
}
