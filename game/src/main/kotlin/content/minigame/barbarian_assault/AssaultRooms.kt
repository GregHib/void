package content.minigame.barbarian_assault

import content.skill.summoning.follower
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.ActionPriority
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.math.ceil

/**
 * The rooms beneath the Barbarian Outpost where teams are put together, one for each wave
 * https://runescape.wiki/w/Barbarian_Assault/Basics?oldid=4802958
 */
class AssaultRooms : Script {
    init {
        objectOperate("Climb-down", "barbarian_assault_lobby_ladder_down") {
            if (!trained(this)) {
                return@objectOperate
            }
            anim("climb_down")
            delay(1)
            tele(2593, 5253)
        }

        objectOperate("Climb-up", "barbarian_assault_lobby_ladder_up") {
            anim("climb_up")
            delay(1)
            tele(2535, 3572)
        }

        for (room in 1..10) {
            objectOperate("Pass", "barbarian_assault_door_$room") {
                pass(room)
            }

            exited("barbarian_assault_room_$room") {
                left(this)
            }
        }

        objectOperate("Climb-down", "barbarian_assault_arena_ladder_down") {
            descend(this)
        }

        timerStart("barbarian_assault_countdown") { 1 }

        timerTick("barbarian_assault_countdown") {
            val team = assaultTeam
            val remaining = dec("barbarian_assault_countdown_ticks")
            if (team == null || team.leader != this || team.wave != null) {
                return@timerTick Timer.CANCEL
            }
            if (remaining > 0) {
                for (member in team.members) {
                    member.interfaces.sendText("barbarian_assault_countdown", "seconds", ceil(remaining * 0.6).toInt().toString())
                }
                return@timerTick Timer.CONTINUE
            }
            val reason = unready(team)
            if (reason == null) {
                BarbarianAssault.start(team)
            } else {
                team.message(reason)
            }
            Timer.CANCEL
        }

        timerStop("barbarian_assault_countdown") {
            clear("barbarian_assault_countdown_ticks")
            for (member in assaultTeam?.members ?: listOf(this)) {
                member.close("barbarian_assault_countdown")
            }
            AssaultRecruitment.showOverlay(assaultTeam ?: return@timerStop)
        }

        playerDespawn {
            if (penanceWave == null) {
                AssaultRecruitment.leave(this)
            }
        }

        // The rooms aren't somewhere to log back into, as the team will have gone on without them
        playerSpawn {
            val room = (1..10).firstOrNull { tile in Areas["barbarian_assault_room_$it"] } ?: return@playerSpawn
            tele(Rows.get("barbarian_assault_rooms.room_$room").tile("outside"))
        }
    }

    private suspend fun Player.pass(room: Int) {
        val row = Rows.get("barbarian_assault_rooms.room_$room")
        val inside = row.tile("inside")
        val outside = row.tile("outside")
        if (tile in Areas["barbarian_assault_room_$room"]) {
            AssaultRecruitment.leave(this)
            cross(inside, outside)
            return
        }
        if (!allowed(this) || !reached(room)) {
            return
        }
        cross(outside, inside)
    }

    private suspend fun Player.cross(from: Tile, to: Tile) {
        walkToDelay(from)
        walkOverDelay(to)
    }

    /**
     * "A ticket for use on the wave door, so you can change your wave back"
     * https://runescape.wiki/w/Transcript:Commander_Connad
     */
    private fun Player.reached(room: Int): Boolean {
        val wave = get("barbarian_assault_wave", 1)
        if (wave >= room) {
            return true
        }
        val ticket = "barbarian_assault_ticket_wave_$room"
        if (inventory.contains(ticket) && inventory.remove(ticket)) {
            set("barbarian_assault_wave", room)
            message("Your Barbarian Assault wave is now $room.") // As when one is handed out https://youtu.be/ylzdrSOnGjQ?t=11
            return true
        }
        message("You need to be at wave $room to enter. You're on wave $wave.") // https://youtu.be/63MEdRRLojE?t=3
        return false
    }

    private fun left(player: Player) {
        if (player.penanceWave == null) {
            AssaultRecruitment.leave(player)
        }
    }

