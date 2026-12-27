package content.minigame.barbarian_assault

import content.bot.isBot
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * "Once there is at least one person doing each role, and at least five people in the room, the game will start, using the
 * lowest wave that any of the group members are on"
 * https://runescape.wiki/w/Barbarian_Assault/Basics?oldid=4802958#Quickstart_Room
 */
class QuickStartRoom : Script {
    private val inside = Tile(2605, 5276)
    private val outside = Tile(2605, 5277)

    init {
        objectOperate("Pass", "barbarian_assault_door_quick_start") {
            if (tile in Areas["barbarian_assault_quick_start_room"]) {
                walkToDelay(inside)
                walkOverDelay(outside)
                return@objectOperate
            }
            if (!AssaultRooms.allowed(this)) {
                return@objectOperate
            }
            // https://youtu.be/EgpCfOAtDVY?t=445
            statement("Beware: if you enter this room, your current wave may be reset to a lower value.")
            // https://youtu.be/43jjuc5Xud8?t=140
            if (choice(listOf("Yes.", "No."), "Proceed?") != 1) {
                return@objectOperate
            }
            // https://youtu.be/ylzdrSOnGjQ?t=14
            val role = when (choice(listOf("Attacker", "Defender", "Collector", "Healer", "I'll be any role."), "Which role would you like to take?")) {
                1 -> "attacker"
                2 -> "defender"
                3 -> "collector"
                4 -> "healer"
                else -> "any"
            }
            val bots = AssaultBots.ask(this)
            walkToDelay(outside)
            set("quick_start_role", role)
            set("quick_start_bots", bots)
            walkOverDelay(inside)
            if (bots) {
                message("Bots are on their way to fill any empty places.")
            } else if (AssaultBots.enabled) {
                message("You're waiting for other players. Leave the room and come back in to change your mind.")
            }
            message(unready(this) ?: return@objectOperate)
        }

        entered("barbarian_assault_quick_start_room") {
            if (!contains("quick_start_role")) {
                return@entered
            }
            set("quick_start_entered", GameLoop.tick)
            open("barbarian_assault_room_count")
            softTimers.start("quick_start_room")
            update()
        }

        exited("barbarian_assault_quick_start_room") {
            clear("quick_start_role")
            clear("quick_start_bots")
            close("barbarian_assault_room_count")
            update()
        }

        // Somebody who couldn't be taken might have made space or stopped what they were doing since
        timerStart("quick_start_room") { CHECK_TICKS }

        timerTick("quick_start_room") {
            if (!contains("quick_start_role")) {
                return@timerTick Timer.CANCEL
            }
            update()
            AssaultBots.fill()
            Timer.CONTINUE
        }

        playerSpawn {
            if (tile in Areas["barbarian_assault_quick_start_room"]) {
                tele(outside)
            }
        }

        playerDespawn {
            if (contains("quick_start_role")) {
                clear("quick_start_role")
                update()
            }
        }
    }

    private fun waiting() = Players.filter { it.contains("quick_start_role") && it.tile in Areas["barbarian_assault_quick_start_room"] }
        .sortedWith(compareBy({ it.isBot }, { it["quick_start_entered", 0] }))

    /**
     * Those who don't mind could end up as the Collector, who needs the most space
     */
    private fun unready(player: Player) = AssaultRooms.unready(player, player["quick_start_role", "any"].replace("any", "collector"))

    private fun update() {
        val waiting = waiting()
        val ready = waiting.filter { unready(it) == null }
        // Bots only play with those who asked for them
        val team = select(ready.filter { !it.isBot }) ?: select(ready.filter { it.isBot || it["quick_start_bots", false] })
        if (team != null) {
            start(team)
            return
        }
        for (player in waiting) {
            for (role in AssaultTeam.ROLES + "any") {
                val count = waiting.count { it["quick_start_role", "any"] == role }
                player.interfaces.sendText("barbarian_assault_room_count", if (role == "any") role else "${role}s", count.toString())
                player.interfaces.sendVisibility("barbarian_assault_room_count", "${role}_ready", count > 0)
            }
        }
    }

    /**
     * Someone for each role, those who don't mind filling the gaps, and then whoever has waited longest
     */
    private fun select(waiting: List<Player>): Map<Player, String>? {
        if (waiting.size < AssaultTeam.size) {
            return null
        }
        val chosen = linkedMapOf<Player, String>()
        for (role in AssaultTeam.ROLES.take(AssaultTeam.size)) {
            val player = waiting.firstOrNull { it !in chosen && it["quick_start_role", "any"] == role }
                ?: waiting.firstOrNull { it !in chosen && it["quick_start_role", "any"] == "any" }
                ?: if (AssaultTeam.size < AssaultTeam.ROLES.size) waiting.first { it !in chosen } else return null
            chosen[player] = if (AssaultTeam.size < AssaultTeam.ROLES.size && player["quick_start_role", "any"] != "any") player["quick_start_role", role] else role
        }
        while (chosen.size < AssaultTeam.size) {
            val player = waiting.first { it !in chosen }
            val role = player["quick_start_role", "any"]
            chosen[player] = when {
                role != "any" -> role
                // Shares the work with a real player rather than another bot
                player.isBot -> chosen.filterKeys { !it.isBot }.values.randomOrNull(random) ?: AssaultTeam.ROLES.random(random)
                else -> AssaultTeam.ROLES.random(random)
            }
        }
        return chosen
    }

    private fun start(roles: Map<Player, String>) {
        val wave = roles.keys.minOf { it["barbarian_assault_wave", 1] }
        val members = roles.keys.shuffled(random)
        val team = AssaultTeam(AssaultTeam.leader(members), wave, quickStart = true)
        for (player in members) {
            if (player != team.leader) {
                team.members.add(player)
            }
            team.roles[player] = roles.getValue(player)
        }
        if (members.all { it.isBot || it["quick_start_bots", false] }) {
            team.bots = true
        }
        val reason = AssaultRooms.unready(team)
        if (reason != null) {
            team.message(reason)
            return
        }
        for (player in members) {
            // "If they were on Wave 10, and a teammate was on Wave 2, they would be reset to Wave 2"
            player["barbarian_assault_wave"] = wave
            player["barbarian_assault_team"] = team
            player.clear("quick_start_role")
            player.clear("quick_start_bots")
            player.message("Your team leader is ${team.leader.name}.") // TODO proper message
        }
        AssaultBots.watch(team)
        BarbarianAssault.start(team)
    }

    companion object {
        private const val CHECK_TICKS = 5
    }
}
