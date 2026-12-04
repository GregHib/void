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
            heal(target, slot, item.id)
        }

        playerOperate("Heal") { (target) ->
            val slot = inventory.indexOf("bandages_castle_wars")
            if (slot == -1) {
                message("You don't have any bandages to heal them with.") // TODO proper message
                return@playerOperate
            }
            heal(target, slot, "bandages_castle_wars")
        }
    }

    /**
     * Uses a bandage from the [slot] on a [target] teammate
     */
    private suspend fun Player.heal(target: Player, slot: Int, id: String) {
        val team = CastleWars.playingTeam(this) ?: return
        if (CastleWars.playingTeam(target) != team) {
            message("You don't want to be healing your enemies!")
            return
        }
        anim("human_lockedchest")
        delay(3)
        if (!inventory.remove(slot, id)) {
            return
        }
        bandage(target)
    }

    /**
     * Heals [target] for 10%, or 15% when the [healer] entered the game wearing a Castle Wars bracelet
     */
    private fun Player.bandage(target: Player) {
        val multiplier = if (get("castle_wars_brace", false)) 0.15 else 0.1
        target.levels.restore(Skill.Constitution, multiplier = multiplier)
    }
}
