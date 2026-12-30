package content.achievement

import content.entity.combat.killer
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * What counts: "Karamja achievements" page of the RuneScape Wiki, January 2011
 */
class KaramjaTasks : Script {

    init {
        gathering()

        killing()

        entered("cairn_isle") {
            set("show_that_you_cairn_task", true)
            if (pet?.id?.startsWith("pet_chameleon") == true) {
                set("walkies_task", true)
            }
        }

        objTeleportLand("Climb", "crandor_climbing_rope") { _, _ ->
            set("dungeons_and_dragons_task", true)
        }

        objTeleportLand("Walk-up", "brimhaven_walk_up_*") { _, _ ->
            set("stairway_to_haven_task", true)
        }

        itemAdded("fire_cape", "worn_equipment", EquipSlot.Cape) {
            if (tile in Areas["tzhaar_city"]) {
                set("the_power_of_lava_task", true)
            }
        }

        consumed("cooked_oomlie_wrap") { _, _ ->
            set("id_be_kharazi_to_eat_this_task", true)
        }

        crafted(Skill.Herblore) { recipe ->
            if (tile in Areas["brimhaven"] && recipe.add.any { it.id == "super_restore_3" }) {
                Tasks.step(this, "its_a_snap_task", "super_restore_3")
            }
        }
    }

    private fun gathering() {
        // Shared with the Fremennik task as only one script can listen to an item being taken
        taken("seaweed") {
            if (tile in Areas["karamja"] || tile in Areas["greater_brimhaven"]) {
                Tasks.count(this, "beachcomber_task", 5)
            } else if (tile in Areas["rellekka_shore"]) {
                Tasks.count(this, "why_did_the_lobster_blush_task", 3)
            }
        }

        taken("palm_leaf") {
            Tasks.count(this, "a_palm_for_each_finger_task", 5)
        }

        itemAdded("gold_ore", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["brimhaven_gold_mine"]) {
                set("golden_shores_task", true)
            }
        }

        itemAdded("uncut_red_topaz", inventory = "inventory") {
            if (softTimers.contains("mining")) {
                set("romancing_the_stone_task", true)
            }
        }

        itemAdded("teak_logs", inventory = "inventory") {
            if (softTimers.contains("woodcutting")) {
                set("im_a_lumberjack_and_im_okay_task", true)
            }
        }

        itemAdded("mahogany_logs", inventory = "inventory") {
            if (softTimers.contains("woodcutting")) {
                set("i_sleep_all_night_and_i_work_all_day_task", true)
            }
        }

        itemAdded("raw_karambwan", inventory = "inventory") {
            if (softTimers.contains("fishing")) {
                set("to_catch_a_karambwan_task", true)
            }
        }
    }

    private fun killing() {
        npcDeath("jogre*") {
            val killer = killer
            if (killer is Player && tile in Areas["pothole_dungeon"]) {
                killer["its_a_jungle_ogre_task"] = true
            }
        }

        npcDeath("ket_zek*") {
            val killer = killer
            if (killer is Player) {
                killer["play_dead_doggy_task"] = true
            }
        }

        npcDeath("bronze_dragon*,iron_dragon*,steel_dragon*") {
            val killer = killer
            if (killer is Player && tile in Areas["brimhaven_dungeon"]) {
                killer["can_opener_task"] = true
            }
        }
    }
}
