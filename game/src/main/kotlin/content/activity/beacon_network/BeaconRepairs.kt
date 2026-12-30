package content.activity.beacon_network

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * One-off repairs needed to reach three of the beacons and to shelter a fourth, and climbing what has been fixed.
 *
 * https://runescape.wiki/w/All_Fired_Up_(minigame)?oldid=3901128
 */
class BeaconRepairs : Script {

    init {
        objectOperate("Repair", "beacon_pegs_broken") { (target) ->
            if (has(Skill.Smithing, 56, message = true)) {
                repair(target, "beacon_burthorpe_repaired", listOf(Item("iron_bar", 2)))
            }
        }

        objectOperate("Repair", "beacon_ladder_broken") { (target) ->
            when (target.id) {
                "beacon_death_plateau_ladder" -> if (has(Skill.Construction, 42, message = true)) {
                    repair(target, "beacon_death_plateau_repaired", planks())
                }
                "beacon_chaos_temple_ladder" -> repairTempleLadder(target)
            }
        }

        objectOperate("Repair", "beacon_windbreak_broken") {
            repairWindbreak()
        }

        objectOperate("Climb", "beacon_pegs,beacon_pegs_top") { (target) ->
            climb(target, bottom = Tile(2934, 3563), top = Tile(2941, 3563))
        }

        objectOperate("Climb", "beacon_ladder,beacon_ladder_top") { (target) ->
            when (target.id) {
                "beacon_death_plateau_ladder", "beacon_death_plateau_ladder_top" -> climb(target, bottom = Tile(2954, 3623), top = Tile(2949, 3623))
                "beacon_chaos_temple_ladder", "beacon_chaos_temple_ladder_top" -> climb(target, bottom = Tile(2956, 3835), top = Tile(2950, 3835))
            }
        }
    }

    /**
     * Can be mended with either metal or wood
     */
    private suspend fun Player.repairTempleLadder(target: GameObject) {
        val smith = has(Skill.Smithing, 70)
        val build = has(Skill.Construction, 59)
        if (!smith && !build) {
            message("You need a Smithing level of 70 or a Construction level of 59 to repair this ladder.") // TODO proper message
            return
        }
        val bars = listOf(Item("iron_bar", 2))
        val materials = if (smith && (!build || inventory.contains("iron_bar", 2))) bars else planks()
        repair(target, "beacon_chaos_temple_repaired", materials)
    }

    private suspend fun Player.repair(target: GameObject, variable: String, materials: List<Item>) {
        if (!inventory.contains("hammer") || materials.any { !inventory.contains(it.id, it.amount) }) {
            message("You need a hammer${describe(materials)} to repair this.") // TODO proper message
            return
        }
        face(target)
        anim("human_poh_build_wall") // TODO unverified animation
        delay(3)
        if (inventory.remove(materials)) {
            set(variable, true)
            message("You repair the ${target.def(this).name.lowercase()}.") // TODO proper message
        }
    }

    private suspend fun Player.repairWindbreak() {
        if (!has(Skill.Crafting, 60, message = true)) {
            return
        }
        if (!inventory.contains("needle") || !inventory.contains("jute_fibre", 3)) {
            message("You need a needle and 3 jute fibres to repair this.") // TODO proper message
            return
        }
        anim("craft_leather") // TODO unverified animation
        delay(3)
        if (inventory.remove("jute_fibre", 3)) {
            set("beacon_god_wars_repaired", true)
            message("You repair the windbreak.") // TODO proper message
        }
    }

    private fun Player.planks(): List<Item> {
        val nails = NAILS.firstOrNull { inventory.contains(it, 4) } ?: NAILS.first()
        return listOf(Item("plank", 2), Item(nails, 4))
    }

    private fun describe(materials: List<Item>): String = if (materials.size == 1) " and 2 iron bars" else ", 2 planks and 4 nails"

    private suspend fun Player.climb(target: GameObject, bottom: Tile, top: Tile) {
        val up = tile.distanceTo(bottom) < tile.distanceTo(top)
        val start = if (up) bottom else top
        val end = if (up) top else bottom
        walkToDelay(start)
        face(target)
        val direction = if (top.x > bottom.x) Direction.EAST else Direction.WEST
        if (up) {
            renderEmote("climbing")
            walkOverDelay(end)
            clearRenderEmote()
        } else {
            anim("human_climbing_down")
            exactMoveDelay(end, startDelay = 10, delay = 120, direction = direction)
            clearAnim()
        }
    }

    private companion object {
        private val NAILS = listOf("bronze_nails", "iron_nails", "steel_nails", "black_nails", "mithril_nails", "adamant_nails", "rune_nails")
    }
}
