package content.minigame.mobilising_armies

import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.laterScript
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.instruction
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.network.login.protocol.encode.HintArrow
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The squads of a battle and the orders their commanders give them.
 * A squad is a two-by-two npc of its team's colour which every player sees as selectable when it's their own and
 * attackable otherwise (varbit 6352). Squads find their way around obstacles (`pathfinds` in their definitions) and walk
 * through each other. Its "mobilising_armies_*" variables hold its state: the battle (game), team, slot
 * 1-10 of its contract, type (row of mobilising_armies_squads), life_points, order, mode and target.
 */
class Squads : Script {

    init {
        npcTimerStart("mobilising_armies_squad_death") { Tables.int("mobilising_armies_battle.death_ticks.amount") }

        npcTimerTick("mobilising_armies_squad_death") {
            NPCs.remove(this)
            Timer.CANCEL
        }

        npcOperate("Select", OWN) { (target) ->
            select(target)
        }

        npcOperate("Attack-Squad", ENEMY) { (target) ->
            orderAttack(target)
        }

        onNPCOperate("mobilising_armies_side_command:button1", "$OWN,$ENEMY") { (target) ->
            orderAttack(target)
        }

        onNPCOperate("mobilising_armies_side_special:glider", "$OWN,$ENEMY") { (target) ->
            SpecialUnits.glider(this, target)
        }

        instruction<InteractInterfaceTile> { player ->
            val definition = InterfaceDefinitions.get(interfaceId)
            val component = definition.components?.get(componentId)?.stringId ?: return@instruction
            if (!player.interfaces.contains(definition.stringId)) {
                return@instruction
            }
            player.tileCommand(definition.stringId, component, player.tile.copy(x = x, y = y))
        }

        for (command in listOf("button4", "button5")) {
            onObjectOperate("mobilising_armies_side_command:$command", "mobilising_armies_*") { interact ->
                scenarioCommand(interact.target, command)
            }
        }

        for (option in listOf("Attack", "Collect", "Rescue", "Steal")) {
            objectOperate(option, "mobilising_armies_*") { interact ->
                scenarioCommand(interact.target, option)
            }
        }

        interfaceOption("Explore", "mobilising_armies_side_command:button3") {
            orderExplore()
        }

        interfaceOption("Go to", "mobilising_armies_side_command:unit_race") {
            goTo(selected() ?: squad() ?: return@interfaceOption)
        }

        interfaceOption("Go to Squad", "mobilising_armies_side_camera:goto_text") {
            goTo(selected() ?: squad() ?: return@interfaceOption)
        }

        interfaceOption("Go to Squad", "mobilising_armies_status_overlay:goto_text") {
            goTo(selected() ?: squad() ?: return@interfaceOption)
        }

        for (slot in 1..10) {
            interfaceOption("Go to and activate", "mobilising_armies_side_units:unit$slot") {
                val squad = own(slot) ?: return@interfaceOption
                select(squad)
                goTo(squad)
            }

            interfaceOption("Activate", "mobilising_armies_side_units:unit${slot}_hand") {
                select(own(slot) ?: return@interfaceOption)
            }
        }

        interfaceOption("View next squad", "mobilising_armies_side_units:next_unit") {
            val game = game() ?: return@interfaceOption
            val squads = squads(game, get("mobilising_armies_team", "none")).sortedBy { it["mobilising_armies_slot", 0] }
            val current = selected()?.get("mobilising_armies_slot", 0) ?: 0
            val next = squads.firstOrNull { it["mobilising_armies_slot", 0] > current } ?: squads.firstOrNull() ?: return@interfaceOption
            select(next)
            goTo(next)
        }
    }

    private fun Player.own(slot: Int): NPC? {
        val game = game() ?: return null
        return squads(game, get("mobilising_armies_team", "none")).firstOrNull { it["mobilising_armies_slot", 0] == slot }
    }

    private fun Player.select(squad: NPC) {
        if (game() == null || squad["mobilising_armies_team", ""] != get("mobilising_armies_team", "none") || squad["mobilising_armies_life_points", 0] <= 0) {
            return
        }
        if (rules()?.order(this, game() ?: return, "select") == false) {
            return
        }
        set("mobilising_armies_selected", squad.index)
        // An arrow in the team's colour marks the selected squad in the viewport and on the minimap
        markHint(squad, arrows[get("mobilising_armies_team", "none")] ?: HintArrow.FILLED)
        showCommands(squad)
    }

