package content.minigame.conquest

import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.entity.proj.shoot
import content.minigame.conquest.ConquestBattle.Companion.conquestBattleClick
import content.minigame.conquest.ConquestTutorial.Companion.conquestTutorialClick
import content.quest.instanceOffset
import content.quest.openTabs
import content.skill.magic.spell.spellBook
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInterfaceSettings
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.flagHits
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.HitSplat
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import kotlin.math.roundToInt

/**
 * Board, troop and side panel mechanics of a Conquest.
 * Troops are npcs whose "conquest_*" variables hold their state for the current battle.
 */
class ConquestBoard : Script {

    init {
        interfaceOption("View-unit", "conquest_troop_details:portrait") {
            val troop = NPCs.indexed(get("conquest_details", -1)) ?: return@interfaceOption
            panCamera(troop.tile)
        }
    }

    companion object {
        /**
         * Squares of the conquest arena in the player's instance
         */
        private fun Player.board(): Rectangle {
            val offset = instanceOffset()
            return Rectangle(2659 + offset.x, 9041 + offset.y, 2678 + offset.x, 9060 + offset.y)
        }

        fun Player.boardTile(x: Int, y: Int): Tile = Tile(x, y).add(instanceOffset())

        fun Player.troops(): List<NPC> = NPCs.at(tile.regionLevel).filter { it.contains("conquest_side") && it["conquest_health", 0] > 0 }

        fun Player.troops(side: String): List<NPC> = troops().filter { it["conquest_side", ""] == side }

        fun opposite(side: String) = if (side == "dark") "light" else "dark"

        /**
         * The other player in this battle, null against the bot or whilst they are logged out
         */
        fun Player.opponent(): Player? {
            val match = conquestMatch ?: return null
            if (match.absent != null || match.stage != ConquestMatch.Stage.Battle) {
                return null
            }
            return match.opponent(this)
        }

        /**
         * Everyone watching this battle
         */
        fun Player.commanders(): List<Player> = listOfNotNull(this, opponent())

        /**
         * Sets a turn variable for both players
         */
        fun Player.setBattle(key: String, value: Any) {
            for (player in commanders()) {
                player[key] = value
            }
        }

        fun Player.clearBattle(key: String) {
            for (player in commanders()) {
                player.clear(key)
            }
        }

        /**
         * Key of a side's battle variable [name], e.g. "command_points" or "cooldown_charge".
         * Each player's own side uses the variables their client displays, a bot's or logged out opponent's are kept alongside them.
         */
        private fun Player.sideKey(side: String, name: String) = if (side == get("conquest_team", "dark") || opponent() != null) "conquest_$name" else "conquest_bot_$name"

        private fun Player.sideHolder(side: String) = if (side == get("conquest_team", "dark")) this else opponent() ?: this

        fun Player.sideInt(side: String, name: String): Int = sideHolder(side)[sideKey(side, name), 0]

        fun Player.sideString(side: String, name: String): String = sideHolder(side)[sideKey(side, name), "none"]

        fun Player.setSide(side: String, name: String, value: Any) {
            sideHolder(side)[sideKey(side, name)] = value
        }

        /**
         * A floor click whilst commanding moves the selected troop rather than the player.
         */
        fun Player.conquestClick(tile: Tile) {
            when {
                contains("conquest_tutorial") -> conquestTutorialClick(tile)
                contains("conquest_battle") -> conquestBattleClick(tile)
            }
        }

        fun Player.spawnTroop(id: String, x: Int, y: Int, side: String): NPC {
            val troop = NPCs.add(id, boardTile(x, y), if (side == "dark") Direction.NORTH else Direction.SOUTH)
            val row = Rows.get("conquest_troops.$id")
            troop["conquest_side"] = side
            troop["conquest_health"] = row.int("health")
            troop["conquest_max_health"] = row.int("health")
            troop["conquest_damage"] = row.int("damage")
            troop["conquest_movement"] = row.int("movement")
            return troop
        }

        /**
         * Swap the side panel tabs for the conquest menus; friends, ignore, clan chat, options, music and notes remain usable.
         */
        fun Player.openConquestInterfaces(side: String) {
            for (tab in listOf("combat_styles", "task_system", "stats", "quest_journals", "inventory", "worn_equipment", "prayer_list", "emotes")) {
                close(tab)
            }
            set("spell_book", spellBook)
            close(spellBook)
            set("conquest_team", side)
            set("stat_tab", "turn_options")
            set("quest_tab", "troop_details")
            set("inventory_tab", "commands")
            set("equipment_tab", "diplomacy")
            open("conquest_turn_options")
            open("conquest_troop_details")
            open("conquest_commands")
            open("conquest_diplomacy")
            interfaces.sendText("conquest_turn_options", "time_left", "Turn Time Left<br>N/A")
            interfaces.sendVisibility("conquest_troop_details", "stats_layer", false)
            interfaces.sendVisibility("conquest_troop_details", "no_troop_layer", true)
        }

        /**
         * The commands panel only reads its slots when opened (cs2 427) and can open before the client has settled after a teleport,
         * reopen it so it reads the slots again
         */
        fun Player.reopenCommands() {
            close("conquest_commands")
            open("conquest_commands")
            for (index in 1..4) {
                val component = InterfaceDefinitions.getComponent("conquest_commands", "command_$index") ?: continue
                // Cast option (Winds of Fate) and targeting npcs, guessed
                sendInterfaceSettings(component.id, -1, -1, CAST or TARGET_NPC)
            }
        }

        /**
         * Detach the camera from the player, the overlay centres it on the player when loaded (cs2 413) and
         * then pans to [focus] looking down over the board (cs2 418), edge scrolling is limited to the board (cs2 412)
         */
        fun Player.openConquestCamera(focus: Tile, yaw: Int = 0) {
            clearCamera()
            // Look down over the board from the player's own edge, cs2 418 only eases towards this angle
            turnCamera(pitch = 383, yaw = yaw)
            open("conquest_scroll_overlay")
            interfaces.sendText("conquest_scroll_overlay", "time_left", "N/A")
            interfaces.sendVisibility("conquest_scroll_overlay", "time_left_layer", true)
            set("conquest_action_camera_pitch", 383)
            set("conquest_action_camera_yaw", yaw)
            // The client's variables start at -1 and it won't pan until it has an angle (cs2 418), so north is sent as well
            sendVariable("conquest_action_camera_yaw")
            // The client only pans when the tile changes, and it may still hold the last Conquest's
            set("conquest_action_camera_tile", -1)
            panCamera(focus)
        }

        /**
         * Eases the camera over to [tile] (cs2 418). Edge scrolling keeps a position of its own (cs2 412)
         * which starts on the player, so it is moved as well or the first scroll would jump back there.
         */
        fun Player.panCamera(tile: Tile) {
            set("conquest_camera_tile", tile.id)
            set("conquest_action_camera_tile", tile.id)
        }

        fun Player.closeConquestInterfaces() {
            close("conquest_turn_options")
            close("conquest_troop_details")
            close("conquest_commands")
            close("conquest_diplomacy")
            close("conquest_scroll_overlay")
            close("conquest_tutorial_chatbox")
            close("conquest_tutorial_instructions")
            clear("stat_tab")
            clear("quest_tab")
            clear("inventory_tab")
            clear("equipment_tab")
            openTabs()
        }

        fun Player.startTurn(side: String) {
            val players = commanders()
            for (player in players) {
                val playerTurn = side == player["conquest_team", "dark"]
                player["conquest_current_team"] = side
                player["conquest_phase"] = "selection"
                // Selection is the default so isn't sent by itself, the client starts without a phase
                player.sendVariable("conquest_phase")
                // Highlighted squares are only coloured for the player taking their turn
                player["conquest_my_turn"] = playerTurn || player.contains("conquest_tutorial")
                player.interfaces.sendVisibility("conquest_turn_options", "buttons_layer", playerTurn)
                player.interfaces.sendVisibility("conquest_turn_options", "opponent_layer", !playerTurn)
            }
            for (troop in troops()) {
                if (troop["conquest_side", ""] != side) {
                    continue
                }
                troop["conquest_movement"] = Rows.get("conquest_troops.${troop.id}").int("movement")
            }
            // "dark" is the team's default value so isn't stored or reacted to, the turn count always changes
            for (player in players) {
                player.inc("conquest_turn")
            }
        }

        fun Player.selectTroop(troop: NPC) {
            set("conquest_selected", troop.index)
            setBattle("conquest_phase", "movement")
            troop.gfx("conquest_selected")
            showTroopDetails(troop)
        }

        fun Player.selectedTroop(): NPC? = NPCs.indexed(get("conquest_selected", -1))

        fun Player.showTroopDetails(troop: NPC, switchTab: Boolean = true) {
            val row = Rows.get("conquest_troops.${troop.id}")
            set("conquest_details", troop.index)
            set("conquest_troop_details_type", troop.def.id)
            for (command in listOf("battle_cry", "stoicism", "charge", "chastise", "vigilance", "shield_wall")) {
                set("conquest_troop_${command}_active", troop["conquest_$command", false])
            }
            set("conquest_troop_details_movement", troop["conquest_movement", 0])
            set("conquest_troop_details_damage", troop["conquest_damage", 0] / 100)
            set("conquest_troop_details_health", troop["conquest_health", 0] / 100)
            // Only range re-runs the stats script (cs2 497) so it goes last
            set("conquest_troop_details_range", row.int("range"))
            interfaces.sendVisibility("conquest_troop_details", "no_troop_layer", false)
            interfaces.sendVisibility("conquest_troop_details", "stats_layer", true)
            interfaces.sendText("conquest_troop_details", "type", row.string("name"))
            interfaces.sendSprite("conquest_troop_details", "portrait", row.int("sprite"))
            interfaces.sendText("conquest_troop_details", "movement", "Movement: ${troop["conquest_movement", 0]}")
            interfaces.sendText("conquest_troop_details", "damage", "Damage: ${troop["conquest_damage", 0]}")
            interfaces.sendText("conquest_troop_details", "health", "Health: ${troop["conquest_health", 0]}")
            interfaces.sendText("conquest_troop_details", "range", "Range: ${row.int("range")}")
            interfaces.sendText("conquest_troop_details", "cost", "Cost: ${row.int("cost")}")
            if (switchTab) {
                tab(Tab.QuestJournals)
            }
        }

        /**
         * Squares [troop] can move to this turn: within its movement attribute, unoccupied and with a clear line from the troop.
         */
        fun Player.movementTiles(troop: NPC): Set<Tile> {
            val movement = troop["conquest_movement", 0]
            val area = board()
            val occupied = troops().map { it.tile }.toSet() + obstacles()
            val tiles = mutableSetOf<Tile>()
            for (x in troop.tile.x - movement..troop.tile.x + movement) {
                for (y in troop.tile.y - movement..troop.tile.y + movement) {
                    val tile = Tile(x, y, troop.tile.level)
                    if (!area.contains(tile) || tile in occupied || !clearLine(troop.tile, tile, occupied)) {
                        continue
                    }
                    tiles.add(tile)
                }
            }
            return tiles
        }

        /**
         * Squares of the board taken up by this battle's barricades
         */
        fun Player.obstacles(): Set<Tile> {
            val tiles: List<Int> = get("conquest_obstacles") ?: return emptySet()
            return tiles.map { Tile(it) }.toSet()
        }

        /**
         * @return why [troop] can't be moved to [tile], or null if it can
         */
        fun Player.moveError(troop: NPC, tile: Tile): String? = when {
            tile in movementTiles(troop) -> null
            !board().contains(tile) || tile in obstacles() || troops().any { it.tile == tile } -> "You can't move a troop to that location."
            troop.tile.distanceTo(tile) > troop["conquest_movement", 0] -> "That location is outside of your troop's remaining movement range."
            else -> "Your troop must be able to walk in an unobstructed line to its destination."
        }

        private fun clearLine(from: Tile, to: Tile, occupied: Set<Tile>): Boolean {
            val steps = from.distanceTo(to)
            for (step in 1 until steps) {
                val x = from.x + ((to.x - from.x) * step / steps.toDouble()).roundToInt()
                val y = from.y + ((to.y - from.y) * step / steps.toDouble()).roundToInt()
                if (Tile(x, y, from.level) in occupied) {
                    return false
                }
            }
            return true
        }

        fun inRange(troop: NPC, target: NPC, from: Tile = troop.tile): Boolean = from.distanceTo(target.tile) <= Rows.get("conquest_troops.${troop.id}").int("range")

        fun Player.enemiesInRange(troop: NPC, from: Tile = troop.tile): List<NPC> = troops().filter { it["conquest_side", ""] != troop["conquest_side", ""] && inRange(troop, it, from) }

        /**
         * Shade [tiles] blue (movement) or red (attack) by replacing the board squares with their highlighted versions
         */
        fun highlight(tiles: Collection<Tile>, colour: String) {
            for (tile in tiles) {
                val floor = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION) ?: continue
                if (!floor.id.startsWith("conquest_floor_")) {
                    continue
                }
                floor.replace("${floor.id.removeSuffix("_blue").removeSuffix("_red")}_$colour")
            }
        }

