package content.area.kandarin.catherby

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace

/**
 * Tiny fish kept as a pet in a fishbowl. They never need to be fed.
 * https://runescape.wiki/w/Fishbowl_(pet)?oldid=3733958
 */
class PetFish : Script {

    init {
        itemOption("Talk-At", "fishbowl_blue,fishbowl_green,fishbowl_red") {
            anim("pet_fish_talk")
            player<Happy>("Good fish. Just keep swimming... swimming... swimming...")
            statement("The fish swims. It is clearly an obedient fish.")
        }

        itemOption("Play-With", "fishbowl_blue,fishbowl_green,fishbowl_red") {
            anim("pet_fish_play")
            player<Happy>("Jump! 'Cmon ${if (male) "girl" else "boy"}, Jump!")
            statement("The fish bumps into the side of the fishbowl. Then it swims some more.")
            player<Happy>("Good fish...")
        }

        itemOption("Feed", "fishbowl_blue,fishbowl_green,fishbowl_red") {
            feed()
        }

        itemOption("Drop", "fishbowl_blue,fishbowl_green,fishbowl_red") { (item, slot) ->
            drop(item.id, slot)
        }

        itemOnItem("fish_food,poisoned_fish_food", "fishbowl_blue,fishbowl_green,fishbowl_red", bidirectional = false) { food, _ ->
            feed(food.id)
        }

        itemOnItem("*", "fishbowl_blue,fishbowl_green,fishbowl_red", bidirectional = false) { _, _ ->
            message("Your fish looks at you strangely. You get the feeling this will not work.")
        }
    }

    private fun Player.feed(food: String = if (inventory.contains("fish_food")) "fish_food" else "poisoned_fish_food") {
        if (!inventory.contains(food)) {
            message("You don't have any fish food.")
            return
        }
        if (food == "poisoned_fish_food") {
            message("You can't poison your own pet!")
            return
        }
        inventory.replace("fish_food", "empty_box_fish")
        anim("pet_fish_feed")
        message("You feed your fish.")
    }

    private suspend fun Player.drop(bowl: String, slot: Int) {
        statement("If you drop your fishbowl it will break!")
        choice {
            option("Drop it regardless") {
                if (inventory.remove(slot, bowl)) {
                    statement("The fishbowl shatters on the ground.")
                }
            }
            option("Keep hold") {
                statement("You keep a hold of it for now.")
            }
        }
    }
}
