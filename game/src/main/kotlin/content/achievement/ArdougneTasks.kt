package content.achievement

import content.entity.combat.killer
import content.entity.npc.shop.shop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill

/**
 * What counts: "Ardougne achievements" page of the RuneScape Wiki, January 2011
 */
class ArdougneTasks : Script {

    init {
        bought("vial_of_water") {
            if (shop() == "aemads_adventuring_supplies") {
                set("vial_deeds_task", true)
            }
        }

        shopOpen("alecks_hunter_emporium") {
            set("bargain_hunter_task", true)
        }

        npcDeath("*") {
            val killer = killer
            if (killer is Player && tile in Areas["battlefield_multi_area"]) {
                killer["dukes_of_khazard_task"] = true
            }
        }

        npcDeath("unicow,swordchick,frogeel") {
            val killer = killer
            if (killer is Player) {
                when (id) {
                    "unicow" -> killer["creator_and_destroyer_task"] = true
                    "swordchick" -> killer["are_you_chicken_task"] = true
                    "frogeel" -> killer["it_just_croaked_task"] = true
                }
            }
        }

        npcDeath("shadow_warrior") {
            val killer = killer
            if (killer is Player) {
                killer["shadow_boxing_task"] = true
            }
        }

        itemAdded("coal", inventory = "inventory") {
            if (softTimers.contains("mining") && tile in Areas["ardougne_east_mine"]) {
                set("the_coal_train_task", true)
            }
        }

        teleportRemoveItems("modern") { spell ->
            when (spell) {
                "ardougne_teleport" -> set("ardougne_express_task", true)
                "watchtower_teleport" -> set("who_wants_to_watch_the_watchtower_task", true)
            }
            true
        }

        teleportRemoveItems("lunar") { spell ->
            if (spell == "ourania_teleport") {
                set("ourania_mania_task", true)
            }
            true
        }

        objTeleportLand("Enter", "yanille_magic_portal_3") { _, _ ->
            set("nice_view_task", true)
        }

        madeInArdougne()
    }

    private fun madeInArdougne() {
        itemAdded("sinew", inventory = "inventory") {
            if (softTimers.contains("cooking")) {
                step("sinew")
            }
        }

        itemAdded("rune_limbs", inventory = "inventory") {
            if (softTimers.contains("smithing")) {
                step("rune_limbs")
            }
        }

        crafted(Skill.Fletching) { recipe ->
            val item = recipe.add.firstOrNull { it.id == "rune_crossbow_u" || it.id == "rune_crossbow" } ?: return@crafted
            step(item.id)
        }
    }

    private fun Player.step(item: String) {
        if (tile in Areas["yanille"] || tile in Areas["witchaven"]) {
            Tasks.step(this, "almost_made_in_ardougne_task", item)
        }
    }
}
