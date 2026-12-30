package content.minigame.fishing_trawler

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Bails water out of the hold once it has flooded
 */
class BailingBucket : Script {

    init {
        itemOption("Bail-with", "bailing_bucket") { (_, slot) ->
            bail(slot)
        }

        itemOption("Empty", "bailing_bucket_full") { (_, slot) ->
            empty(slot)
        }
    }

    private suspend fun Player.bail(slot: Int) {
        if (!get("fishing_trawler_crew", false) || !FishingTrawler.flooded()) {
            // https://runescape.wiki/w/Bailing_bucket?oldid=3843527
            message(if (tile in Areas["fishing_trawler_wreck_sea"]) "It's a bit late for that!" else "I don't really need to bail yet.")
            return
        }
        if (tile.level != 0) {
            message("You need to go down into the hold to bail.")
            return
        }
        mode = EmptyMode
        anim("human_pickupfloor")
        delay(1)
        if (!inventory.replace(slot, "bailing_bucket", "bailing_bucket_full")) {
            return
        }
        // https://youtu.be/7My3i0ewdtM?t=72
        message("You fill your bucket with water.")
        val murphy = FishingTrawler.murphy() ?: return
        murphy["trawler_water"] = (murphy["trawler_water", 0] - 1).coerceAtLeast(0)
        FishingTrawler.helped(this, BAIL_ACTIVITY)
    }

    private suspend fun Player.empty(slot: Int) {
        val aboard = get("fishing_trawler_crew", false)
        anim(if (aboard) "human_pickuptable" else "human_pickupfloor")
        delay(1)
        if (inventory.replace(slot, "bailing_bucket_full", "bailing_bucket")) {
            message(if (aboard) "You tip the water over the side." else "You tip the water out of the bucket.")
        }
    }

    companion object {
        // Each bucket in https://youtu.be/MumksJj1CO4?t=350 fills around an eighth of the bar
        private const val BAIL_ACTIVITY = 120
    }
}
