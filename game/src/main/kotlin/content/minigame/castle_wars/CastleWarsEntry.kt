package content.minigame.castle_wars

import content.entity.effect.transform
import content.entity.player.dialogue.type.statement
import content.minigame.castle_wars.CastleWars.Companion.gameActive
import content.minigame.castle_wars.CastleWars.Companion.offer
import content.minigame.castle_wars.CastleWars.Companion.playingList
import content.minigame.castle_wars.CastleWars.Companion.startCountDown
import content.minigame.castle_wars.CastleWars.Companion.updateTimers
import content.minigame.castle_wars.CastleWars.Companion.waitingList
import content.quest.closeTabs
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Joining a team through one of the lobby's portals
 */
class CastleWarsEntry : Script {
    init {
        objectOperate("Enter", "saradomin_portal_castle_wars") {
            enter("saradomin")
        }

        objectOperate("Enter", "guthix_portal_castle_wars") {
            enter("guthix")
        }

        objectOperate("Enter", "zamorak_portal_castle_wars") {
            enter("zamorak")
        }

        // https://youtu.be/jpxVDaLInOQ?t=39
        // "Your hard work around Ardougne pays off. You feel Zamorak smiling upon you."
    }

    private suspend fun Player.enter(portal: String) {
        if (equipped(EquipSlot.Cape).isNotEmpty()) {
            message("You can't wear capes in the arena.")
            return
        }
        if (!CastleWars.allowHelmets && equipped(EquipSlot.Hat).isNotEmpty()) {
            message("You can't wear hats in the arena.")
            return
        }
        val illegal = (inventory.items.asSequence() + equipment.items.asSequence()).firstOrNull { it.isNotEmpty() && !allowedInside(it) }
        if (illegal != null) {
            message("You can't take non-combat items into the arena.")
            return
        }
        val team = if (portal == "guthix") smallestTeam() else portal
        val opposite = if (team == "saradomin") "zamorak" else "saradomin"
        if (teamSize(team) >= teamSize(opposite) + 2) {
            // https://youtu.be/fMI0QS8HX24?t=748
            message("The ${team.toTitleCase()} team is powerful enough already! Guthix demands balance - join the ${opposite.toTitleCase()} team instead!")
            return
        }
        equipment.transaction {
            if (!CastleWars.allowHelmets) {
                set(EquipSlot.Hat.index, Item("${team}_team_hood"))
            }
            set(EquipSlot.Cape.index, Item("${team}_cloak_castle_wars"))
        }
        if (equipment.transaction.error != TransactionError.None) {
            return
        }

        set("castle_wars_team", team)
        tele(Areas["castle_wars_${team}_waiting_room_teleport"])
        waitingList(team).add(this)
        startCountDown()
        updateTimers()
        // Offer before the sheep dialogue as nothing after it runs if it's closed
        if (gameActive()) {
            offer()
        }
        // Guthix takes offence at followers of the other gods, whichever team they're put on
        val enemyGods = if (portal == "guthix") setOf("saradomin", "zamorak") else setOf(opposite, "guthix")
        if (equipment.items.none { it.isNotEmpty() && it.def["god", ""] in enemyGods }) {
            return
        }
        when (portal) {
            "saradomin" -> disguise("castle_wars_rabbit")
            "zamorak" -> disguise("castle_wars_imp")
            else -> {
                disguise("castle_wars_sheep")
                statement("I pity your faith in my brothers. I shall bless you with some time in the most holy of forms; maybe its wisdom will rub off on you and you'll see the errors of your ways.")
            }
        }
    }

    /**
     * Players in game count towards a team's size, as those waiting can fill their spaces
     */
    private fun teamSize(team: String) = waitingList(team).size + playingList(team).size

    private fun smallestTeam(): String {
        val saradomin = teamSize("saradomin")
        val zamorak = teamSize("zamorak")
        return when {
            saradomin < zamorak -> "saradomin"
            zamorak < saradomin -> "zamorak"
            random.nextBoolean() -> "saradomin"
            else -> "zamorak"
        }
    }

    private fun Player.disguise(npc: String) {
        transform(npc, collision = false)
        closeTabs()
    }

    /**
     * Only Castle Wars tickets, potions, runes, summoning pouches and scrolls, ballista parts and ammo and combat equipment (excluding capes and scarves) can be taken in
     */
    private fun allowedInside(item: Item): Boolean {
        val id = item.id
        if (id.startsWith("castle_wars_ticket") || id.startsWith("cw_") || id.startsWith("ballista_") || id.endsWith("_rune") || id.endsWith("_pouch") || id.endsWith("_scroll")) {
            return true
        }
        if (item.def.noted) {
            return false
        }
        if (item.def.options.contains("Drink") && item.def.getOrNull<String>("empty") != null) {
            return true
        }
        val slot = item.def["slot", EquipSlot.None]
        return slot != EquipSlot.None && slot != EquipSlot.Cape && !id.endsWith("_scarf")
    }
}
