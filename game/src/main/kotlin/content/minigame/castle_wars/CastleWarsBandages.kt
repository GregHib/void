package content.minigame.castle_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class CastleWarsBandages : Script {
    init {
        consumed("bandages_castle_wars") { _, _ ->
            bandage(this)
        }

        itemOnPlayerOperate("bandages_castle_wars") { (target, _, item, slot) ->
            val team = CastleWars.playingTeam(this) ?: return@itemOnPlayerOperate
            if (CastleWars.playingTeam(target) != team) {
                message("You don't want to be healing your enemies!")
                return@itemOnPlayerOperate
            }
            // TODO give anim
            delay(3)
            if (!inventory.remove(slot, item.id)) {
                return@itemOnPlayerOperate
            }
            bandage(target)
        }
    }

    /**
     * Heals [target] for 10%, or 15% when the [healer] entered the game wearing a Castle Wars bracelet
     */
    private fun Player.bandage(target: Player) {
        val multiplier = if (get("castle_wars_brace", false)) 0.15 else 0.1
        target.levels.restore(Skill.Constitution, multiplier = multiplier)
    }
}
