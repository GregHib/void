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
            bandage()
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
            target.bandage()
        }
    }

    private fun Player.bandage() {
        levels.restore(Skill.Constitution, multiplier = 0.1)
    }
}
