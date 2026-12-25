package content.minigame.fishing_trawler

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The hull springs leaks which let in water until they are filled with swamp paste
 */
class TrawlerLeaks : Script {

    init {
        objectOperate("Fill", "fishing_trawler_leak") { (target) ->
            fill(target)
        }

        itemOnObjectOperate("swamp_paste", "fishing_trawler_leak") { (target) ->
            fill(target)
        }
    }

    private suspend fun Player.fill(leak: GameObject) {
        if (!inventory.contains("swamp_paste")) {
            // https://youtu.be/MumksJj1CO4?t=302
            message("You'll need some swamp paste to fill that.")
            return
        }
        anim("human_pickuptable")
        delay(1)
        // Paste is wasted when someone else gets to it first or the ship floods
        if (!inventory.remove("swamp_paste") || tile.distanceTo(leak.tile) > 2 || section(leak.tile)?.id != "fishing_trawler_leak") {
            return
        }
        replace(leak.tile, "fishing_trawler_leak_repaired")
        FishingTrawler.helped(this, FILL_ACTIVITY)
        if (random.nextInt(CHEER_CHANCE) == 0) {
            FishingTrawler.emote("emote_cheer")
        }
    }

    companion object {
        // Read from the activity bar in https://youtu.be/MumksJj1CO4?t=164, which isn't clear enough to be exact
        private const val FILL_ACTIVITY = 75
        private const val CHEER_CHANCE = 5
        private const val MAX_LEAKS = 9

        /**
         * Eight sections of the hull on each side of the dry ship
         */
        private val hull = (1885..1892).flatMap { listOf(Tile(it, 4823), Tile(it, 4826)) }

        private fun section(tile: Tile): GameObject? = GameObjects.getLayer(tile, ObjectLayer.GROUND)

        /**
         * Replaces a section of the hull on both the dry and flooded ships
         */
        private fun replace(tile: Tile, id: String) {
            val dry = if (tile.x >= 1984) tile.addX(-FishingTrawler.FLOODED_OFFSET) else tile
            section(dry)?.replace(id)
            section(dry.addX(FishingTrawler.FLOODED_OFFSET))?.replace(id)
        }

        private fun leaking(tile: Tile) = section(tile)?.id == "fishing_trawler_leak"

        fun open(): Int = hull.count { leaking(it) }

        /**
         * The more hands on deck, the more leaks there are
         */
        fun spring(crew: Int) {
            var open = open()
            val limit = (crew * 3 + 1).coerceAtMost(MAX_LEAKS)
            val chance = (32 / crew).coerceAtLeast(2)
            for (tile in hull.shuffled(random)) {
                if (open >= limit) {
                    return
                }
                if (leaking(tile) || random.nextInt(chance) != 0) {
                    continue
                }
                replace(tile, "fishing_trawler_leak")
                open++
                if (random.nextInt(CHEER_CHANCE) == 0) {
                    FishingTrawler.emote("emote_cry")
                }
            }
        }

        fun reset() {
            for (tile in hull) {
                if (section(tile)?.id != "fishing_trawler_hull") {
                    replace(tile, "fishing_trawler_hull")
                }
            }
        }
    }
}
