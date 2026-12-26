package content.achievement

import content.entity.combat.killer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill

/**
 * Lumbridge and Draynor Easy, Medium and Hard tasks.
 * What counts: "Lumbridge achievements" page of the RuneScape Wiki, January 2011
 */
class LumbridgeTasks : Script {

    init {
        gathering()

        making()

        npcDeath("zombie*") {
            val killer = killer
            if (killer is Player && killer.tile in Areas["draynor_sewers"]) {
                killer["draaaaaiiiiiins_task"] = true
            }
        }

        npcDeath("giant_rat*") {
            val killer = killer
            if (killer is Player && killer.tile in Areas["lumbridge_swamp"]) {
                killer["you_doity_rat_task"] = true
            }
        }

        interfaceOpened("bank") {
            if (tile in Areas["draynor_bank"]) {
                set("money_down_the_drayn_task", true)
            }
        }

        teleportLand("modern") {
            if (tile in Areas["lumbridge_teleport"]) {
                set("ease_of_access_task", true)
            }
        }

        combatAttack("magic") {
            val target = it.target
            if (it.spell == "fire_blast" && target is NPC && target.tile in Areas["lumbridge"] && (target.id.startsWith("goblin") || target.id.contains("spider"))) {
                set("blast_and_hellfire_task", true)
            }
        }
    }

    private fun gathering() {
        itemAdded("raw_pike", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["lumbridge_river_fishing_area"]) {
                set("and_it_was_this_big_task", true)
            }
        }

        itemAdded("raw_salmon", inventory = "inventory") {
            if (softTimers.contains("fishing") && tile in Areas["lumbridge_river_fishing_area"]) {
                set("lovely_with_a_squeeze_of_lemon_task", true)
            }
        }

        itemAdded("iron_ore", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["al_kharid_mine"]) {
                set("iron_on_task", true)
            }
        }

        itemAdded("silver_ore", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["al_kharid_mine"]) {
                set("hi_ho_silver_task", true)
            }
        }

        itemAdded("coal", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["lumbridge_swamp_west_coal_mine"]) {
                set("everybody_loves_coal_task", true)
            }
        }

        itemAdded("willow_logs", inventory = "inventory") {
            if (softTimers.contains("woodcutting") && tile in Areas["lumbridge_castle_willow"]) {
                set("weeping_willow_task", true)
            }
        }
    }

    private fun making() {
        itemAdded("unfired_pot", inventory = "inventory") {
            if (softTimers.contains("pottery") && tile in Areas["draynor_potter_house"]) {
                set("very_potter_task", true)
            }
        }

        itemAdded("clay_ring", inventory = "inventory") {
            if (softTimers.contains("pottery")) {
                set("artisan_crafting_task", true)
            }
        }

        itemAdded("water_rune", inventory = "inventory") {
            if (softTimers.contains("runecrafting")) {
                set("slippery_when_wet_task", true)
            }
        }

        itemAdded("steel_bar", inventory = "inventory") {
            if (softTimers.contains("smelting") && tile in Areas["lumbridge_furnace"]) {
                set("belter_of_a_smelter_task", true)
            }
        }

        itemAdded("silver_bar", inventory = "inventory") {
            if (softTimers.contains("smelting") && tile in Areas["lumbridge_furnace"]) {
                set("one_day_you_shall_be_a_fork_task", true)
            }
        }

        itemAdded("gold_bar", inventory = "inventory") {
            if (softTimers.contains("smelting") && tile in Areas["lumbridge_furnace"]) {
                Tasks.step(this, "building_up_strength_task", "gold_bar")
            }
        }

        itemAdded("steel_longsword", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["draynor_sewers"]) {
                set("steel_justice_task", true)
            }
        }

        itemAdded("mithril_platebody", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["draynor_sewers"]) {
                set("a_body_in_the_sewers_task", true)
            }
        }

        itemAdded("lobster", inventory = "inventory") {
            if (softTimers.contains("cooking") && tile in Areas["lumbridge_kitchen"]) {
                set("a_meal_fit_for_a_duke_task", true)
            }
        }

        itemAdded("cake", inventory = "inventory") {
            if (softTimers.contains("cooking") && tile in Areas["lumbridge_kitchen"]) {
                Tasks.step(this, "have_your_cake_and_eat_it_task", "cake")
            }
        }

        crafted(Skill.Cooking) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "uncooked_cake" || it.id == "chocolate_cake" } ?: return@crafted
            if (tile in Areas["lumbridge_kitchen"]) {
                Tasks.step(this, "have_your_cake_and_eat_it_task", item.id)
            }
        }

        crafted(Skill.Crafting) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "ruby" || it.id == "ruby_amulet" } ?: return@crafted
            if (tile in Areas["lumbridge"]) {
                Tasks.step(this, "building_up_strength_task", item.id)
            }
        }
    }
}
