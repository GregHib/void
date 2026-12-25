package content.area.fremennik_province.rellekka

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

/**
 * Source: "Pet rock" page of the RuneScape Wiki, January 2011
 */
class PetRock : Script {

    init {
        itemOption("Interact", "pet_rock") {
            set("whos_a_good_boy_task", true)
            choice {
                option("Feed") {
                    message("You try and feed the rock.")
                    message("Your rock doesn't seem hungry.")
                }
                option("Stroke") {
                    message("You stroke your pet rock.")
                    message("Your rock seems much happier.")
                }
                option("Talk-to") {
                    player<Happy>("Who's a good rock then? Yes you are... You're such a good rock... ooga booga googa.")
                    message("Your rock seems a little happier.")
                }
                option("Fetch") {
                    message("You want the rock to fetch, but it doesn't move.") // TODO proper message and animation
                }
            }
        }
    }
}
