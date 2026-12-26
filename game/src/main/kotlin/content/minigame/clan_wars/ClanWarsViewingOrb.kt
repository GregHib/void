package content.minigame.clan_wars

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.type.Tile

/**
 * Orbs in the viewing areas which show the rest of the arena.
 */
class ClanWarsViewingOrb : Script {

    init {
        objectOperate("Use", "clan_wars_viewing_orb*") {
            val war = clanWar
            if (war == null || this !in war.viewers) {
                message("You can only use the orb while watching a war.") // TODO proper message
                return@objectOperate
            }
            set("clan_wars_orb_return", tile)
            appearance.hidden = true
            transform("shadow_mournings_end_part_2")
            flagAppearance()
            close("inventory")
            open("clan_wars_orb")
            tab(Tab.Inventory)
            look(war, "centre")
            walkTrigger { stopLooking() }
        }

        interfaceOption("View", "clan_wars_orb:*") {
            val war = clanWar ?: return@interfaceOption
            if (contains("clan_wars_orb_return")) {
                look(war, it.component)
            }
        }

        interfaceOption("Exit", "clan_wars_orb:stop") {
            stopLooking()
        }

        // The war has ended, or something else took them out of it
        variableSet("clan_war") { _, _, to ->
            if (to == null) {
                stopLooking()
            }
        }
    }

    private fun Player.look(war: ClanWar, view: String) {
        val index = views.indexOf(view)
        if (index != -1) {
            tele(war.arena.tileList("views")[index].add(war.offset), clearInterfaces = false)
        }
    }

    private fun Player.stopLooking() {
        val back: Tile = remove("clan_wars_orb_return") ?: return
        appearance.hidden = false
        clearTransform()
        flagAppearance()
        clearWalkTrigger()
        close("clan_wars_orb")
        open("inventory")
        // They could be on their way somewhere else already
        if (Instances.reserved(tile.region)) {
            tele(back)
        }
    }

    companion object {
        // Order in clan_wars_arenas
        private val views = listOf("north_west", "north_east", "south_west", "south_east", "centre")
    }
}
