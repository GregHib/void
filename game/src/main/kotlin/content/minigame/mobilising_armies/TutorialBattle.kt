package content.minigame.mobilising_armies

import content.entity.player.dialogue.sendChat
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.entity.world.music.playTrack
import content.entity.world.music.unlockTrack
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.join
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.leave
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.encode.HintArrow
import world.gregs.voidps.network.login.protocol.encode.npcDialogueHead
import world.gregs.voidps.type.Delta
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * Junior Cadet Mal's battle, the first part of his tutorial: three light red squads against three light blue squads of
 * mercenaries. The player is walked through the camera, moving, exploring, attacking and special units one step at a
 * time, each with his line in the chat box and instructions in the corner of the screen, and the Squad Commands and
 * Special Units tabs appear when their step is reached (footage, July 2009).
 * The step is the player's tutorial progress, see the mobilising_armies_tutorial_battle table. Nothing is won or lost.
 */
internal object TutorialBattle : Scenario {

    override val card: Boolean
        get() = false

    override fun tabs(player: Player): Int = step(player)?.int("tabs") ?: 1

    /**
     * Puts [player] in command of the red squads at the step their tutorial progress is on
     */
    fun start(player: Player): NPC {
        val region = island()
        val instance = Instances.small()
        get<DynamicZones>().copy(region, instance, levels = 1)
        val offset = instance.offset(region)
        val game = NPCs.add("mobilising_armies_game_controller", instance.tile)
        game["mobilising_armies_scenario"] = "tutorial"
        game["mobilising_armies_teams"] = listOf("red", "blue")
        game["mobilising_armies_status_red"] = "playing"
        game["mobilising_armies_status_blue"] = "playing"
        game["mobilising_armies_commander_red"] = player.accountName
        val squads = deploy(game, offset, "red")
        deploy(game, offset, "blue")
        // With the battle already settled leaving it costs nothing and its end pays nothing
        player["mobilising_armies_settled"] = true
        // His gliders take the place of the player's own for the battle
        player["mobilising_armies_tutorial_gliders"] = player["mobilising_armies_glider", 0]
        player["mobilising_armies_tutorial_lent"] = true
        player["mobilising_armies_glider"] = 0
        player.join(game, instance, offset, "red", squads)
        // The overlay's rows are Conflict's
        player["mobilising_armies_scenario"] = "conflict"
        game.softTimers.start("mobilising_armies_game")
        return game
    }

    override fun started(player: Player, game: NPC) {
        // "First, we need to find your squads"
        player.tele(Tile(Tables.int("mobilising_armies_tutorial.camera_x.amount"), Tables.int("mobilising_armies_tutorial.camera_y.amount")).add(offset(game)))
        player["mobilising_armies_camera_moved"] = 2
        player.tab(Tab.TaskSystem)
        val unlocked = player.unlockTrack("mobilising_armies")
        player.playTrack("mobilising_armies")
        show(player, game, chat = !unlocked)
        if (!unlocked) {
            return
        }
        player.message("<red>You have unlocked a new music track: Mobilising Armies.")
        player.queue("mobilising_armies_tutorial_music") {
            statement("<red>You have unlocked a new music track: Mobilising Armies.")
            if (game() == game) {
                show(this, game)
            }
        }
    }

    override fun order(player: Player, game: NPC, order: String): Boolean {
        val step = player["mobilising_armies_tutorial", 0]
        when (order) {
            "select" -> if (step == CAMERA) {
                advance(player, game, MOVE)
            }
            "move" -> when {
                step < MOVE -> return false
                step == MOVE -> advance(player, game, EXPLORE)
            }
            "explore" -> when {
                step < EXPLORE -> return false
                step == EXPLORE && !game.contains("mobilising_armies_mercenaries") -> game["mobilising_armies_mercenaries"] = game["mobilising_armies_ticks", 0] + Tables.int("mobilising_armies_tutorial.mercenaries_ticks.amount")
            }
            "attack" -> when {
                step < ATTACK -> {
                    player.battleMessage("Game: You can't attack yet - that'll be covered shortly.")
                    return false
                }
                step == ATTACK -> advance(player, game, SPECIAL)
                step == SPECIAL -> {
                    player.battleMessage("Game: You should be using a special unit before you order any more attacks.")
                    return false
                }
            }
            "glider" -> if (step == SPECIAL) {
                advance(player, game, FINISH)
                // Five are left once this one has flown
                player.inc("mobilising_armies_glider")
            }
        }
        return true
    }

