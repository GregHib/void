package content.minigame.soul_wars

import content.bot.isBot
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.minigame.soul_wars.SoulWars.Companion.deserterMinutes
import content.minigame.soul_wars.SoulWars.Companion.joinWaitingRoom
import content.minigame.soul_wars.SoulWars.Companion.leave
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Nomad's camp: the portal from Edgeville and the ways into the two waiting rooms
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWarsLobby : Script {
    init {
        objectOperate("Enter", "snp_edgeville_portal_leafy") {
            tele(1886, 3178)
        }

        objectOperate("Leave-area", "soul_wars_edgeville_portal") {
            tele(3082, 3475)
        }

        objectOperate("Pass", "soul_wars_blue_barrier") {
            pass("blue", inside = Tile(1879, 3162), outside = Tile(1880, 3162))
        }

        objectOperate("Pass", "soul_wars_red_barrier") {
            pass("red", inside = Tile(1900, 3162), outside = Tile(1899, 3162))
        }

        objectOperate("Join-team", "soul_wars_balance_portal") {
            val team = smallestTeam()
            if (!allowed() || !warned("Enter portal.") || !joinWaitingRoom(team)) {
                return@objectOperate
            }
            tele(Areas["soul_wars_${team}_waiting_room"])
        }
    }

    private suspend fun Player.pass(team: String, inside: Tile, outside: Tile) {
        if (tile in Areas["soul_wars_${team}_waiting_room"]) {
            leave()
            walkOverDelay(inside)
            walkOverDelay(outside)
            return
        }
        if (!allowed() || !warned("Enter waiting area.") || !joinWaitingRoom(team)) {
            return
        }
        walkOverDelay(outside)
        walkOverDelay(inside)
    }

    /**
     * Players are asked before they join while a game is being played: https://youtu.be/Qbp2sNpmcGI
     * @return false if they chose to stay outside
     */
    private suspend fun Player.warned(enter: String): Boolean {
        if (!SoulWars.gameActive() || isBot) {
            return true
        }
        // "enter to portal" is how it was written
        statement("<red>Warning:<black> a game is currently in progress. If you enter to portal, you will be added to the game as soon as possible.")
        return choice(listOf(enter, "Stay outside.")) == 1
    }

    private fun Player.allowed(): Boolean {
        val minutes = deserterMinutes()
        if (minutes > 0) {
            // https://youtu.be/-uKPAUvkr7s?t=28
            message("You left a game of Soul Wars early, and must wait $minutes ${"minute".plural(minutes)} before you can join another.")
            return false
        }
        if (equipped(EquipSlot.Cape).isNotEmpty() || inventory.items.any { it.def["slot", EquipSlot.None] == EquipSlot.Cape }) {
            // https://youtu.be/gvcoS03RI6M?t=194
            message("You cannot wear capes in the arena.")
            return false
        }
        val illegal = (inventory.items.asSequence() + equipment.items.asSequence() + beastOfBurden.items.asSequence()).any { it.isNotEmpty() && !combatItem(it) }
        if (illegal) {
            // https://youtu.be/1NzTzw0PM5w?t=4
            message("You cannot take non-combat items into the arena.")
            return false
        }
        return true
    }

    /**
     * "Capes, food or non-combat items" are refused, "potions and familiars are permitted"
     */
    private fun combatItem(item: Item): Boolean {
        val id = item.id
        // The guide says to use its Game-help option "within the game"
        if (id.endsWith("_rune") || id.endsWith("_pouch") || id.endsWith("_scroll") || id == "soul_wars_guide") {
            return true
        }
        if (item.def.noted) {
            return false
        }
        if (item.def.options.contains("Drink") && item.def.getOrNull<String>("empty") != null) {
            return true
        }
        return item.def["slot", EquipSlot.None] != EquipSlot.None
    }

    /**
     * Players in the game count towards a team's size, as those waiting fill its spaces
     */
    private fun size(team: String) = SoulWars.waiting(team).size + SoulWars.playing(team).size

    private fun smallestTeam(): String {
        val blue = size("blue")
        val red = size("red")
        return when {
            blue < red -> "blue"
            red < blue -> "red"
            random.nextBoolean() -> "blue"
            else -> "red"
        }
    }
}
