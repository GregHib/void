package content.minigame.fishing_trawler

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Nothing is caught while the net is ripped, fixing it takes rope
 */
class TrawlerNet : Script {

    init {
        objectOperate("Inspect", "fishing_trawler_net,fishing_trawler_net_2") {
            anim("human_pickupfloor")
            delay(1)
            // https://youtu.be/MumksJj1CO4?t=96
            message("The net is not damaged.")
        }

        objectOperate("Inspect", "fishing_trawler_net_ripped,fishing_trawler_net_ripped_2") {
            fix()
        }

        itemOnObjectOperate("rope", "fishing_trawler_net*") {
            player<Neutral>("I need to inspect it first, I'll fix it if it needs doing.")
        }
    }

    private suspend fun Player.fix() {
        anim("human_pickupfloor")
        delay(1)
        if (!ripped()) {
            message("The net is not damaged.")
            return
        }
        if (!inventory.contains("rope")) {
            message("You'll need some rope to fix it.")
            return
        }
        if (!Level.success(levels.get(Skill.Crafting), FIX_CHANCE)) {
            // https://youtu.be/scKmu6QETRw?t=347
            message("You fail to repair the net in the harsh conditions.")
            return
        }
        // TODO whether rope is lost on a failed attempt is unknown
        if (!inventory.remove("rope")) {
            return
        }
        reset()
        // https://youtu.be/EiYTlFxm7Yo?t=48
        message("You manage to fix the net.")
        FishingTrawler.helped(this, FIX_ACTIVITY)
    }

    companion object {
        private val FIX_CHANCE = 30..300

        // https://youtu.be/MumksJj1CO4?t=245
        private const val FIX_ACTIVITY = 250

        /**
         * Two halves of the net on both the dry and flooded ships
         */
        private val left = listOf(Tile(1880, 4826, 1), Tile(2008, 4826, 1))
        private val right = listOf(Tile(1880, 4819, 1), Tile(2008, 4819, 1))

        fun ripped(): Boolean = GameObjects.getLayer(left.first(), ObjectLayer.GROUND)?.id == "fishing_trawler_net_ripped"

        fun rip() = replace("fishing_trawler_net_ripped", "fishing_trawler_net_ripped_2")

        fun reset() {
            if (ripped()) {
                replace("fishing_trawler_net", "fishing_trawler_net_2")
            }
        }

        private fun replace(leftId: String, rightId: String) {
            for (tile in left) {
                GameObjects.getLayer(tile, ObjectLayer.GROUND)?.replace(leftId)
            }
            for (tile in right) {
                GameObjects.getLayer(tile, ObjectLayer.GROUND)?.replace(rightId)
            }
        }
    }
}