        fun Player.clearHighlights() {
            val (minX, minY, maxX, maxY) = board()
            for (x in minX..maxX) {
                for (y in minY..maxY) {
                    val floor = GameObjects.getLayer(Tile(x, y, tile.level), ObjectLayer.GROUND_DECORATION) ?: continue
                    val base = floor.id.removeSuffix("_blue").removeSuffix("_red")
                    if (!floor.id.startsWith("conquest_floor_") || base == floor.id) {
                        continue
                    }
                    floor.replace(base)
                }
            }
        }

        fun Player.highlightMoves(troop: NPC) {
            highlight(movementTiles(troop), "blue")
            highlight(enemiesInRange(troop).map { it.tile }, "red")
        }

        /**
         * [troop] attacks [target], returning the number of ticks until the hit lands
         */
        fun NPC.attackTroop(target: NPC): Int {
            val row = Rows.get("conquest_troops.$id")
            face(target)
            target.face(this)
            anim(row.string("attack"))
            // TODO sounds e.g. rs3 conq_archer_attack_01 and conq_archer_proj_impact_01
            val projectile = row.stringOrNull("projectile") ?: return 1
            val cycles = shoot(projectile, target)
            return (cycles / 30).coerceAtLeast(1)
        }

        /**
         * Deals [amount] damage to this troop, removing it once defeated
         * @return whether the troop was defeated
         */
        fun NPC.damageTroop(amount: Int): Boolean {
            val damage = if (this["conquest_shield_wall", false]) amount.coerceAtMost(SHIELD_WALL_DAMAGE) else amount
            val health = (this["conquest_health", 0] - damage).coerceAtLeast(0)
            this["conquest_health"] = health
            val max = this["conquest_max_health", 0].coerceAtLeast(1)
            // Health bar out of 255, a surviving troop always shows a sliver of green
            val percentage = (health * 255 / max).coerceIn(if (health > 0) 1 else 0, 255)
            visuals.hits.add(HitSplat(damage, HitSplat.Mark.Regular, percentage))
            flagHits()
            if (health > 0) {
                return false
            }
            val death = Rows.get("conquest_troops.$id").stringOrNull("death")
            val ticks = if (death == null) 2 else anim(death)
            queue("conquest_defeated", ticks) {
                NPCs.remove(this)
            }
            return true
        }

