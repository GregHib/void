package content.achievement

import content.entity.combat.killer
import content.entity.npc.shop.shop
import content.skill.prayer.praying
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.math.PI
import kotlin.math.atan2

/**
 * What counts: "Seers' Village achievements" page of the RuneScape Wiki, January 2011
 */
class SeersVillageTasks : Script {

    init {
        // Prizes of the Ranging Guild's ticket merchant
        bought("barb_bolttips,studded_body,rune_arrow,coif,green_dragonhide_body,adamant_javelin") {
            if (shop() == "ranging_guild_ticket_exchange") {
                set("what_no_cuddly_toy_task", true)
            }
        }

        gathering()

        making()

        fromScratch()

        killing()

        moved { from ->
            circleStatue(from)
        }

        bought("white_candle") {
            if (shop() == "candle_shop") {
                set("grand_candle_task", true)
            }
        }

        objTeleportLand("Climb-up", "seers_village_tower_ladder_up") { _, _ ->
            set("i_can_seer_my_house_from_here_task", true)
        }

        teleportLand("modern") {
            if (tile in Areas["camelot_teleport"]) {
                set("its_only_a_model_task", true)
            }
        }

        teleportLand("jewellery") {
            if (tile in Areas["ranging_guild_teleport"]) {
                set("at_home_on_the_range_task", true)
            }
        }

        // Thormac's list of battlestaves
        interfaceOpened("battlestaff_enchant") {
            set("its_a_slightly_magical_stick_task", true)
        }

        entered("seers_village_courthouse") {
            if (praying("piety")) {
                set("prayer_of_attorney_task", true)
            }
        }
    }

    private fun gathering() {
        itemAdded("raw_mackerel", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["greater_catherby"]) {
                set("mack_rolled_task", true)
            }
        }

        itemAdded("raw_bass", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["greater_catherby"]) {
                Tasks.step(this, "all_your_bass_task", "raw_bass")
            }
        }

        itemAdded("raw_shark", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["greater_catherby"]) {
                Tasks.count(this, "gonna_need_a_bigger_boat_task", 5)
            }
        }

        itemAdded("fishbowl_blue,fishbowl_green,fishbowl_red", inventory = "inventory") {
            if (tile in Areas["greater_catherby"]) {
                set("at_least_it_doesnt_need_walking_task", true)
            }
        }

        itemAdded("raw_salmon", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["sinclair_mansion_fishing_area"]) {
                Tasks.step(this, "its_a_trap_no_wait_its_a_pie_task", "raw_salmon")
            }
        }

        itemAdded("raw_tuna", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["greater_catherby"]) {
                Tasks.step(this, "its_a_trap_no_wait_its_a_pie_task", "raw_tuna")
            }
        }
    }

    private fun making() {
        crafted(Skill.Fletching) { recipe ->
            if (tile in Areas["seers_village_bank"] && recipe.add.any { it.id == "magic_shortbow" }) {
                set("the_short_of_it_task", true)
            }
        }
    }

    private fun fromScratch() {
        crafted(Skill.Cooking) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "pastry_dough" || it.id == "pie_shell" || it.id == "raw_admiral_pie" } ?: return@crafted
            if (tile in Areas["seers_village"] || tile in Areas["greater_catherby"]) {
                Tasks.step(this, "its_a_trap_no_wait_its_a_pie_task", item.id)
            }
        }

        itemAdded("adamant_bolts_unf", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["tasks_seers_village"]) {
                Tasks.step(this, "make_a_bolt_for_it_task", "adamant_bolts_unf")
            }
        }

        crafted(Skill.Fletching) { recipe ->
            if (tile !in Areas["tasks_seers_village"]) {
                return@crafted
            }
            for (item in recipe.add) {
                when (item.id) {
                    "diamond_bolt_tips", "diamond_bolts" -> Tasks.step(this, "make_a_bolt_for_it_task", item.id)
                    "magic_longbow" -> Tasks.step(this, "the_long_of_it_task", item.id)
                }
            }
        }

        crafted(Skill.Herblore) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "super_ranging_potion_3" || it.id == "extreme_ranging_3" } ?: return@crafted
            if (tile in Areas["ranging_guild_multi_area"]) {
                Tasks.step(this, "plentypotionentiary_task", item.id)
            }
        }

        consumed("extreme_ranging_*") { _, _ ->
            if (tile in Areas["ranging_guild_multi_area"]) {
                Tasks.step(this, "plentypotionentiary_task", "drink")
            }
        }
    }

    private fun killing() {
        npcDeath("fire_elemental*,water_elemental*,air_elemental*,earth_elemental*") {
            val killer = killer
            if (killer is Player && tile in Areas["elemental_workshop"]) {
                Tasks.step(killer, "mastering_the_elements_task", id.substringBefore("_"), ordered = false)
            }
        }

        // All four in one trip up the towers, finished off with a regular longbow
        npcDeath("tower_archer_*") {
            val killer = killer
            if (killer is Player && killer.equipped(EquipSlot.Weapon).id == "longbow") {
                Tasks.step(killer, "sniper_training_task", id.removePrefix("tower_archer_"), ordered = false)
            }
        }

        exited("ranging_guild_towers") {
            clear("sniper_training_steps")
        }
    }

    /**
     * Walk all the way round clockwise from the south without running, turning back or stopping
     */
    private fun Player.circleStatue(from: Tile) {
        if (get("why_task", false) || !tile.within(STATUE, 4)) {
            return
        }
        val turned = clockwiseAngle(from, tile)
        val continued = get("why_tick", -1) == GameLoop.tick - 1
        if (running || turned <= 0.0) {
            clear("why_angle")
            clear("why_tick")
            return
        }
        if (!continued && from.y >= STATUE.y) {
            return
        }
        val angle = (if (continued) get("why_angle", 0.0) else 0.0) + turned
        set("why_angle", angle)
        set("why_tick", GameLoop.tick)
        if (angle >= 2 * PI - 0.01) {
            clear("why_angle")
            clear("why_tick")
            set("why_task", true)
        }
    }

    private fun clockwiseAngle(from: Tile, to: Tile): Double {
        val angle = angle(from) - angle(to)
        return when {
            angle > PI -> angle - 2 * PI
            angle < -PI -> angle + 2 * PI
            else -> angle
        }
    }

    // The statue covers two by two tiles so its centre is half a tile north east
    private fun angle(tile: Tile) = atan2(tile.y - STATUE.y - 0.5, tile.x - STATUE.x - 0.5)

    private companion object {
        val STATUE = Tile(2740, 3490)
    }
}
