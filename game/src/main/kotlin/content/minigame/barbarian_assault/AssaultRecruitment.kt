package content.minigame.barbarian_assault

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasMenuOpen
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue

/**
 * Putting a team together with a scroll
 * https://runescape.wiki/w/Barbarian_Assault/Basics?oldid=4802958#Recruiting
 */
class AssaultRecruitment : Script {
    init {
        objectOperate("Take-from", "barbarian_assault_scroll_table") {
            // "You can get a Queen book from the table in the tenth wave recruitment room"
            // https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
            val books = room(this) == PenanceWave.QUEEN_WAVE && !ownsItem("queen_help_book")
            if (books && choice(listOf("Recruitment scroll", "Queen help book")) == 2) {
                take(this, "queen_help_book")
                return@objectOperate
            }
            if (inventory.contains("scroll_barbarian_assault")) {
                message("You already have a recruitment scroll.") // TODO proper message
                return@objectOperate
            }
            // https://youtu.be/bFw2os1aRvk?t=127
            if (books || choice(listOf("Yes", "No"), "Take a recruitment scroll?") == 1) {
                take(this, "scroll_barbarian_assault")
            }
        }

        itemOption("Read", "scroll_barbarian_assault") {
            val team = assaultTeam
            if (team == null || team.leader != this) {
                message("Use the scroll on other players to recruit them.") // TODO proper message
                return@itemOption
            }
            if (team.wave != null) {
                message(NOT_HERE)
                return@itemOption
            }
            open("barbarian_assault_leader")
        }

        itemOption("Write-Role", "scroll_barbarian_assault") {
            writeRole(this)
        }

        itemOption("Clear", "scroll_barbarian_assault") {
            val team = assaultTeam ?: return@itemOption
            if (team.leader == this && team.wave == null) {
                disband(team)
            }
        }

        itemOnPlayerOperate("scroll_barbarian_assault") { (target) ->
            recruit(this, target)
        }

        interfaceOpened("barbarian_assault_leader") {
            refreshLeader(assaultTeam ?: return@interfaceOpened)
        }

        interfaceOption("Remove Player", "barbarian_assault_leader:remove_*") {
            val team = led(this) ?: return@interfaceOption
            val index = it.component.removePrefix("remove_").toInt() - 1
            val member = team.members.getOrNull(index) ?: return@interfaceOption
            member.message("You have been removed from the team.") // TODO proper message
            leave(member)
            message("You removed the person from the team.") // https://youtu.be/Q_auOReO_2Y?t=162
        }

        interfaceOption("Accept", "barbarian_assault_leader:accept*") {
            join(led(this) ?: return@interfaceOption)
        }

        interfaceOption("Decline", "barbarian_assault_leader:decline*") {
            val team = led(this) ?: return@interfaceOption
            team.recruit?.message("Your application has been declined.") // https://youtu.be/bFw2os1aRvk?t=254
            decline(team)
        }

        interfaceClosed("barbarian_assault_leader") {
            val team = led(this) ?: return@interfaceClosed
            // https://youtu.be/6r_1oR4SFFY?t=9
            team.recruit?.message("The player recruiting you exited their interface.")
            decline(team)
        }

        for (role in AssaultTeam.ROLES) {
            interfaceOption(role.toTitleCase(), "barbarian_assault_recruit:$role*") {
                choose(this, role)
            }
        }

        interfaceOption("Accept", "barbarian_assault_recruit:accept*") {
            val team = offered(this) ?: return@interfaceOption
            if (team.recruitRole == null) {
                message("You need to select a role first.") // TODO proper message
                return@interfaceOption
            }
            team.recruitAccepted = true
            interfaces.sendVisibility("barbarian_assault_recruit", "waiting_box", true)
            interfaces.sendText("barbarian_assault_recruit", "waiting", "Waiting for player 1 to accept...")
        }

        interfaceOption("Decline", "barbarian_assault_recruit:decline*") {
            val team = offered(this) ?: return@interfaceOption
            team.leader.message("The applicant declined your offer.") // https://youtu.be/bMMjy8vOPEk?t=549
            decline(team)
        }

        interfaceClosed("barbarian_assault_recruit") {
            decline(offered(this) ?: return@interfaceClosed)
        }
    }

    private fun take(player: Player, item: String) {
        if (!player.inventory.add(item)) {
            player.inventoryFull()
            return
        }
        player.anim("take")
    }