        /**
         * Walk [troop] to [tile], using up its movement for the turn
         * @return the number of ticks until it arrives
         */
        fun moveTroop(troop: NPC, tile: Tile): Int {
            val distance = troop.tile.distanceTo(tile)
            troop["conquest_movement"] = 0
            // Faster troops run
            troop.running = Rows.get("conquest_troops.${troop.id}").int("movement") > 4
            troop.walkTo(tile, noCollision = true, forceWalk = !troop.running)
            return if (troop.running) (distance + 1) / 2 else distance
        }

        /**
         * [attacker] attacks [defender], who fights back if it survives and the attacker is within its range.
         * A defender under Vigilance strikes first instead.
         */
        suspend fun Player.combat(attacker: NPC, defender: NPC) {
            attacker["conquest_movement"] = 0
            for (player in commanders()) {
                player.inc("conquest_actions")
            }
            val retaliate = inRange(defender, attacker)
            if (retaliate && defender["conquest_vigilance", false]) {
                sidePlayer(attacker["conquest_side", ""])?.message("Your opponent's troop is affected by Vigilance, and it attacks before your troop is able to strike!")
                if (strike(defender, attacker)) {
                    return
                }
                strike(attacker, defender)
                return
            }
            if (strike(attacker, defender) || !retaliate) {
                return
            }
            strike(defender, attacker)
        }