    override fun tick(game: NPC, ticks: Int) {
        if (ticks != game["mobilising_armies_mercenaries", -1]) {
            return
        }
        val player = MobilisingArmiesGame.commander(game, "red") ?: return
        player.battleMessage("<col=0000ff>Mercenaries: Prepare for annihilation!")
        advance(player, game, ATTACK)
    }

    /**
     * The mercenaries have no commander: once the player has been told about attacking, each idle squad goes for the
     * nearest of the player's
     */
    private fun mercenaries(game: NPC) {
        val enemies = Squads.squads(game, "red")
        for (squad in Squads.squads(game, "blue")) {
            if (squad["mobilising_armies_order", "idle"] != "idle" || SpecialUnits.distracted(squad)) {
                continue
            }
            Squads.attack(squad, enemies.minByOrNull { it.tile.distanceTo(squad.tile) } ?: return)
        }
    }

    override fun round(game: NPC) {
        val player = MobilisingArmiesGame.commander(game, "red") ?: return
        if (player["mobilising_armies_tutorial", 0] >= ATTACK) {
            mercenaries(game)
        }
        when {
            Squads.squads(game, "blue").isEmpty() -> {
                player["mobilising_armies_tutorial"] = VICTORY
                player["mobilising_armies_tutorial_won"] = true
                // The battle stays on screen for a moment like any other; an open chat box would hold the queue up
                player.close("dialogue_mobilising_armies1")
                player.queue("mobilising_armies_tutorial_end", END_TICKS) {
                    exit(this)
                }
            }
            // TODO estimate: what losing every squad did is unknown, here fresh ones arrive
            Squads.squads(game, "red").isEmpty() -> deploy(game, offset(game), "red")
            // TODO estimate: a player still here when the clock runs out is sent back to Junior Cadet Mal to start the step again
            game["mobilising_armies_ticks", 0] >= Settings["mobilisingArmies.gameMinutes", 30] * TICKS_PER_MINUTE - Tables.int("mobilising_armies_battle.round_ticks.amount") -> exit(player)
        }
    }

    override fun hud(player: Player, game: NPC) {
        Conflict.hud(player, game)
        // Footage, July 2009: still "30 mins" most of a minute in, where other battles start at 29
        // TODO estimate: that it never counts down
        player.interfaces.sendText("mobilising_armies_status_overlay", "remaining_time", "${Settings["mobilisingArmies.gameMinutes", 30]} mins")
    }

    /**
     * Takes [player] out of the battle and back to Junior Cadet Mal, their own gliders returned
     */
    fun exit(player: Player) {
        player.close("dialogue_mobilising_armies1")
        player.interfaces.sendVisibility("mobilising_armies_status_overlay", "tutorial_layer", false)
        player.interfaces.sendVisibility("mobilising_armies_status_overlay", "terrain_images", false)
        returnGliders(player)
        player.leave(GATE)
    }

    /**
     * Gives [player] back the gliders they owned before the battle, if they are still using Junior Cadet Mal's
     */
    fun returnGliders(player: Player) {
        if (player.remove<Boolean>("mobilising_armies_tutorial_lent") == true) {
            player["mobilising_armies_glider"] = player.remove<Int>("mobilising_armies_tutorial_gliders") ?: 0
        }
    }

    private fun step(player: Player): RowDefinition? {
        val step = player["mobilising_armies_tutorial", 0]
        return Tables.get("mobilising_armies_tutorial_battle").rows().firstOrNull { it.int("step") == step }
    }

    private fun advance(player: Player, game: NPC, step: Int) {
        player["mobilising_armies_tutorial"] = step
        show(player, game)
    }