    private suspend fun writeRole(player: Player) {
        val team = player.assaultTeam ?: create(player) ?: return
        if (team.wave != null) {
            player.message(NOT_HERE)
            return
        }
        if (team.leader != player) {
            return
        }
        val role = AssaultTeam.ROLES[player.choice(AssaultTeam.ROLES.map { it.toTitleCase() }, "Which role would you like?") - 1]
        if (player.assaultTeam != team || team.wave != null) {
            return
        }
        if (!team.available(role, player)) {
            player.message("Your team still needs someone for each of the other roles.") // TODO proper message
            return
        }
        team.roles[player] = role
        update(team)
        player.message("You've set your role to ${role.toTitleCase()}.") // https://youtu.be/Q_auOReO_2Y?t=162
        if (team.bots != null || team.full || !AssaultBots.enabled) {
            return
        }
        val bots = AssaultBots.ask(player)
        if (team.leader != player || player.assaultTeam != team || team.wave != null) {
            return
        }
        team.bots = bots
        if (bots) {
            player.message("Bots are on their way. Use the scroll on them to recruit them.")
            AssaultBots.watch(team)
        } else {
            player.message("You're waiting for other players. Clear the scroll and start again to change your mind.")
        }
    }

    private fun create(player: Player): AssaultTeam? {
        val room = room(player)
        if (room == null) {
            player.message(NOT_HERE)
            return null
        }
        val team = AssaultTeam(player, room)
        player["barbarian_assault_team"] = team
        return team
    }

    private fun recruit(player: Player, target: Player) {
        val team = player.assaultTeam ?: create(player) ?: return
        if (team.wave != null) {
            player.message(NOT_HERE)
            return
        }
        // TODO proper messages
        if (team.leader != player) {
            player.message("Only the leader of your team can recruit players.")
            return
        }
        // "To kick a player from the team, use the scroll on them, then click the red X next to their name"
        if (target in team.members) {
            player.open("barbarian_assault_leader")
            return
        }
        when {
            team.full -> player.message("Your team is already full.")
            room(target) != team.room -> player.message("${target.name} isn't in the room.")
            target.assaultTeam != null -> player.message("${target.name} is already in a team.")
            // https://oldschool.runescape.wiki/w/Transcript:Barbarian_Assault_tutorial
            !target["accept_aid", true] -> player.message("${target.name} isn't accepting aid at the moment.")
            target.hasMenuOpen() -> player.message("${target.name} is busy at the moment.")
            else -> {
                // Opened first as reopening it closes the last one, which withdraws an offer
                player.open("barbarian_assault_leader")
                team.recruit = target
                team.recruitRole = null
                team.recruitAccepted = false
                target["barbarian_assault_offer"] = team
                target.open("barbarian_assault_recruit")
                update(team)
            }
        }
    }

    private fun choose(player: Player, role: String) {
        val team = offered(player) ?: return
        if (team.recruitAccepted) {
            return
        }
        if (!team.available(role, player)) {
            player.message("The team doesn't need another ${role.toTitleCase()}.") // TODO proper message
            return
        }
        team.recruitRole = role
        team.leader.message("The applicant has chosen a role.") // https://youtu.be/8YSMMo0_0Tw?t=54
        update(team)
    }

    private fun join(team: AssaultTeam) {
        val recruit = team.recruit ?: return
        val role = team.recruitRole
        if (!team.recruitAccepted || role == null) {
            team.leader.message("The other player hasn't confirmed their role yet.") // https://youtu.be/Q_auOReO_2Y?t=114
            return
        }
        clearOffer(team)
        if (team.full || team.wave != null || recruit.assaultTeam != null || room(recruit) != team.room || !team.available(role, recruit)) {
            recruit.close("barbarian_assault_recruit")
            return
        }
        team.members.add(recruit)
        team.roles[recruit] = role
        recruit["barbarian_assault_team"] = team
        recruit.close("barbarian_assault_recruit")
        recruit.message("Your application has been accepted.") // https://youtu.be/6r_1oR4SFFY?t=288
        update(team)
    }

    private fun decline(team: AssaultTeam) {
        val recruit = team.recruit ?: return
        clearOffer(team)
        recruit.close("barbarian_assault_recruit")
        update(team)
    }

    private fun led(player: Player): AssaultTeam? = player.assaultTeam?.takeIf { it.leader == player && it.wave == null }

    private fun offered(player: Player): AssaultTeam? = player.get<AssaultTeam>("barbarian_assault_offer")?.takeIf { it.recruit == player }

