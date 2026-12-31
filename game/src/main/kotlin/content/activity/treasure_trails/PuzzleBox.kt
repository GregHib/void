package content.activity.treasure_trails

import content.activity.treasure_trails.EliteClues.Companion.clueSeal
import content.activity.treasure_trails.EliteClues.Companion.unsealClue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInventoryItems
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InventoryDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random

/**
 * A picture cut into 24 tiles which are slid into the one empty space until it's whole again.
 * https://runescape.wiki/w/Puzzle_box
 */
class PuzzleBox(val inventories: InventoryDefinitions) : Script {

    init {
        itemOption("Open", "puzzle_box*") { (item) ->
            openPuzzle(this, item.id)
        }

        itemOption("Open", "puzzle_scroll_box_elite,puzzle_casket_elite") { (item) ->
            if (clueSeal() == "puzzle_box") {
                openPuzzle(this, item.id)
            }
        }

        interfaceOption("Move", "clue_puzzle_box:tiles") {
            slide(this, it.itemSlot)
        }

        interfaceOption("Close", "clue_puzzle_box:close") {
            closeMenu()
        }

        interfaceOpened("clue_puzzle_box") {
            interfaceOptions.unlockAll(it, "tiles", 0 until SIZE)
        }
    }

    private fun openPuzzle(player: Player, box: String) {
        if (player["puzzle_box_open", box] != box) {
            player.clear("puzzle_box_tiles")
            player.clear("puzzle_box_solved")
        }
        player["puzzle_box_open"] = box
        if (tiles(player).size != SIZE) {
            player["puzzle_box_tiles"] = shuffle()
            player["puzzle_box_picture"] = (if (box.startsWith("puzzle_box")) PICTURES[ItemDefinitions.get(box).id % PICTURES.size] else ELITE_PICTURES.random(random))
        }
        player.open("clue_puzzle_box")
        sendPicture(player, "trail_puzzlehintinv", SOLVED)
        sendPicture(player, "trail_puzzleinv", tiles(player))
    }

    private fun slide(player: Player, slot: Int) {
        val tiles = tiles(player)
        if (slot !in tiles.indices || player["puzzle_box_solved", false]) {
            return
        }
        val space = tiles.indexOf(SPACE)
        if (slot !in neighbours(space)) {
            return
        }
        val moved = swap(tiles, slot, space)
        player["puzzle_box_tiles"] = moved
        sendPicture(player, "trail_puzzleinv", moved)
        if (moved != SOLVED) {
            return
        }
        if (player["puzzle_box_open", ""].startsWith("puzzle_box")) {
            player.message("Congratulations! You've solved the puzzle!")
            player["puzzle_box_solved"] = true
        } else {
            player.clear("puzzle_box_tiles")
            player.unsealClue()
        }
    }

    private fun tiles(player: Player): List<Int> = player["puzzle_box_tiles"] ?: emptyList()

    /**
     * Slide tiles about at random as half of all arrangements can't be solved.
     */
    private fun shuffle(): List<Int> {
        var tiles = SOLVED
        do {
            repeat(SHUFFLES) {
                val space = tiles.indexOf(SPACE)
                tiles = swap(tiles, neighbours(space).random(random), space)
            }
        } while (tiles == SOLVED)
        return tiles
    }

    private fun neighbours(space: Int): List<Int> = buildList {
        if (space % WIDTH > 0) {
            add(space - 1)
        }
        if (space % WIDTH < WIDTH - 1) {
            add(space + 1)
        }
        if (space >= WIDTH) {
            add(space - WIDTH)
        }
        if (space < SIZE - WIDTH) {
            add(space + WIDTH)
        }
    }

    private fun swap(tiles: List<Int>, slot: Int, space: Int): List<Int> = tiles.toMutableList().apply {
        this[space] = this[slot]
        this[slot] = SPACE
    }

    private fun sendPicture(player: Player, inventory: String, tiles: List<Int>) {
        val first = player["puzzle_box_picture", PICTURES.first()]
        player.sendInventoryItems(
            inventory = inventories.get(inventory).id,
            size = SIZE,
            items = IntArray(SIZE * 2) { index ->
                val tile = tiles[index % SIZE]
                when {
                    tile == SPACE -> if (index < SIZE) -1 else 0
                    index < SIZE -> first + tile
                    else -> 1
                }
            },
            primary = false,
        )
    }

    private companion object {
        private const val WIDTH = 5
        private const val SIZE = WIDTH * WIDTH
        private const val SPACE = SIZE - 1
        private const val SHUFFLES = 500
        private val SOLVED = List(SIZE) { it }

        // First of the 24 tile items which make up each picture
        private val PICTURES = intArrayOf(2749, 3619, 3643)
        private val ELITE_PICTURES = listOf(18841, 18865, 18889, 18913)
    }
}
