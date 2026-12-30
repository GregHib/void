package content.achievement

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory

/**
 * What counts: "Varrock achievements" page of the RuneScape Wiki, January 2011
 */
class VarrockTasks : Script {

    init {
        exploring()

        gathering()

        making()

        shopOpen("oziachs_armour") {
            set("the_body_shop_task", true)
        }
    }

    private fun exploring() {
        objTeleportLand("Climb-down", "stronghold_war_ladder_down") { _, _ ->
            set("making_learning_fun_task", true)
        }

        objTeleportLand("Climb-down", "trapdoor_80_opened") { _, _ ->
            set("on_the_ragged_edge_task", true)
        }

        objTeleportLand("Enter", "earth_altar_ruins*") { _, _ ->
            set("journey_to_the_centre_of_the_earth_altar_task", true)
        }

        entered("varrock_palace_tower_top") {
            set("king_of_the_castle_task", true)
        }

        entered("varrock_church_top") {
            set("king_of_the_castle_task", true)
        }

        entered("varrock_sewer_cobweb_corridor") {
            set("stick_the_knife_in_task", true)
        }

        exited("varrock_sewer_spider_lair") {
            if (inventory.contains("red_spiders_eggs")) {
                set("cant_make_an_omelette_task", true)
            }
        }

        teleportLand("modern") {
            if (tile in Areas["varrock_teleport"]) {
                set("like_a_varrocket_task", true)
            }
        }

        teleportLand("skull_sceptre") {
            set("intersceptre_task", true)
        }
    }

    private fun gathering() {
        itemAdded("iron_ore", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["varrock_south_east_mine"]) {
                set("doing_the_ironing_task", true)
            }
        }

        itemAdded("limestone", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["paterdomus_limestone"]) {
                set("limey_task", true)
            }
        }

        itemAdded("raw_trout", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["barbarian_village_fishing_spot"]) {
                set("sherpas_delight_task", true)
            }
        }
    }

    private fun making() {
        itemAdded("unfired_bowl,bowl", inventory = "inventory") {
            if (softTimers.contains("pottery") && tile in Areas["barbarian_village_pottery_oven"]) {
                Tasks.step(this, "pot_stop_task", it.item.id)
            }
        }

        itemAdded("earth_tiara", inventory = "inventory") {
            if (softTimers.contains("runecrafting")) {
                set("promised_the_earth_task", true)
            }
        }

        itemAdded("adamant_med_helm", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["varrock_rune_shop_anvil"]) {
                set("put_your_smithing_hat_on_task", true)
            }
        }

        itemAdded("rune_bolts_unf", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["tasks_varrock"]) {
                Tasks.step(this, "a_bolt_from_the_blue_task", "rune_bolts_unf")
            }
        }

        crafted(Skill.Crafting) { recipe ->
            if (recipe.add.any { it.id == "air_battlestaff" }) {
                set("battle_of_the_elements_task", true)
            }
        }

        crafted(Skill.Cooking) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "pastry_dough" || it.id == "pie_shell" || it.id == "raw_summer_pie" } ?: return@crafted
            if (tile in Areas["cooking_guild"]) {
                Tasks.step(this, "red_red_pies_of_summer_task", item.id)
            }
        }
    }
}
