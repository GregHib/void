package content.minigame.castle_wars

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class CastleWars : Script {
    init {
        // TODO if leave and rejoin flag count is reset.
        // 25 minute rotation, 5 in lobby, 20 in game
        objectOperate("Enter", "saradomin_portal_castle_wars") {
            enter("saradomin")
        }

        objectOperate("Enter", "guthix_portal_castle_wars") {
            enter("guthix")
        }

        objectOperate("Enter", "zamorak_portal_castle_wars") {
            enter("zamorak")
        }

        entered("castle_wars") {
            val team: String = get("castle_wars_team") ?: return@entered
            if (options.get(1) != "Attack") {
                options.set(1, "Attack")
            }
            if (interfaces.contains("castle_wars_status_overlay")) {
                close("castle_wars_status_overlay")
                open("castle_wars_status_overlay_$team")
            }
        }

        exited("castle_wars") {
            removeIfOutside()
        }

        exited("castle_wars_basement") {
            removeIfOutside()
        }

        playerDeath {
            val team: String = get("castle_wars_team") ?: return@playerDeath
            if (this !in playingList(team)) {
                return@playerDeath
            }
            it.dropItems = false
            it.teleport = Areas["castle_wars_${team}_start_room_teleport"].random()
        }

        entered("castle_wars_saradomin_waiting_room") {
            open("castle_wars_status_overlay")
        }

        entered("castle_wars_zamorak_waiting_room") {
            open("castle_wars_status_overlay")
        }

        objectOperate("Exit", "castle_wars_zamorak_exit") {
            quit()
        }

        objectOperate("Exit", "castle_wars_saradomin_exit") {
            quit()
        }

        playerDespawn {
            quit()
        }

        playerDeath {
            if (tile !in Areas["castle_wars"] && tile !in Areas["castle_wars_basement"]) {
                return@playerDeath
            }
            val team: String = get("castle_wars_team") ?: return@playerDeath
            it.dropItems = false
            it.teleport = Areas["castle_wars_${team}_start_room_teleport"].random()
        }

        // https://youtu.be/c6Wn-zKCEEI?t=214
        // message("Your familiar has been killed.")
        /*
            You've been awarded 4 tickets for your contributions.
            You now have 7 tickets.
            <red>You've won 2 games of Castle Wars!
         */

        itemOnPlayerOperate("bandages_castle_wars") { (target, _, item, slot) ->
            if (target.equipped(EquipSlot.Cape).id != equipped(EquipSlot.Cape).id) {
                message("You don't want to be healing your enemies!")
                return@itemOnPlayerOperate
            }
            // TODO give anim
            delay(3)
            inventory.remove(slot, item.id)
            val range: IntRange = item.def.getOrNull("heals") ?: return@itemOnPlayerOperate
            val amount = range.random()
            if (amount <= 0) {
                return@itemOnPlayerOperate
            }
            target.levels.restore(Skill.Constitution, multiplier = 0.1)
        }

        npcTimerStart("castle_wars_count_down") { TimeUnit.SECONDS.toTicks(60) }

        npcTimerTick("castle_wars_count_down") {
            val timer = inc("castle_wars_timer")
            if (timer < 5) {
                say("The next game will start in ${5 - timer} ${"minute".plural(5 - timer)}")
            }
            val saradomin = get<MutableList<Player>>("saradomin_waiting") ?: return@npcTimerTick Timer.CONTINUE
            val zamorak = get<MutableList<Player>>("zamorak_waiting") ?: return@npcTimerTick Timer.CONTINUE
            for (player in saradomin) {
                player["castle_wars_count_down_minutes"] = timer
            }
            for (player in zamorak) {
                player["castle_wars_count_down_minutes"] = timer
            }
            if (timer == 5) {
                // Copy as starting removes players from the waiting lists
                for (player in saradomin.toList()) {
                    player.start("saradomin")
                }
                for (player in zamorak.toList()) {
                    player.start("zamorak")
                }
            }
            Timer.CONTINUE
        }
    }

    private fun Player.quit() {
        val tile = when (removeFromGame() ?: return) {
            "saradomin" -> Tile(2440, 3096)
            else -> Tile(2440, 3083)
        }
        tele(tile)
    }

    private fun Player.removeIfOutside() {
        if (tile in Areas["castle_wars"] || tile in Areas["castle_wars_basement"]) {
            return
        }
        removeFromGame()
    }

    private fun Player.removeFromGame(): String? {
        val team: String = remove("castle_wars_team") ?: return null
        waitingList(team).remove(this)
        playingList(team).remove(this)
        options.remove("Attack")
        close("castle_wars_status_overlay")
        close("castle_wars_status_overlay_$team")
        equipment.remove(EquipSlot.Hat.index, "${team}_team_hood")
        equipment.remove(EquipSlot.Cape.index, "${team}_team_cape")
        equipment.remove(EquipSlot.Weapon.index, "bronze_pickaxe")
        for (item in items) {
            inventory.removeToLimit(item, 28)
        }
        equipment.remove(EquipSlot.Weapon.index, if (team == "saradomin") "zamorak_flag" else "saradomin_flag")
        clearTransform()
        offer()
        return team
    }

    private fun offer() {
        // https://youtu.be/s-MRj2b37PU?t=51
        val saradomin = playingList("saradomin")
        val zamorak = playingList("zamorak")
        if (saradomin.size < zamorak.size) {
            offer("saradomin", saradomin, zamorak)
        } else if (zamorak.size < saradomin.size) {
            offer("zamorak", zamorak, saradomin)
        }
    }

    private fun offer(name: String, team: MutableList<Player>, other: MutableList<Player>) {
        val waiting = waitingList(name)
        for (player in waiting) {
            player.queue("castle_wars_entry") {
                choice("There's a free space - do you want to join?") {
                    option("Yes, please!") {
                        if (team.size >= other.size) {
                            return@option
                        }
                        start(name)
                    }
                    option("No, thanks.")
                }
            }
        }
    }

    private fun Player.start(team: String) {
        if (!waitingList(team).remove(this)) {
            return
        }
        playingList(team).add(this)
        close("castle_wars_status_overlay")
        clearTransform()
        tele(Areas["castle_wars_${team}_start_room_teleport"])
    }

    private suspend fun Player.enter(team: String) {
        var team = team
        if (equipped(EquipSlot.Cape).isNotEmpty()) {
            message("No capes!") // TODO proper message
            return
        }
        if (equipped(EquipSlot.Hat).isNotEmpty()) {
            message("No hats!") // TODO proper message
            return
        }
        // TODO equipment checks
//      set("castle_wars_count_down_minutes", -1)
        if (team == "guthix") {
            val saradomin = waitingList("saradomin")
            val zamorak = waitingList("zamorak")
            team = if (saradomin.size < zamorak.size) "saradomin" else "zamorak"
        }
        val opposite = if (team == "saradomin") "zamorak" else "saradomin"
        val teamList = waitingList(team)
        val otherList = waitingList(opposite)
        if (teamList.size >= otherList.size + 2) {
            // https://youtu.be/fMI0QS8HX24?t=748
            message("The ${team.toTitleCase()} team is powerful enough already! Guthix demands balance - join the ${opposite.toTitleCase()} team instead!")
            return
        }
        equipment.transaction {
            set(EquipSlot.Hat.index, Item("${team}_team_hood"))
            set(EquipSlot.Cape.index, Item("${team}_team_cape"))
        }
        if (equipment.transaction.error != TransactionError.None) {
            println(equipment.transaction.error)
            return
        }

        set("castle_wars_team", team)
        tele(Areas["castle_wars_${team}_waiting_room_teleport"])
        teamList.add(this)
        if (teamList.size >= 2 && otherList.size >= 2) {
            val lanthus = lanthus()
            lanthus.softTimers.startIfAbsent("castle_wars_count_down")
        } else {
            set("castle_wars_count_down_minutes", -1)
        }
        if (equipment.items.any { it.isNotEmpty() && it.slot.ordinal >= 2 && it.def["god", ""] == opposite }) {
            transform("castle_wars_sheep")
            statement("I pity your faith in my brothers. I shall bless you with some time in the most holy of forms; maybe its wisdom will rub off on you and you'll see the errors of your ways.")
        }
        offer()
    }

    private fun waitingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_waiting") { mutableListOf() }

    private fun playingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_playing") { mutableListOf() }

    private fun lanthus(): NPC = NPCs.findBySpawn(Tile(2442, 3089), "lanthus")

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
            "bucket_of_water",
        )
    }
}
