package content.minigame.conquest

import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.entity.world.music.playTrack
import content.minigame.conquest.ConquestBoard.Companion.attackTroop
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.clearHighlights
import content.minigame.conquest.ConquestBoard.Companion.closeConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.damageTroop
import content.minigame.conquest.ConquestBoard.Companion.highlight
import content.minigame.conquest.ConquestBoard.Companion.highlightMoves
import content.minigame.conquest.ConquestBoard.Companion.inRange
import content.minigame.conquest.ConquestBoard.Companion.movementTiles
import content.minigame.conquest.ConquestBoard.Companion.openConquestCamera
import content.minigame.conquest.ConquestBoard.Companion.openConquestInterfaces
import content.minigame.conquest.ConquestBoard.Companion.selectTroop
import content.minigame.conquest.ConquestBoard.Companion.selectedTroop
import content.minigame.conquest.ConquestBoard.Companion.showTroopDetails
import content.minigame.conquest.ConquestBoard.Companion.spawnTroop
import content.minigame.conquest.ConquestBoard.Companion.startTurn
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.minigame.conquest.ConquestRecruitment.Companion.ensureSquad
import content.quest.clearInstance
import content.quest.setInstanceLogout
import content.quest.smallInstance
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInterfaceSettings
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.network.login.protocol.encode.npcDialogueHead
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * Captain Ethar's scripted Conquest tutorial.
 * Progress is the "conquest_tutorial" stage; each stage shows a chat or instruction box (see conquest_tutorial.tables.toml)
 * and stages without a "next" stage wait for the player to perform the instructed action.
 */
class ConquestTutorial : Script {

    init {
        playerSpawn {
            // Tutorial progress isn't kept between logins
            restoreCommands()
        }

        interfaceOption("Continue", "conquest_tutorial_*:continue") {
            val stage: String = get("conquest_tutorial") ?: return@interfaceOption
            val next = Rows.get("conquest_tutorial.$stage").stringOrNull("next")
            when {
                next != null -> step(next)
                stage == "dismissed" -> {
                    set("conquest_tutorial_complete", true)
                    exitTutorial()
                }
            }
        }

        npcApproach("Select", "conq_*_dark") { (target) ->
            select(target)
        }

        npcApproach("Details", "conq_*") { (target) ->
            details(target)
        }

        npcApproach("Attack", "conq_*_light") { (target) ->
            attack(target)
        }

        onNPCApproach("conquest_commands:command_*", "conq_*_dark_friendly") { (target, id) ->
            command(id, target)
        }

        interfaceOption("End Phase", "conquest_turn_options:end_phase") {
            if (!contains("conquest_tutorial")) {
                return@interfaceOption
            }
            wrong("You do not need to end the current phase yet.<br>Follow the instructions onscreen to proceed with the tutorial.")
        }

        interfaceOption("End Turn", "conquest_turn_options:end_turn") {
            endTurn()
        }

        interfaceOption("Resign", "conquest_diplomacy:resign") {
            if (!contains("conquest_tutorial")) {
                return@interfaceOption
            }
            exitTutorial()
        }
    }