    companion object {
        private const val NOT_HERE = "You can't use the scroll in here." // https://youtu.be/Q_auOReO_2Y?t=483

        fun room(player: Player): Int? = (1..10).firstOrNull { player.tile in Areas["barbarian_assault_room_$it"] }

        private fun clearOffer(team: AssaultTeam) {
            team.recruit?.clear("barbarian_assault_offer")
            team.recruit = null
            team.recruitRole = null
            team.recruitAccepted = false
        }

        /**
         * A scroll belongs to whoever wrote it, so without them there is no team
         */
        fun leave(player: Player) {
            val offer: AssaultTeam? = player["barbarian_assault_offer"]
            if (offer != null && offer.recruit == player) {
                clearOffer(offer)
                player.close("barbarian_assault_recruit")
                update(offer)
            }
            val team = player.assaultTeam ?: return
            if (team.leader == player && !(team.quickStart && team.members.size > 1)) {
                disband(team)
                return
            }
            remove(team, player)
            if (team.leader == player) {
                // "The randomly selected leader can fill that spot or clear the team"
                team.leader = AssaultTeam.leader(team.members)
                AssaultBots.watch(team)
            }
            if (team.leader.softTimers.contains("barbarian_assault_countdown")) {
                team.leader.softTimers.stop("barbarian_assault_countdown")
                team.message("-- Next wave no longer starting.") // https://youtu.be/eI22SW7pKlM?t=1536
                team.leader.queue("barbarian_assault_member_left") {
                    // https://youtu.be/EgpCfOAtDVY?t=195
                    statement("One of your team members is no longer present, so the next wave will no longer start automatically.")
                }
            } else {
                team.message("${player.name} has left the team.") // TODO proper message
            }
            update(team)
        }

        private fun remove(team: AssaultTeam, player: Player) {
            player.softTimers.stop("barbarian_assault_countdown")
            player.close("barbarian_assault_countdown")
            player.close("barbarian_assault_team")
            team.members.remove(player)
            team.roles.remove(player)
            player.clear("barbarian_assault_team")
        }

        private fun disband(team: AssaultTeam) {
            val recruit = team.recruit
            clearOffer(team)
            recruit?.close("barbarian_assault_recruit")
            recruit?.message("Your recruiter exited the room.") // https://youtu.be/HgN2otGXhdQ?t=68
            // https://youtu.be/EgpCfOAtDVY?t=423
            for (member in team.members) {
                if (member != team.leader) {
                    member.message("Your leader has left the room and therefore cleared the team!")
                }
            }
            for (member in team.members.toList()) {
                remove(team, member)
                member.close("barbarian_assault_leader")
            }
        }

        /**
         * The "Current team" shown to everyone waiting in the room: https://youtu.be/EgpCfOAtDVY?t=195
         */
        fun showOverlay(team: AssaultTeam) {
            if (team.wave != null || team.leader.softTimers.contains("barbarian_assault_countdown")) {
                return
            }
            for (player in team.members) {
                player.open("barbarian_assault_team")
                for (index in 1..5) {
                    player.interfaces.sendText("barbarian_assault_team", "member_$index", team.members.getOrNull(index - 1)?.name ?: "-----")
                }
            }
        }

        private fun update(team: AssaultTeam) {
            showOverlay(team)
            if (team.leader.hasOpen("barbarian_assault_leader")) {
                refreshLeader(team)
            }
            val recruit = team.recruit ?: return
            val id = "barbarian_assault_recruit"
            showTeam(recruit, id, team)
            recruit.interfaces.sendText(id, "title", team.leader.name)
            recruit.interfaces.sendText(id, "current_role", team.recruitRole?.toTitleCase() ?: "None")
            recruit.interfaces.sendVisibility(id, "waiting_box", team.recruitAccepted)
            for (role in AssaultTeam.ROLES) {
                recruit.interfaces.sendVisibility(id, "${role}_chosen", role == team.recruitRole)
            }
        }

        private fun refreshLeader(team: AssaultTeam) {
            val leader = team.leader
            val id = "barbarian_assault_leader"
            showTeam(leader, id, team)
            val recruit = team.recruit
            val role = team.recruitRole
            leader.interfaces.sendText(id, "title", leader.name)
            leader.interfaces.sendText(id, "recruit", if (recruit == null) "" else "${recruit.name} selected role:")
            leader.interfaces.sendText(id, "role", if (recruit == null) "" else role?.toTitleCase() ?: "Waiting ...")
            leader.interfaces.sendText(
                id,
                "level",
                if (recruit == null) {
                    ""
                } else if (role == null) {
                    "Waiting ..."
                } else {
                    recruit.assaultLevel(role).toString()
                },
            )
            for (component in listOf("level_title", "accept", "accept_icon", "decline", "decline_icon")) {
                leader.interfaces.sendVisibility(id, component, recruit != null)
            }
            for (index in 2..5) {
                leader.interfaces.sendVisibility(id, "remove_$index", team.members.size >= index)
            }
        }

        private fun showTeam(player: Player, id: String, team: AssaultTeam) {
            for (index in 1..5) {
                val member = team.members.getOrNull(index - 1)
                player["barbarian_assault_member_$index"] = member?.name ?: ""
                player.interfaces.sendText(id, "role_$index", team.roles[member]?.toTitleCase() ?: "none set")
                player.interfaces.sendText(id, "wave_$index", (member?.get("barbarian_assault_wave", 1) ?: 0).toString())
            }
        }
    }
}