    private fun Player.orderAttack(target: NPC) {
        val game = game() ?: return
        val squad = selected()
        when {
            game["mobilising_armies_over", false] -> return
            squad == null -> battleMessage("Game: You must select one of your squads first.")
            target["mobilising_armies_team", ""] == get("mobilising_armies_team", "none") -> battleMessage("Game: You can't target your own squads.") // TODO proper message: 2012 wording, 2009 said "units"
            target["mobilising_armies_life_points", 0] <= 0 -> return
            SpecialUnits.distracted(squad) -> battleMessage(DISTRACTED)
            rules()?.order(this, game, "attack") == false -> return
            else -> {
                inc("mobilising_armies_orders")
                attack(squad, target)
                squad.say(Tables.stringList("mobilising_armies_shouts.attack.lines").random(random))
            }
        }
    }

    /**
     * Exploring isn't an order that counts towards gaining rank
     */
    private fun Player.orderExplore() {
        val game = game() ?: return
        val squad = selected()
        when {
            game["mobilising_armies_over", false] -> return
            squad == null -> battleMessage("Game: You must select one of your squads first.")
            SpecialUnits.distracted(squad) -> battleMessage(DISTRACTED)
            rules()?.order(this, game, "explore") == false -> return
            else -> {
                Exploring.start(game, squad)
                squad.say(Tables.stringList("mobilising_armies_shouts.explore.lines").random(random))
            }
        }
    }

    /**
     * An interface button used on the ground. Special units are placed the same way.
     */
    private fun Player.tileCommand(id: String, component: String, tile: Tile) {
        if (id == "mobilising_armies_side_command" && component == "button2") {
            orderMove(tile, warn = true)
        } else if (id == "mobilising_armies_side_special") {
            SpecialUnits.place(this, component, tile)
        }
    }

    private fun Player.scenarioCommand(target: GameObject, command: String) {
        val game = game() ?: return
        if (game["mobilising_armies_over", false]) {
            return
        }
        val squad = selected()
        if (squad == null) {
            battleMessage("Game: You must select one of your squads first.")
            return
        }
        if (SpecialUnits.distracted(squad)) {
            battleMessage(DISTRACTED)
            return
        }
        val scenario = MobilisingArmiesGame.scenarios[game["mobilising_armies_scenario", ""]] ?: return
        if (scenario.command(this, squad, target, command)) {
            inc("mobilising_armies_orders")
        }
    }

    /**
     * The first of the player's squads, where "Go to squad" leads before one has been selected
     */
    private fun Player.squad(): NPC? = squads(game() ?: return null, get("mobilising_armies_team", "none")).minByOrNull { it["mobilising_armies_slot", 0] }

    private fun Player.goTo(squad: NPC) {
        tele(squad.tile)
        // The camera centres on where the client believes the player is, so it follows a tick behind the teleport
        set("mobilising_armies_camera_moved", 2)
    }

    companion object {
        // The tutorial's squads are npcs of their own, always red for the player and blue for the mercenaries
        private const val OWN = "*_squad_light_*_own,*_squad_heavy_*_own,*_squad_light_red_tutorial"
        private const val ENEMY = "*_squad_light_*_enemy,*_squad_heavy_*_enemy,*_squad_light_blue_tutorial"
        private const val DISTRACTED = "Game: The squad is distracted - you'll have to wait before sending any commands."
        private val arrows = mapOf("red" to HintArrow.RED, "green" to HintArrow.GREEN, "blue" to HintArrow.BLUE, "yellow" to HintArrow.GOLD)

        private val pictures = listOf("unit_race", "status_graphic", "weight_graphic")

        // The values the Squad Commands tab knows each order by (clientscript 2628)
        private val modes = mapOf("idle" to 0, "retaliate" to 21, "move" to 22, "attack" to 23)

        /**
         * Adds a squad of [type], a row of the mobilising_armies_squads table, to [colour]'s team in the battle [game] controls.
         * [suffix] picks another npc of the same squad, "_tutorial" for the ones of Junior Cadet Mal's battle.
         */
        fun spawn(game: NPC, colour: String, slot: Int, type: String, tile: Tile, facing: Direction, suffix: String = ""): NPC {
            val row = Rows.get("mobilising_armies_squads.$type")
            val squad = NPCs.add("${row.string("race")}_squad_${row.string("class")}_$colour$suffix", tile, facing)
            squad["mobilising_armies_game"] = game.index
            squad["mobilising_armies_team"] = colour
            squad["mobilising_armies_slot"] = slot
            squad["mobilising_armies_type"] = type
            squad["mobilising_armies_life_points"] = row.int("life_points")
            squad["mobilising_armies_order"] = "idle"
            return squad
        }

        /**
         * Every squad still standing in the battle [game] controls
         */
        fun squads(game: NPC): List<NPC> = NPCs.at(game.tile.regionLevel).filter { it["mobilising_armies_game", -1] == game.index && it["mobilising_armies_life_points", 0] > 0 }

        fun squads(game: NPC, colour: String): List<NPC> = squads(game).filter { it["mobilising_armies_team", ""] == colour }

        fun Player.selected(): NPC? {
            val squad = NPCs.indexed(get("mobilising_armies_selected", -1)) ?: return null
            return if (squad["mobilising_armies_life_points", 0] > 0 && squad["mobilising_armies_team", ""] == get("mobilising_armies_team", "none")) squad else null
        }

        /**
         * A click on the ground or minimap whilst commanding moves the selected squad rather than the player
         */
        fun Player.squadClick(tile: Tile) {
            orderMove(tile, warn = false)
        }

        /**
         * "Dwarf squad (heavy) (red)"
         */
        fun name(squad: NPC): String {
            val row = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}")
            return "${Rows.get("mobilising_armies_races.${row.string("race")}").string("name")} squad (${row.string("class")}) (${squad["mobilising_armies_team", ""]})"
        }

