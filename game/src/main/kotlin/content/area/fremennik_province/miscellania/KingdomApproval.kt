package content.area.fremennik_province.miscellania

import content.entity.combat.killer
import content.skill.thieving.Stole
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Losing approval, only crimes on Miscellania count.
 * https://runescape.wiki/w/Etceteria?oldid=3724552
 */
class KingdomApproval :
    Script,
    Stole {

    init {
        npcDeath("ragnar,einar,alrik,thorhild,halla,rannveig,thora,valgerd,broddi,ragnvald,skraeling_brown_shirt,skraeling_green_shirt") {
            val player = killer as? Player ?: return@npcDeath
            player["kingdom_killed_villager"] = true
            Kingdom.changeApproval(player, -MURDER)
        }

        stole { player, target, _ ->
            if (target.id == "veg_stall" || target.id == "miscellania_fish_stall") {
                Kingdom.changeApproval(player, -THEFT)
            }
        }
    }

    private companion object {
        // 5%, https://runescape.wiki/w/Managing_Miscellania?oldid=3745236#Approval_rating
        private const val MURDER = 6

        // 3%, https://runescape.wiki/w/Throne_of_Miscellania?oldid=3770621#Ways_to_lose_support although the page above says 1%
        private const val THEFT = 4
    }
}