        /**
         * @return whether [target] was defeated
         */
        private suspend fun Player.strike(troop: NPC, target: NPC): Boolean {
            delay(troop.attackTroop(target))
            val defeated = target.damageTroop(troop["conquest_damage", 0])
            if (defeated) {
                // Command points equal to the cost of the troop defeated
                val row = Rows.get("conquest_troops.${target.id}")
                val side: String = troop["conquest_side", ""]
                addCommandPoints(side, row.int("cost"))
                sidePlayer(side)?.message("The enemy ${row.string("name")} has been defeated; you are awarded ${row.int("cost")} Command points!")
                sidePlayer(opposite(side))?.message("Your ${row.string("name")} has been defeated.")
            }
            delay(STRIKE_TICKS)
            return defeated
        }

        /**
         * The player commanding [side], null for the bot or a logged out opponent
         */
        fun Player.sidePlayer(side: String): Player? = commanders().firstOrNull { it["conquest_team", "dark"] == side }

        fun Player.addCommandPoints(side: String, amount: Int) {
            setSide(side, "command_points", (sideInt(side, "command_points") + amount).coerceAtMost(MAX_POINTS))
        }

        private const val MAX_POINTS = 1000 // Guessed, the most the commands menu's default text shows
        private const val SHIELD_WALL_DAMAGE = 100
        private const val STRIKE_TICKS = 2 // Guessed
        private const val CAST = 1 shl 1
        private const val TARGET_NPC = 1 shl 12
    }
}