        /**
         * Gives [squad] an [order], [mode] is the value the Squad Commands tab knows it by (clientscript 2628)
         */
        fun order(squad: NPC, order: String, mode: Int = modes[order] ?: 0) {
            squad["mobilising_armies_order"] = order
            squad["mobilising_armies_mode"] = mode
            val game = NPCs.indexed(squad["mobilising_armies_game", -1]) ?: return
            val player = MobilisingArmiesGame.commander(game, squad["mobilising_armies_team", ""]) ?: return
            if (player["mobilising_armies_selected", -1] == squad.index) {
                player.showStatus(squad)
            }
        }

        /**
         * Sends [squad] to [tile], which its south-west corner ends up on
         */
        fun move(squad: NPC, tile: Tile) {
            squad.clear("mobilising_armies_target")
            if (squad.tile == tile) {
                order(squad, "idle")
                return
            }
            order(squad, "move")
            squad.clear("mobilising_armies_cut_off")
            squad.walkTo(tile)
        }

        /**
         * Sends [squad] after [target], striking it every round it is within reach
         */
        fun attack(squad: NPC, target: NPC, retaliate: Boolean = false) {
            squad["mobilising_armies_target"] = target.index
            order(squad, if (retaliate) "retaliate" else "attack")
            if (inReach(squad, target)) {
                halt(squad)
            } else {
                squad.walkTo(target.tile)
            }
        }

        /**
         * Takes [squad]'s orders away, leaving it standing where it is
         */
        fun stop(squad: NPC) {
            squad.clear("mobilising_armies_target")
            halt(squad)
            order(squad, "idle")
        }

        fun target(squad: NPC): NPC? {
            val target = NPCs.indexed(squad["mobilising_armies_target", -1]) ?: return null
            return if (target["mobilising_armies_life_points", 0] > 0 && target["mobilising_armies_game", -1] == squad["mobilising_armies_game", -2]) target else null
        }

        /**
         * Whether [target] is close enough for [squad] to strike: dwarves fight hand to hand, goblins and elves from a distance.
         * Squads standing on top of each other are within reach.
         */
        fun inReach(squad: NPC, target: NPC): Boolean {
            val race = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")
            val gap = (maxOf(kotlin.math.abs(squad.tile.x - target.tile.x), kotlin.math.abs(squad.tile.y - target.tile.y)) - squad.size + 1).coerceAtLeast(0)
            return squad.tile.level == target.tile.level && gap <= Rows.get("mobilising_armies_races.$race").int("range")
        }

        /**
         * Tiles between [squad] and [target], none when they touch or overlap
         */
        fun gap(squad: NPC, target: GameObject): Int {
            val x = maxOf(target.tile.x - (squad.tile.x + squad.size - 1), squad.tile.x - (target.tile.x + target.width - 1)) - 1
            val y = maxOf(target.tile.y - (squad.tile.y + squad.size - 1), squad.tile.y - (target.tile.y + target.height - 1)) - 1
            return maxOf(x, y, 0)
        }

