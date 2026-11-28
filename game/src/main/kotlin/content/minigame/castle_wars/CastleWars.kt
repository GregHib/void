package content.minigame.castle_wars

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.resetCurrentTime
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class CastleWars : Script {
    init {
        // TODO if leave and rejoin flag count is reset.
        // 25 minute rotation, 5 in lobby, 20 in game
        objectOperate("Enter", "saradomin_portal_castle_wars") {
            // https://youtu.be/fMI0QS8HX24?t=748
            message("The Saradomin team is powerful enough already! Guthix demands balance - join the Zamorak team instead!")
            enter("saradomin")
        }

        objectOperate("Enter", "guthix_portal_castle_wars") {
            enter("guthix")
        }


        objectOperate("Enter", "zamorak_portal_castle_wars") {
            message("The Zamorak team is powerful enough already! Guthix demands balance - join the Saradomin team instead!")
            enter("zamorak")
        }

        objectOperate("", "") {
            // https://youtu.be/s-MRj2b37PU?t=51
            choice("There's a free space - do you want to join?") {
                option("Yes, please!") {

                }
                option("No, thanks.") {

                }
            }

        }

        entered("castle_wars") {
            if (options.get(1) != "Attack") {
                options.set(1, "Attack")
            }
            val team = equipped(EquipSlot.Cape).id.removeSuffix("_team_cape")
            if (interfaces.contains("castle_wars_status_overlay_${team}")) {
                open("castle_wars_status_overlay_${team}")
            }
        }

        exited("castle_wars") {
            if (tile in Areas["castle_wars_basement"]) {
                return@exited
            }
            options.remove("Attack")
            val team = equipped(EquipSlot.Cape).id.removeSuffix("_team_cape")
            equipment.remove(EquipSlot.Hat.index, "${team}_team_hood")
            equipment.remove(EquipSlot.Cape.index, "${team}_team_cape")
            close("castle_wars_status_overlay_${team}")
            for (item in items) {
                inventory.removeToLimit(item, 28)
            }
            equipment.remove(
                EquipSlot.Weapon.index, when (team) {
                    "zamorak" -> "saradomin_flag"
                    "saradomin" -> "zamorak_flag"
                    else -> return@exited
                }
            )
        }

        entered("castle_wars_saradomin_waiting_room") {
            open("castle_wars_status_overlay")
        }

        entered("castle_wars_zamorak_waiting_room") {
            open("castle_wars_status_overlay")
        }


        // https://youtu.be/c6Wn-zKCEEI?t=214
        // message("Your familiar has been killed.")
        /*
            You've been awarded 4 tickets for your contributions.
            You now have 7 tickets.
            <red>You've won 2 games of Castle Wars!
         */

        itemOnPlayerOperate("bandages_castle_wars") { (target) ->
            if (target.equipped(EquipSlot.Cape).id != equipped(EquipSlot.Cape).id) {
                message("You don't want to be healing your enemies!")
                return@itemOnPlayerOperate
            }
            // TODO heal or give?
        }

        npcTimerStart("castle_wars_count_down") { TimeUnit.SECONDS.toTicks(60) }

        npcTimerTick("castle_wars_count_down") {
            val timer = inc("castle_wars_timer")
            if (timer < 5) {
                say("The next game will start in ${5 - timer} ${"minute".plural(5 - timer)}")
            }
            val saradomin = get<MutableList<Player>>("saradomin_waiting") ?: return@npcTimerTick Timer.CONTINUE
            val zamorak = get<MutableList<Player>>("saradomin_waiting") ?: return@npcTimerTick Timer.CONTINUE
            for (player in saradomin) {
                player["castle_wars_count_down_minutes"] = timer
            }
            for (player in zamorak) {
                player["castle_wars_count_down_minutes"] = timer
            }
            Timer.CONTINUE
        }
    }

    private suspend fun Player.enter(team: String) {
        var team = team
        if (equipped(EquipSlot.Cape).isNotEmpty()) {
            // TODO message
            return
        }
        if (equipped(EquipSlot.Hat).isNotEmpty()) {
            // TODO message
            return
        }
        // TODO equipment checks
        equipment.transaction {
            set(EquipSlot.Hat.index, Item("${team}_team_hood"))
            set(EquipSlot.Cape.index, Item("${team}_team_cape"))
        }
        if (equipment.transaction.error != TransactionError.None) {
            return
        }
//        statement("I pity your faith in my brothers. I shall bless you with some time in the most holy of forms; maybe its wisdom will rub off on you and you'll see the errors of your ways.")
        set("castle_wars_count_down_minutes", -1)
        val lanthus = NPCs.findBySpawn(Tile(2442, 3089), "lanthus")
        val saradomin = lanthus.getOrPut<MutableList<Player>>("saradomin_waiting") { mutableListOf() }
        val zamorak = lanthus.getOrPut<MutableList<Player>>("zamorak_waiting") { mutableListOf() }
        if (team == "guthix") {
            team = when {
                saradomin.size < zamorak.size -> "saradomin"
                else -> "zamorak"
            }
        }
        when (team) {
            "saradomin" -> saradomin.add(this)
            "zamorak" -> saradomin.add(this)
        }
        if (saradomin.size >= 2 && zamorak.size >= 2) {
            lanthus.softTimers.startIfAbsent("castle_wars_count_down")
        } else {
            set("castle_wars_count_down_minutes", -1)
        }
    }

    companion object {
        private val items = listOf(
            "rock_castle_wars",
            "explosive_potion",
            "climbing_rope",
            "bandages_castle_wars",
            "toolkit_castle_wars",
            "barricade_castle_wars",
            "flare",
            "bucket",
            "tinderbox",
            "bronze_pickaxe",
        )
    }
}