    companion object {
        private val arena = Region(10637)
        private val lobby = Tile(2630, 9051)

        suspend fun Player.startConquestTutorial() {
            smallInstance(arena, levels = 2)
            setInstanceLogout(lobby)
            delay(1)
            tele(boardTile(2668, 9051))
            // Hides the player from everyone including themselves, except staff (rights >= 2) who always see players
            appearance.hidden = true
            flagAppearance()
            playTrack("conflict_avoidant")
            set("conquest_in_tutorial", true)
            set("conquest_camera_limits", 0)
            // The commands panel only reads its slots when opened (cs2 427)
            setupCommands()
            openConquestInterfaces("dark")
            interfaces.sendText("conquest_diplomacy", "resign", "Exit Tutorial")
            interfaces.sendText("conquest_diplomacy", "resign_info", "You can exit the tutorial at any time.")
            interfaces.sendVisibility("conquest_diplomacy", "truce_layer", false)
            interfaces.sendVisibility("conquest_diplomacy", "truce_info", false)
            interfaces.sendVisibility("conquest_diplomacy", "ignore_truce", false)
            for (index in 1..4) {
                val component = InterfaceDefinitions.getComponent("conquest_commands", "command_$index") ?: continue
                // Allow targeting npcs, guessed
                sendInterfaceSettings(component.id, -1, -1, 0x1000)
            }
            spawnTroops()
            startTurn("dark")
            step("welcome")
            // The camera centres on the player's position as the client knows it, so wait for the teleport to arrive
            delay(1)
            openConquestCamera(boardTile(2668, 9045))
            // The panel can open before the client has settled after the teleport, reopen it so it reads the slots again
            close("conquest_commands")
            open("conquest_commands")
            for (index in 1..4) {
                val component = InterfaceDefinitions.getComponent("conquest_commands", "command_$index") ?: continue
                sendInterfaceSettings(component.id, -1, -1, 0x1000)
            }
        }

        /**
         * A floor click whilst commanding moves the selected troop rather than the player.
         */
        fun Player.conquestTutorialClick(tile: Tile) {
            val stage: String = get("conquest_tutorial") ?: return
            if (get("conquest_busy", false)) {
                return
            }
            val selected = selectedTroop()
            when {
                stage == "move_scout" && selected != null -> {
                    if (tile !in movementTiles(selected)) {
                        // TODO proper message
                        wrong("Your troop can't move there.")
                        return
                    }
                    move(selected, tile, "combat_phase")
                }
                stage == "move_archer" && selected != null -> {
                    val scout = troop("conq_scout_light") ?: return
                    if (tile !in movementTiles(selected) || !inRange(selected, scout, tile)) {
                        wrong("The enemy Scout is not within your troop's attack range.<br>Try selecting a location closer to the enemy troop.")
                        return
                    }
                    move(selected, tile, "good_work")
                }
                before(stage, "move_scout") -> wrong("Moving troops will be covered later in the tutorial.")
                else -> wrong("You do not need to move your troops at the moment.")
            }
        }

        private fun Player.spawnTroops() {
            val dark = listOf("conq_champion_dark", "conq_knight_dark", "conq_mage_dark", "conq_archer_dark", "conq_halberdier_dark", "conq_footman_dark", "conq_scout_dark")
            for ((index, id) in dark.withIndex()) {
                spawnTroop(id, 2662 + index * 2, 9043, "dark")
            }
            val light = listOf("conq_champion_light", "conq_knight_light", "conq_mage_light", "conq_archer_light", "conq_halberdier_light", "conq_footman_light", "conq_scout_light")
            for ((index, id) in light.withIndex()) {
                spawnTroop(id, 2663 + index * 2, 9058, "light")
            }
        }

        private fun Player.setupCommands() {
            // The command slots are the squad's, keep them for after the tutorial
            ensureSquad()
            if (!contains("conquest_saved_commands")) {
                set("conquest_saved_commands", (1..4).joinToString(",") { get("conquest_command_$it", "none") })
            }
            // TODO guessed, only Battle Cry (first slot) is known
            set("conquest_command_1", "battle_cry")
            set("conquest_command_2", "stoicism")
            set("conquest_command_3", "regenerate")
            set("conquest_command_4", "charge")
            set("conquest_command_points", 100)
        }

        private fun Player.restoreCommands() {
            val saved: String = remove("conquest_saved_commands") ?: return
            for ((index, command) in saved.split(",").withIndex()) {
                set("conquest_command_${index + 1}", command)
            }
        }

        private fun Player.troop(id: String): NPC? = troops().firstOrNull { it.id == id }

        private fun Player.wrong(text: String) {
            message(text)
            // TODO sound rs3 conq_wrong_click_01
        }

        private fun before(stage: String, other: String): Boolean {
            val rows = Tables.get("conquest_tutorial").rows()
            return rows.indexOfFirst { it.stringId == "conquest_tutorial.$stage" } < rows.indexOfFirst { it.stringId == "conquest_tutorial.$other" }
        }

        private fun Player.step(stage: String) {
            set("conquest_tutorial", stage)
            val row = Rows.get("conquest_tutorial.$stage")
            if (row.string("type") == "chat") {
                chat(row.string("expression"), row.string("text"))
            } else {
                instruction(row.string("title"), row.string("text"), row.stringOrNull("next") != null)
            }
            enter(stage)
        }

        private fun Player.chat(expression: String, text: String) {
            open("conquest_tutorial_chatbox")
            val lines = get<FontDefinitions>().get("q8_full").splitLines(text, 350)
            val animation = AnimationDefinitions.getOrNull("expression_$expression${lines.size}") ?: AnimationDefinitions.get("expression_$expression")
            val head = InterfaceDefinitions.getComponent("conquest_tutorial_chatbox", "head")
            if (head != null) {
                client?.npcDialogueHead(head.id, NPCDefinitions.get("captain_ethar_pest_control").id)
            }
            interfaces.sendAnimation("conquest_tutorial_chatbox", "head", animation.id)
            interfaces.sendText("conquest_tutorial_chatbox", "title", "Captain Ethar")
            interfaces.sendText("conquest_tutorial_chatbox", "text", lines.joinToString("<br>"))
        }

        private fun Player.instruction(title: String, text: String, continuable: Boolean) {
            open("conquest_tutorial_instructions")
            interfaces.sendText("conquest_tutorial_instructions", "title", title)
            interfaces.sendText("conquest_tutorial_instructions", "text", text)
            interfaces.sendVisibility("conquest_tutorial_instructions", "continue", continuable)
        }

        /**
         * Effects of entering a tutorial [stage]
         */
        private fun Player.enter(stage: String) {
            when (stage) {
                "troop_scout" -> showcase("conq_scout_dark")
                "troop_footman" -> showcase("conq_footman_dark")
                "troop_halberdier" -> showcase("conq_halberdier_dark")
                "troop_archer" -> showcase("conq_archer_dark")
                "troop_mage" -> showcase("conq_mage_dark")
                "troop_knight" -> showcase("conq_knight_dark")
                "troop_champion" -> showcase("conq_champion_dark")
                "details", "select_scout" -> hint("conq_scout_dark")
                "selection" -> tab(Tab.Stats)
                "select_archer", "use_battle_cry", "reselect_archer" -> hint("conq_archer_dark")
                "move_archer", "attack_scout" -> hint("conq_scout_light")
                "skip_attack" -> hint("conq_knight_light")
                "commands_info" -> tab(Tab.Inventory)
                "combat_phase", "good_work" -> {
                    clearHighlights()
                    set("conquest_phase", "combat")
                    val troop = selectedTroop() ?: return
                    showTroopDetails(troop)
                    if (stage == "good_work") {
                        highlight(listOfNotNull(troop("conq_scout_light")?.tile), "red")
                    }
                }
                else -> {}
            }
        }

        /**
         * Show off a troop's attack during Captain Ethar's introduction
         */
        private fun Player.showcase(id: String) {
            val troop = troop(id) ?: return
            set("conquest_action_camera_tile", troop.tile.id)
            troop.anim(Rows.get("conquest_troops.$id").string("attack"))
            // TODO sounds e.g. rs3 conq_scout_slash_01_tut
        }

        private fun Player.hint(id: String) {
            val troop = troop(id) ?: return
            markHint(troop)
        }

        private fun Player.select(troop: NPC) {
            val stage: String = get("conquest_tutorial") ?: return
            if (get("conquest_busy", false)) {
                return
            }
            val required = when (stage) {
                "select_scout" -> "conq_scout_dark"
                "select_archer", "reselect_archer" -> "conq_archer_dark"
                else -> null
            }
            when {
                stage == "use_battle_cry" -> wrong("You do not need to select a troop at the moment.")
                required == null && before(stage, "select_scout") -> wrong("Selecting troops will be covered later on in the tutorial.")
                required == null -> wrong("You can only select a troop during the Selection phase.")
                // TODO proper message
                troop.id != required && required == "conq_scout_dark" -> wrong("Try selecting your Scout for now.")
                troop.id != required -> wrong("Try selecting your Archer for now.")
                else -> {
                    clearHint(HintType.NPC)
                    selectTroop(troop)
                    highlightMoves(troop)
                    step(
                        when (stage) {
                            "select_scout" -> "movement_phase"
                            "select_archer" -> "archer_out_of_range"
                            else -> "skip_movement"
                        },
                    )
                }
            }
        }

        private fun Player.details(troop: NPC) {
            val stage: String = get("conquest_tutorial") ?: return
            when {
                stage == "select_scout" -> wrong("You don't need to view another troop's details at the moment.")
                stage == "details" && troop.id == "conq_scout_dark" -> {
                    clearHint(HintType.NPC)
                    showTroopDetails(troop)
                    step("details_info")
                }
                else -> showTroopDetails(troop)
            }
        }

        private fun Player.attack(target: NPC) {
            val stage: String = get("conquest_tutorial") ?: return
            if (get("conquest_busy", false)) {
                return
            }
            val archer = troop("conq_archer_dark") ?: return
            when (stage) {
                "attack_scout" if target.id == "conq_scout_light" -> fire(archer, target, "officer")
                "skip_attack" if target.id == "conq_knight_light" -> fire(archer, target, "broken_advance")
                // TODO proper message
                else -> wrong("You do not need to attack at the moment.")
            }
        }

        private fun Player.fire(troop: NPC, target: NPC, next: String) {
            clearHint(HintType.NPC)
            clearHighlights()
            set("conquest_phase", "rally")
            val ticks = troop.attackTroop(target)
            target.queue("conquest_tutorial_hit", ticks) {
                damageTroop(troop)
            }
            step(next)
        }

        private fun Player.command(id: String, target: NPC) {
            val stage: String = get("conquest_tutorial") ?: return
            when {
                // TODO proper message
                stage != "use_battle_cry" -> wrong("You do not need to use a Command at the moment.")
                id != "conquest_commands:command_1" -> wrong("You do not need to use this Command during the tutorial.")
                // TODO proper message
                target.id != "conq_archer_dark" -> wrong("Try using Battle Cry on your Archer.")
                else -> {
                    clearHint(HintType.NPC)
                    battleCry(target)
                    step("sterling")
                }
            }
        }

        private fun Player.battleCry(troop: NPC) {
            dec("conquest_command_points", 75)
            set("conquest_cooldown_battle_cry", 5)
            troop["conquest_damage"] = troop["conquest_damage", 0] + 200
            troop["conquest_health"] = troop["conquest_health", 0] + 200
            troop["conquest_battle_cry"] = true
            message("You use Battle Cry on your Archer.")
            troop.anim("conquest_archer_power_up")
            troop.gfx("conquest_power_up")
            // TODO sound rs3 conq_powerup_battlecry_01, rs3 repeats the aura gfx every few ticks
            troop.queue("conquest_battle_cry", 2) {
                gfx("conquest_battle_cry")
            }
        }

        private fun Player.move(troop: NPC, tile: Tile, next: String) {
            set("conquest_busy", true)
            clearHighlights()
            set("conquest_phase", "combat")
            val distance = troop.tile.distanceTo(tile)
            troop["conquest_movement"] = 0
            // TODO guessed, rs3 scouts run whilst archers walk
            troop.running = Rows.get("conquest_troops.${troop.id}").int("movement") > 4
            troop.walkTo(tile, noCollision = true, forceWalk = !troop.running)
            val ticks = if (troop.running) (distance + 1) / 2 else distance
            queue("conquest_tutorial_move", ticks + 1) {
                if (!contains("conquest_tutorial")) {
                    return@queue
                }
                clear("conquest_busy")
                step(next)
            }
        }

        private fun Player.endTurn() {
            val stage: String = get("conquest_tutorial") ?: return
            when (stage) {
                "end_turn" -> {
                    val scout = troop("conq_scout_light") ?: return
                    passTurn()
                    step("opponent_turn")
                    opponentScout(scout)
                }
                "end_turn_again" -> {
                    val knight = troop("conq_knight_light") ?: return
                    passTurn()
                    step("opponent_commands")
                    opponentKnight(knight)
                }
                else -> wrong("You do not need to end your turn yet.<br>Follow the instructions onscreen to proceed with the tutorial.")
            }
        }

        private fun Player.passTurn() {
            clear("conquest_selected")
            clearHighlights()
            set("conquest_busy", true)
            startTurn("light")
        }

        /**
         * The opponent advances their Scout towards the player's troops
         */
        private fun Player.opponentScout(scout: NPC) {
            val destination = boardTile(2668, 9052)
            scout.queue("conquest_tutorial_turn", 3) {
                this@opponentScout.opponentPhase("movement")
                gfx("conquest_selected")
                running = true
                walkTo(destination, noCollision = true)
                delay(3, cancellable = true)
                this@opponentScout.opponentPhase("combat")
                delay(3, cancellable = true)
                this@opponentScout.opponentPhase("rally")
                delay(3, cancellable = true)
                this@opponentScout.yourTurn("closing_in")
            }
        }

        /**
         * The opponent uses the Charge Command to rush their Knight forward
         */
        private fun Player.opponentKnight(knight: NPC) {
            val destination = boardTile(2668, 9052)
            knight.queue("conquest_tutorial_turn", 3) {
                this@opponentKnight.opponentPhase("movement")
                anim("conquest_knight_power_up")
                gfx("conquest_power_up")
                // TODO sound rs3 conq_powerup_charge_01
                this["conquest_movement"] = this["conquest_movement", 0] * 2
                delay(2, cancellable = true)
                gfx("conquest_selected")
                walkTo(destination, noCollision = true)
                delay(4, cancellable = true)
                this@opponentKnight.opponentPhase("combat")
                delay(3, cancellable = true)
                this@opponentKnight.opponentPhase("rally")
                delay(3, cancellable = true)
                this@opponentKnight.yourTurn("commands_used")
            }
        }

        private fun Player.opponentPhase(phase: String) {
            if (!contains("conquest_tutorial")) {
                return
            }
            set("conquest_phase", phase)
        }

        private fun Player.yourTurn(stage: String) {
            if (!contains("conquest_tutorial")) {
                return
            }
            clear("conquest_busy")
            startTurn("dark")
            step(stage)
        }

        private fun Player.exitTutorial() {
            clear("conquest_tutorial")
            clear("conquest_selected")
            clear("conquest_details")
            clear("conquest_busy")
            clearHint(HintType.NPC)
            clear("conquest_in_tutorial")
            clear("conquest_camera_tile")
            clear("conquest_action_camera_tile")
            clear("conquest_action_camera_pitch")
            clear("conquest_action_camera_yaw")
            clear("conquest_camera_limits")
            clear("conquest_phase")
            clear("conquest_current_team")
            clear("conquest_team")
            clear("conquest_cooldown_battle_cry")
            restoreCommands()
            clear("conquest_command_points")
            closeConquestInterfaces()
            appearance.hidden = false
            flagAppearance()
            clearCamera()
            clearInstance()
            tele(lobby)
        }
    }
}
