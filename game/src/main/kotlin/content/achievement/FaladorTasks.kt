package content.achievement

import content.entity.combat.killer
import content.entity.npc.shop.shop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.equals

/**
 * What counts: "Falador achievements" page of the RuneScape Wiki, January 2011
 */
class FaladorTasks : Script {

    init {
        killing()

        making()

        bought("amulet_of_farming_8") {
            if (shop() == "sarahs_farming_shop") {
                set("amulet_of_weedspeak_task", true)
            }
        }

        bought("black_chainbody") {
            Tasks.step(this, "chain_store_task", "buy")
        }

        itemAdded("black_chainbody", "worn_equipment", EquipSlot.Chest) {
            if (tile in Areas["waynes_chains_chainmail_specialist"]) {
                Tasks.step(this, "chain_store_task", "wear")
            }
        }

        objTeleportLand("Climb-up", "falador_castle_staircase_up") { _, _ ->
            if (tile.level == 3) {
                set("sir_mitt_task", true)
            }
        }

        // Filling.kt fills the bucket
        itemOnObjectOperate("bucket", "waterpump_falador") {
            set("fill_yer_bucket_task", true)
        }

        entered("giant_mole_lair") {
            set("sniffing_out_the_mole_task", true)
        }

        entered("mining_guild") {
            set("the_stonemasons_task", true)
        }

        objTeleportLand("Climb-down", "rat_pits_manhole_port_sarim") { target, _ ->
            // Varrock's manhole is the same object
            if (target.tile.equals(3018, 3232)) {
                set("fun_for_the_whole_family_task", true)
            }
        }

        objTeleportLand("Climb-up", "dark_wizards_tower_staircase_up") { _, _ ->
            val legs = equipped(EquipSlot.Legs).id
            if (equipped(EquipSlot.Hat).id == "proselyte_sallet" && equipped(EquipSlot.Chest).id == "proselyte_hauberk" && (legs == "proselyte_cuisse" || legs == "proselyte_tasset")) {
                set("a_knight_in_the_darkness_task", true)
            }
        }
    }

    private fun killing() {
        npcDeath("duck_*,drake") {
            val killer = killer
            if (killer is Player && tile in Areas["falador_park"]) {
                killer["its_not_wabbit_season_task"] = true
            }
        }

        npcDeath("highwayman_falador") {
            val killer = killer
            if (killer is Player) {
                killer["stand_and_deliver_task"] = true
            }
        }

        npcDeath("black_knight*") {
            val killer = killer
            if (killer is Player && id != "black_knight_titan") {
                killer.inc("black_knight_kills")
                killer["its_nothing_personal_task"] = true
            }
        }

        npcDeath("ice_giant*") {
            val killer = killer
            if (killer is Player && tile in Areas["asgarnian_ice_dungeon"]) {
                killer["ice_the_icy_task"] = true
            }
        }

        npcDeath("mogre") {
            val killer = killer
            if (killer is Player && tile in Areas["mudskipper_point"]) {
                killer["the_mogre_mash_task"] = true
            }
        }

        npcDeath("skeletal_wyvern*") {
            val killer = killer
            if (killer is Player) {
                killer["why_oh_wyvern_task"] = true
            }
        }
    }

    private fun making() {
        itemAdded("mind_tiara", inventory = "inventory") {
            if (softTimers.contains("runecrafting")) {
                set("making_my_mind_up_task", true)
            }
        }

        itemAdded("raw_rocktail", inventory = "inventory") {
            if (softTimers.contains("fishing")) {
                set("when_this_caverns_rockin_task", true)
            }
        }

        itemAdded("blurite_limbs", inventory = "inventory") {
            if (softTimers.contains("smithing") && tile in Areas["thurgos_anvil"]) {
                set("do_they_come_in_other_colours_task", true)
            }
        }

        crafted(Skill.Crafting) { recipe ->
            if (recipe.add.any { it.id == "cape_pink" }) {
                set("it_matches_my_eyes_task", true)
            }
        }
    }
}
