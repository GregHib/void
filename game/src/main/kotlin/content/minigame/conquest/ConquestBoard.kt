package content.minigame.conquest

import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.entity.proj.shoot
import content.quest.instanceOffset
import content.quest.openTabs
import content.skill.magic.spell.spellBook
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.flagHits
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
import kotlin.math.abs
import kotlin.math.max

/**
 * Board, troop and side panel mechanics of a Conquest.
 * Troops are npcs whose "conquest_*" variables hold their state for the current battle.
 */
class ConquestBoard : Script {

    init {
        interfaceOption("View-unit", "conquest_troop_details:portrait") {
            val troop = NPCs.indexed(get("conquest_details", -1)) ?: return@interfaceOption
            set("conquest_action_camera_tile", troop.tile.id)
        }
    }

    companion object {
        /**
         * Squares of the (non-instanced) conquest arena
         */
        private val board = Rectangle(2659, 9041, 2678, 9060)

        private val closedTabs = listOf("combat_styles", "task_system", "stats", "quest_journals", "inventory", "worn_equipment", "prayer_list", "emotes")

        fun Player.board(): Rectangle {
            val offset = instanceOffset()
            return Rectangle(board.minX + offset.x, board.minY + offset.y, board.maxX + offset.x, board.maxY + offset.y)
        }

        fun Player.boardTile(x: Int, y: Int): Tile = Tile(x, y).add(instanceOffset())

        fun Player.troops(): List<NPC> = NPCs.at(tile.regionLevel).filter { it.contains("conquest_side") && it["conquest_health", 0] > 0 }

        fun Player.spawnTroop(id: String, x: Int, y: Int, side: String): NPC {
            val troop = NPCs.add(id, boardTile(x, y), if (side == "dark") Direction.NORTH else Direction.SOUTH)
            val row = Rows.get("conquest_troops.$id")
            troop["conquest_side"] = side
            troop["conquest_health"] = row.int("health")
            troop["conquest_damage"] = row.int("damage")
            troop["conquest_movement"] = row.int("movement")
            return troop
        }

        /**
         * Swap the side panel tabs for the conquest menus; friends, ignore, clan chat, options, music and notes remain usable.
         */
        fun Player.openConquestInterfaces(side: String) {
            for (tab in closedTabs) {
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
         * Detach the camera from the player, the overlay centres it on the player when loaded (cs2 413) and
         * then pans to [focus] looking down over the board (cs2 418), edge scrolling is limited to the board (cs2 412)
         */
        fun Player.openConquestCamera(focus: Tile) {
            clearCamera()
            // Face north looking down over the board, cs2 418 only eases towards this angle
            turnCamera(pitch = 383, yaw = 0)
            open("conquest_scroll_overlay")
            interfaces.sendText("conquest_scroll_overlay", "time_left", "N/A")
            interfaces.sendVisibility("conquest_scroll_overlay", "time_left_layer", true)
            set("conquest_action_camera_pitch", 383)
            set("conquest_action_camera_yaw", 0)
            set("conquest_action_camera_tile", focus.id)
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
            set("conquest_current_team", side)
            set("conquest_phase", "selection")
            val playerTurn = side == get("conquest_team", "dark")
            interfaces.sendVisibility("conquest_turn_options", "buttons_layer", playerTurn)
            interfaces.sendVisibility("conquest_turn_options", "opponent_layer", !playerTurn)
            for (troop in troops()) {
                if (troop["conquest_side", ""] != side) {
                    continue
                }
                troop["conquest_movement"] = Rows.get("conquest_troops.${troop.id}").int("movement")
            }
        }

        fun Player.selectTroop(troop: NPC) {
            set("conquest_selected", troop.index)
            set("conquest_phase", "movement")
            troop.gfx("conquest_selected")
            showTroopDetails(troop)
        }

        fun Player.selectedTroop(): NPC? = NPCs.indexed(get("conquest_selected", -1))

        fun Player.showTroopDetails(troop: NPC) {
            val row = Rows.get("conquest_troops.${troop.id}")
            set("conquest_details", troop.index)
            set("conquest_troop_details_type", troop.def.id)
            set("conquest_troop_details_movement", troop["conquest_movement", 0])
            set("conquest_troop_details_damage", troop["conquest_damage", 0] / 100)
            set("conquest_troop_details_health", troop["conquest_health", 0] / 100)
            set("conquest_troop_details_range", row.int("range"))
            set("conquest_troop_battle_cry_active", troop["conquest_battle_cry", false])
            interfaces.sendVisibility("conquest_troop_details", "no_troop_layer", false)
            interfaces.sendVisibility("conquest_troop_details", "stats_layer", true)
            interfaces.sendText("conquest_troop_details", "type", row.string("name"))
            interfaces.sendSprite("conquest_troop_details", "portrait", row.int("sprite"))
            interfaces.sendText("conquest_troop_details", "movement", "Movement: ${troop["conquest_movement", 0]}")
            interfaces.sendText("conquest_troop_details", "damage", "Damage: ${troop["conquest_damage", 0]}")
            interfaces.sendText("conquest_troop_details", "health", "Health: ${troop["conquest_health", 0]}")
            interfaces.sendText("conquest_troop_details", "range", "Range: ${row.int("range")}")
            interfaces.sendText("conquest_troop_details", "cost", "Cost: ${row.int("cost")}")
            tab(Tab.QuestJournals)
        }

        /**
         * Squares [troop] can move to this turn: within its movement attribute, unoccupied and with a clear line from the troop.
         */
        fun Player.movementTiles(troop: NPC): Set<Tile> {
            val movement = troop["conquest_movement", 0]
            val area = board()
            val occupied = troops().map { it.tile }.toSet()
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

        private fun clearLine(from: Tile, to: Tile, occupied: Set<Tile>): Boolean {
            val steps = distance(from, to)
            for (step in 1 until steps) {
                val x = from.x + Math.round((to.x - from.x) * step / steps.toDouble()).toInt()
                val y = from.y + Math.round((to.y - from.y) * step / steps.toDouble()).toInt()
                if (Tile(x, y, from.level) in occupied) {
                    return false
                }
            }
            return true
        }

        private fun distance(from: Tile, to: Tile): Int = max(abs(from.x - to.x), abs(from.y - to.y))

        fun inRange(troop: NPC, target: NPC, from: Tile = troop.tile): Boolean = distance(from, target.tile) <= Rows.get("conquest_troops.${troop.id}").int("range")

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
            val area = board()
            for (x in area.minX..area.maxX) {
                for (y in area.minY..area.maxY) {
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
            val projectile = row.stringOrNull("projectile")
            if (projectile == null) {
                return 1
            }
            val cycles = shoot(projectile, target)
            return (cycles / 30).coerceAtLeast(1)
        }

        /**
         * Deals [source]'s damage to this troop, removing it once defeated
         * @return whether the troop was defeated
         */
        fun NPC.damageTroop(source: NPC): Boolean {
            val damage = source["conquest_damage", 0]
            val health = (this["conquest_health", 0] - damage).coerceAtLeast(0)
            this["conquest_health"] = health
            visuals.hits.add(HitSplat(damage, HitSplat.Mark.Regular, 0))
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
    }
}