        /**
         * Keeps the squads of the battle [game] controls moving: heavy squads at half pace, attackers after their targets
         */
        fun tick(game: NPC, ticks: Int) {
            val round = Tables.int("mobilising_armies_battle.round_ticks.amount")
            for (squad in squads(game)) {
                val pace = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("ticks_per_tile")
                if (pace > 1 && ticks % pace != 0) {
                    squad.start("movement_delay", 1)
                }
                when (squad["mobilising_armies_order", "idle"]) {
                    // A route ends at the nearest tile a squad can get to, so one that can't reach where it was sent
                    // stops short and waits for orders
                    "move" -> when {
                        squad.mode == EmptyMode -> order(squad, "idle")
                        squad.steps.blocked -> reroute(squad)
                    }
                    "explore" -> Exploring.tick(game, squad, ticks)
                    "attack", "retaliate" -> {
                        val target = target(squad)
                        when {
                            target == null -> {
                                squad.clear("mobilising_armies_target")
                                halt(squad)
                                order(squad, "idle")
                            }
                            inReach(squad, target) -> halt(squad)
                            // A target on the move is followed afresh each round
                            squad.mode == EmptyMode || ticks % round == 0 -> squad.walkTo(target.tile)
                        }
                    }
                }
            }
        }

        /**
         * Refreshes the Squad Commands tab for the squad the player has selected
         */
        fun Player.showCommands(squad: NPC) {
            val row = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}")
            // Hidden pictures aren't redrawn by the variables that follow
            for (component in pictures) {
                interfaces.sendVisibility("mobilising_armies_side_command", component, true)
            }
            interfaces.sendText("mobilising_armies_side_command", "title", name(squad))
            set("mobilising_armies_command_head", Rows.get("mobilising_armies_races.${row.string("race")}").int("id"))
            set("mobilising_armies_command_weight", if (row.string("class") == "heavy") 1 else 0)
            sendVariable("mobilising_armies_command_head")
            sendVariable("mobilising_armies_command_weight")
            laterScript("mobilising_armies_command_head")
            laterScript("mobilising_armies_command_weight")
            showStatus(squad)
        }

        /**
         * Empties the Squad Commands tab: no squad is selected, or the one it showed is gone. The tab opens with
         * placeholder text, a race's head and the pictures for a heavy, idle squad.
         * TODO estimate: no footage shows the tab before a squad is selected, the pictures are hidden until one is
         */
        fun clearCommands(player: Player) {
            // Scripts still on their way would write the squad's class and status back
            for (pending in listOf("mobilising_armies_scripts", "mobilising_armies_scripts_next")) {
                player.get<MutableList<String>>(pending)?.removeAll { it.startsWith("mobilising_armies_command_") }
            }
            for (component in listOf("title", "weight_txt", "unit_status", "command_title", "command_desc")) {
                player.interfaces.sendText("mobilising_armies_side_command", component, "")
            }
            for (component in pictures) {
                player.interfaces.sendVisibility("mobilising_armies_side_command", component, false)
            }
        }

        private fun Player.rules(): Scenario? = MobilisingArmiesGame.scenarios[game()?.get("mobilising_armies_scenario", "") ?: ""]

        private fun Player.showStatus(squad: NPC) {
            val mode = squad["mobilising_armies_mode", 0]
            set("mobilising_armies_command_status", if (mode == 0) 0 else 2)
            set("mobilising_armies_command_mode", mode)
            sendVariable("mobilising_armies_command_status")
            sendVariable("mobilising_armies_command_mode")
            laterScript("mobilising_armies_command_status")
        }

        private fun Player.orderMove(tile: Tile, warn: Boolean) {
            val game = game() ?: return
            if (game["mobilising_armies_over", false]) {
                return
            }
            val squad = selected()
            when {
                squad == null -> if (warn) {
                    battleMessage("Game: You must select one of your squads first.")
                }
                tile.region != game.tile.region -> battleMessage("Game: You can't move a squad to that location.")
                SpecialUnits.distracted(squad) -> battleMessage(DISTRACTED)
                rules()?.order(this, game, "move") == false -> return
                else -> {
                    move(squad, tile)
                    squad.say(Tables.stringList("mobilising_armies_shouts.move.lines").random(random))
                }
            }
        }

        /**
         * Finds another way for a [squad] whose route was cut off after it set out, e.g. by a barricade.
         * One that is cut off again where it stands has nowhere to go.
         */
        private fun reroute(squad: NPC) {
            if (squad["mobilising_armies_cut_off", -1] == squad.tile.id) {
                stop(squad)
                return
            }
            squad["mobilising_armies_cut_off"] = squad.tile.id
            squad.walkTo(squad.steps.destination.copy(level = squad.tile.level))
        }

        private fun halt(squad: NPC) {
            if (squad.mode != EmptyMode) {
                squad.steps.clear()
                squad.mode = EmptyMode
            }
        }
    }
}
