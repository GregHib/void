package content.quest.member.enlightened_journey

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

/**
 * Source: "Balloon transport system" page of the RuneScape Wiki, January 2011
 */
class BalloonTransport : Script {

    init {
        // Building the first two balloons is the quest
        playerSpawn {
            if (questCompleted("enlightened_journey") && get("balloon_taverley", 0) == 0) {
                set("balloon_entrana", 2)
                set("balloon_taverley", 2)
            }
        }

        npcOperate("Fly", "auguste_entrana,assistant_stan*,assistant_brock*,assistant_serf*,assistant_marrow*,assistant_le_smith*") {
            openMap()
        }

        npcOperate("Talk-to", "auguste_entrana,assistant_stan*,assistant_brock*,assistant_serf*,assistant_marrow*,assistant_le_smith*") {
            if (!questCompleted("enlightened_journey")) {
                npc<Neutral>("It is not finished yet!") // TODO Enlightened Journey
                return@npcOperate
            }
            npc<Happy>("Would you like to use the balloon?") // TODO proper message
            choice {
                option<Happy>("Yes, please.") {
                    openMap()
                }
                option<Neutral>("No, thanks.")
            }
        }

        objectOperate("Use", "balloon_basket*") {
            openMap()
        }

        for (destination in Tables.get("balloon_destinations").rows()) {
            interfaceOption(id = "balloon_map:${destination.rowId}") {
                fly(destination)
            }
        }
    }

    private fun Player.origin(): RowDefinition? = Tables.get("balloon_destinations").rows().minByOrNull { Tile(it.int("x"), it.int("y")).distanceTo(tile) }?.takeIf { Tile(it.int("x"), it.int("y")).distanceTo(tile) < 15 }

    private fun Player.openMap() {
        if (!questCompleted("enlightened_journey")) {
            message("You must complete Enlightened Journey before you can use it.")
            return
        }
        val origin = origin() ?: return
        open("balloon_map")
        interfaces.sendVisibility("balloon_map", "from_${origin.rowId}", true)
    }

    /**
     * The first trip to somewhere new starts from Entrana, takes more logs and gives Firemaking experience
     */
    private suspend fun Player.fly(destination: RowDefinition) {
        val origin = origin() ?: return
        val name = destination.string("name")
        if (origin.rowId == destination.rowId) {
            statement("You can't fly to the same location.")
            return
        }
        val unlocked = get("balloon_${destination.rowId}", 0) > 0
        if (!unlocked && origin.rowId != "entrana") {
            statement("You can open new locations from Entrana.")
            return
        }
        val level = destination.int("level")
        if (!has(Skill.Firemaking, level)) {
            statement("You require a Firemaking level of $level to travel to $name.")
            return
        }
        if (follower != null || pet != null) {
            message("You can't take a follower or pet on a ride.")
            return
        }
        if (get("weight", 0.0) > 40) {
            statement("You're carrying too much weight to fly. Try reducing your weight below 40 kg.")
            return
        }
        if (destination.rowId == "entrana" && (inventory.items + equipment.items).any { it.isNotEmpty() && it.slot != EquipSlot.None && it.slot != EquipSlot.Ring && it.slot != EquipSlot.Amulet }) {
            statement("You can't take flight with weapons and armour to Entrana.")
            return
        }
        val log = destination.item("log")
        val amount = if (unlocked) 1 else destination.int("first")
        if (!inventory.remove(log, amount)) {
            statement("You need $amount ${log.toLowerSpaceCase()} to fly to $name.") // TODO proper message
            return
        }
        message("You board the balloon and fly to $name.")
        interfaces.sendVisibility("balloon_map", "from_${origin.rowId}", false)
        interfaces.sendVisibility("balloon_map", "flight", true)
        interfaces.sendAnimation("balloon_map", "flight", "balloon_${origin.rowId}_to_${destination.rowId}")
        jingle("enlightened_journey_balloon_journey")
        // TODO steering through the three screens of a first flight
        delay(FLIGHT_TICKS)
        close("balloon_map")
        tele(destination.int("x"), destination.int("y"))
        if (!unlocked) {
            set("balloon_${destination.rowId}", 1)
            exp(Skill.Firemaking, 2000.0)
            message("<red>You have unlocked the balloon route to $name!")
        }
        when (destination.rowId) {
            "varrock" -> set("engage_task", true)
            "castle_wars" -> set("arriving_in_style_task", true)
        }
        statement("You arrive safely at $name.")
    }

    private companion object {
        const val FLIGHT_TICKS = 8 // TODO length of the map's animations
    }
}