    private suspend fun descend(player: Player) {
        val team = player.assaultTeam
        // TODO proper messages
        if (team == null) {
            player.message("You need to be in a team to go down there. Take a scroll from the table to start one.")
            return
        }
        if (team.leader != player) {
            player.message("Only the leader of your team can start the wave.")
            return
        }
        val reason = unready(team)
        if (reason != null) {
            player.message(reason)
            return
        }
        player.anim("climb_down")
        player.delay(1)
        if (player.assaultTeam != team || team.wave != null || unready(team) != null) {
            return
        }
        BarbarianAssault.start(team)
    }

    companion object {
        // "If none of the teammates leave or are kicked from the team, the next wave will start automatically after 30 seconds"
        private const val COUNTDOWN_TICKS = 50

        /**
         * "Without completing his tutorial, you will not be able to play" https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
         */
        fun trained(player: Player): Boolean {
            if (player["barbarian_assault_tutorial", 0] > AssaultTutorial.SECTIONS) {
                return true
            }
            player.message("You need to finish Captain Cain's training before you can go down there.") // TODO proper message
            return false
        }

        /**
         * Players can't take ammunition, runes, food or barbarian mixes, but ordinary potions are fine
         * https://oldschool.runescape.wiki/w/Transcript:Captain_Cain
         */
        fun allowed(player: Player): Boolean {
            player.message(refusal(player) ?: return true)
            return false
        }

        private fun refusal(player: Player): String? {
            val carried = player.inventory.items.asSequence() + player.equipment.items.asSequence()
            return carried.filter { it.isNotEmpty() }.firstNotNullOfOrNull { illegal(it) } ?: when {
                player.follower != null || player.beastOfBurden.items.any { it.isNotEmpty() } -> "The barbarians don't want you to take your follower in."
                else -> null
            }
        }

        private fun illegal(item: Item): String? = when {
            item.id.endsWith("_rune") -> "You can't enter the game with any runes - there are free ones in there."
            item.def["slot", EquipSlot.None] == EquipSlot.Ammo && item.id.contains("arrow") -> "You can't take arrows into a game - there are free ones in there."
            item.id == "logs" -> "You can't take your own logs with you - you have to use the ones the barbarians provide."
            item.id.contains("_mix_") || item.id.startsWith("leaping_") -> "You can't enter the game with any brutal potions or ingredients; the Healer will cure you."
            item.def.options.contains("Eat") -> "You can't enter the game with any food; the Healer will cure you."
            else -> null
        }

        /**
         * @return why the [team] can't start their wave
         */
        fun unready(team: AssaultTeam): String? {
            // TODO proper messages
            if (!team.full) {
                return "You need ${AssaultTeam.size} players in your team to start the wave."
            }
            if (AssaultTeam.size >= AssaultTeam.ROLES.size && team.missing.isNotEmpty()) {
                val missing = team.missing.first().toTitleCase()
                return "Your team still needs${missing.an()} $missing."
            }
            for (member in team.members) {
                val role = team.roles[member] ?: return "${member.name} needs to choose a role."
                if (member.tile !in Areas["barbarian_assault_room_${team.room}"] && !team.quickStart) {
                    return "${member.name} isn't in the room."
                }
                val reason = unready(member, role) ?: continue
                member.message(refusal(member) ?: return reason)
                return reason
            }
            return null
        }

        /**
         * @return why [player] can't be taken into the arena
         */
        fun unready(player: Player, role: String): String? {
            // Whatever they are in the middle of, such as a teleport, would finish in the arena
            if (player.delayed || player.queue.contains(ActionPriority.Strong)) {
                return "${player.name} is busy at the moment."
            }
            // Closing any of these gives back items which haven't been checked
            if (player.menu == "trade_main" || player.menu == "trade_confirm" || player.menu == "price_checker") {
                return "${player.name} is busy at the moment."
            }
            if (refusal(player) != null) {
                return "${player.name} is carrying something which can't be taken into the arena."
            }
            // The horn and bag, and the cape which the role's icon takes the place of
            val spaces = 1 + (if (role == "collector") 1 else 0) + (if (player.equipped(EquipSlot.Cape).isNotEmpty()) 1 else 0)
            if (player.inventory.spaces < spaces) {
                return "${player.name} doesn't have enough inventory space."
            }
            return null
        }

        fun countdown(team: AssaultTeam) {
            for (member in team.members) {
                member.open("barbarian_assault_countdown")
            }
            team.leader["barbarian_assault_countdown_ticks"] = COUNTDOWN_TICKS
            team.leader.softTimers.start("barbarian_assault_countdown")
        }
    }
}