    /**
     * Shows the step [player] is on: the tabs it adds, its gliders, the instructions, the arrow over the squad it is
     * about and, with [chat], Junior Cadet Mal's line
     */
    private fun show(player: Player, game: NPC, chat: Boolean = true) {
        val row = step(player) ?: return
        val tabs = MobilisingArmiesGame.tabs.take(row.int("tabs"))
        for (tab in tabs) {
            if (player.interfaces.contains(tab)) {
                continue
            }
            player.open(tab)
            // The new tab opens (footage)
            player.tab(if (tab == "mobilising_armies_side_special") Tab.QuestJournals else Tab.Stats)
        }
        if ("mobilising_armies_side_command" in tabs) {
            // Conflict has no commands of its own
            player.interfaces.sendVisibility("mobilising_armies_side_command", "button4", false)
            player.interfaces.sendVisibility("mobilising_armies_side_command", "button5", false)
        }
        player["mobilising_armies_glider"] = row.int("gliders")
        SpecialUnits.refresh(player)
        val overlay = "mobilising_armies_status_overlay"
        player.interfaces.sendVisibility(overlay, "tutorial_layer", true)
        player.interfaces.sendText(overlay, "tutorial_text", "Instructions:<br>${row.string("instructions")}")
        // The four kinds of special terrain are pictured under the attack step's text
        player.interfaces.sendVisibility(overlay, "terrain_images", row.int("step") == ATTACK)
        val marked = when (row.int("step")) {
            CAMERA -> Squads.squads(game, "red").firstOrNull()
            ATTACK, SPECIAL -> Squads.squads(game, "blue").minByOrNull { it.tile.distanceTo(player.tile) }
            else -> null
        }
        if (marked != null) {
            player.markHint(marked, HintArrow.RED)
        }
        if (chat) {
            say(player, row.string("mal"))
        }
    }

    /**
     * Junior Cadet Mal's line stays in the chat box, with nothing to click, until the next takes its place
     */
    private fun say(player: Player, text: String) {
        val id = "dialogue_mobilising_armies1"
        if (!player.interfaces.contains(id) && !player.open(id)) {
            return
        }
        val head = InterfaceDefinitions.getComponent(id, "head") ?: return
        player.client?.npcDialogueHead(head.id, NPCDefinitions.get("junior_cadet_mal_talk").id)
        val lines = get<FontDefinitions>().get("q8_full").splitLines(text, LINE_WIDTH).take(LINES)
        // Fewer than four lines start on the second (footage)
        val padded = if (lines.size < LINES) listOf("") + lines else lines
        player.interfaces.sendChat(id, "head", "neutral", "Junior Cadet Mal", padded + List(LINES - padded.size) { "" })
    }

    private fun deploy(game: NPC, offset: Delta, colour: String): List<NPC> {
        var slot = 0
        return Tables.get("mobilising_armies_tutorial_squads").rows().filter { it.string("team") == colour }.map {
            Squads.spawn(game, colour, ++slot, it.string("type"), it.tile("tile").add(offset), if (colour == "red") Direction.NORTH else Direction.EAST, "_tutorial")
        }
    }

    private fun island() = Region(Rows.get("mobilising_armies_scenarios.conflict").int("region"))

    /**
     * From the island to the battle's copy of it, the controller stands in the copy's corner
     */
    private fun offset(game: NPC): Delta = game.tile.delta(island().tile)

    // Beside Junior Cadet Mal at the camp gate
    private val GATE = Tile(2413, 2845)

    // Tutorial progress (varbit 6348) of each step of the battle and of having won it
    const val CAMERA = 2
    const val MOVE = 4
    const val EXPLORE = 6
    const val ATTACK = 8
    const val SPECIAL = 10
    const val FINISH = 12
    const val VICTORY = 14
    private const val END_TICKS = 3
    private const val TICKS_PER_MINUTE = 100
    private const val LINES = 4

    // Lines break where the usual npc chat box breaks them (footage)
    private const val LINE_WIDTH = 380
}
