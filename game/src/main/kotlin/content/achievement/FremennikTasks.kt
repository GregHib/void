package content.achievement

import content.entity.combat.killer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * What counts: "Fremennik achievements" page of the RuneScape Wiki, January 2011
 */
class FremennikTasks : Script {

    init {
        killing()

        entered("windswept_tree") {
            set("king_conifer_task", true)
        }

        itemAdded("pure_essence", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["lunar_isle_mine"]) {
                set("runes_on_the_moon_task", true)
            }
        }

        crafted(Skill.Crafting) { recipe ->
            if (tile in Areas["rellekka_furnace"] && recipe.add.any { it.id == "vial" }) {
                Tasks.count(this, "only_takes_a_little_vial_task", 3)
            }
        }

        crafted(Skill.Herblore) { recipe ->
            if (tile in Areas["ottos_grotto"] && recipe.add.any { it.id == "super_ranging_mix_2" }) {
                set("potting_with_otto_task", true)
            }
        }
    }

    private fun killing() {
        npcDeath("cave_crawler*") {
            val killer = killer
            if (killer is Player && tile in Areas["fremennik_slayer_dungeon"]) {
                killer["bring_the_antipoisons_task"] = true
            }
        }

        npcDeath("rock_crab,rock_crab_1") {
            val killer = killer
            if (killer is Player && (tile in Areas["rellekka_west_rock_crabs"] || tile in Areas["rellekka_east_rock_crabs"] || tile in Areas["waterbirth"])) {
                Tasks.count(killer, "why_wont_you_die_task", 5)
            }
        }

        npcDeath("black_unicorn") {
            val killer = killer
            if (killer is Player) {
                killer["endangered_species_task"] = true
            }
        }

        npcDeath("ice_troll_*") {
            val killer = killer
            val yakHide = killer is Player && killer.equipped(EquipSlot.Chest).id == "yak_hide_armour_top" && killer.equipped(EquipSlot.Legs).id == "yak_hide_armour_legs"
            if (yakHide && (tile in Areas["fremennik_isles"] || tile in Areas["fremennik_isles_dungeon_multi_area"])) {
                (killer as Player)["yak_attack_task"] = true
            }
        }

        npcDeath("dagannoth*") {
            val killer = killer
            if (killer !is Player || id.startsWith("dagannoth_guardian")) {
                return@npcDeath
            }
            if (tile in Areas["waterbirth_island_dungeon"]) {
                Tasks.count(killer, "defeating_deadly_dagannoths_task", 3)
            }
            if (killer.equipped(EquipSlot.Weapon).id == "balmung" && tile !in Areas["chaos_tunnels"]) {
                killer["axell_grease_task"] = true
            }
        }

        npcDeath("mithril_dragon") {
            val killer = killer
            if (killer is Player) {
                killer["how_to_maim_your_dragon_task"] = true
            }
        }

        npcDeath("ice_strykewyrm") {
            val killer = killer
            if (killer is Player) {
                killer["first_stryke_task"] = true
            }
        }
    }
}
