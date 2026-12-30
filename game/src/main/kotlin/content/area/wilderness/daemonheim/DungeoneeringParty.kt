package content.area.wilderness.daemonheim

import content.entity.player.bank.BankDeposit
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.world.music.playTrack
import content.quest.clearInstance
import content.quest.joinInstance
import content.quest.openTabs
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonMusic
import content.skill.dungeoneering.dungeonMap
import content.skill.summoning.pet.dismissPet
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.queue.longQueue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Tile

class DungeoneeringParty : Script {

    init {
        entered("daemonheim_castle_exit") {
            refreshDetails()
        }

        exited("daemonheim_castle_exit") {
            refreshDetails()
        }

        exited("daemonheim_castle") {
            if (!inDungeoneering) {
                leave(this)
                close("dungeoneering_party")
            }
        }

        interfaceOpened("dungeoneering_party") {
            set("quest_tab", "party_organiser")
            refreshDetails()
        }

        interfaceClosed("dungeoneering_party") {
            clear("quest_tab")
            refreshDetails()
        }

        interfaceOption("Close", "dungeoneering_party:close") {
            open("quest_journals")
        }

        /*
            Party controls
         */

        interfaceOption("Form-party", "dungeoneering_party:form_party") {
            if (inParty(this)) {
                return@interfaceOption
            }
            setLeader(this)
        }

        interfaceOption("Leave-party", "dungeoneering_party:leave_party,dungeoneering_party:leave_party_button") {
            if (!inParty(this)) {
                return@interfaceOption
            }
            if (inDungeoneering) {
                // https://youtu.be/tg1Kf4iAkN4?t=259
                statement("Warning: If you leave the dungeon, you will not be able to return to it!")
                choice("Leave the dungeon for good?") {
                    option("Yes.") {
                        leave(this)
                    }
                    option("No.")
                }
            } else {
                leave(this)
            }
        }

        interfaceOption("Leave", "dungeon_complete:readybutton_player*") {
            val button = it.component.removePrefix("readybutton_player").toInt()
            val index = dungeonMembers.indexOf(this) + 1
            if (index != button) {
                return@interfaceOption
            }
            if (!inParty(this)) {
                return@interfaceOption
            }
            val leader = dungeonLeader ?: return@interfaceOption
            if (leader["dungeon_next_timer", 0] <= 5) {
                // https://youtu.be/zsSofNiDfnw?t=231
                message("It's too late to do that: the next dungeon is about to start.")
                return@interfaceOption
            }
            choice("Leave the dungeon permanently?") {
                // https://youtu.be/nA8QMzwGiYc?t=892
                option("Yes.") {
                    for (member in dungeonMembers) {
                        member["rand_ready_state_player$button"] = "left"
                    }
                    leave(this)
                }
                option("No.")
            }
        }

        objectOperate("Climb-up", "rand_frzn_portal_exit_up") {
            if (!inParty(this)) {
                return@objectOperate
            }
            choice("Leave the dungeon permanently?") {
                // TODO proper message
                option("Yes") {
                    leave(this)
                }
                option("No")
            }
        }

        playerDespawn {
            if (inDungeoneering && logout(this)) {
                return@playerDespawn
            }
            leave(this)
        }

        playerSpawn {
            if (inDungeoneering && !rejoin(this)) {
                // Dungeon no longer exists
                leaveDungeon(this, last = true)
            }
        }

        /*
            Dungeon settings
         */

        interfaceOption("Change-floor", "dungeoneering_party:change_floor") {
            if (!inParty(this)) {
                message("You must be in a party to do that.")
                return@interfaceOption
            }
            open("dungeon_floor")
        }

        interfaceOption("Change-complexity", "dungeoneering_party:change_complexity") {
            if (!inParty(this)) {
                message("You must be in a party to do that.")
                return@interfaceOption
            }
            open("dungeon_complexity")
        }

        interfaceOption("Toggle", "dungeoneering_party:guide_mode") {
            if (!inParty(this)) {
                message("You must be in a party to do that.")
                return@interfaceOption
            }
            if (this != dungeonLeader) {
                message("<red_orange>Only the party leader can change the guide mode.")
                return@interfaceOption
            }
            if (inDungeoneering) {
                message("<red_orange>You cannot change the guide mode once the dungeon has started.")
                return@interfaceOption
            }
            val guideMode = toggle("dungeoneering_guide_mode")
            for (member in dungeonMembers) {
                member.interfaces.sendVisibility("dungeoneering_party", "guide_mode_selected", guideMode)
            }
        }

        interfaceOption("Reset", "dungeoneering_party:reset") {
            if (get("dungeoneering_current_progress", 0) == 0) {
                message("You must have completed at least one floor to reset your progress.")
                return@interfaceOption
            }
            statement("<maroon>Are you sure you want to reset your dungeon progress? Your previous progress will be set to the number of floors you have completed and all floors will be marked as incomplete. This cannot be undone.")
            choice {
                option("Yes, reset my progress.") {
                    set("dungeoneering_previous_progress", get("dungeoneering_current_progress", 0))
                    set("dungeoneering_current_progress", 0)
                    for (i in 1..60) {
                        clear("dungeon_floor_${i}_complete")
                    }
                    message("Your dungeon progress have been reset.")
                }
                option("No, don't reset my progress.")
            }
        }

        /*
            Member controls
         */

        interfaceOption("Toggle-shared-xp", "dungeoneering_party:xp_*") {
            val index = it.component.removePrefix("xp_").toInt()
            val member = dungeonMembers.getOrNull(index) ?: return@interfaceOption
            if (name != member.name) {
                message("You can only change your own shared XP settings.")
                return@interfaceOption
            }
            val disabled = toggle("dungeoneering_disable_xp_share")
            message("Your shared XP is set to ${if (disabled) "OFF" else "ON"}. You will ${if (disabled) "not gain" else "gain a share of the"} XP for skill tasks you could have completed that are performed by other party members.")
            for (member in dungeonMembers) {
                member["dungeoneering_member_disabled_xp_share_$index"] = disabled
            }
        }

        interfaceOption("Inspect", "dungeoneering_party:member_*") {
            message("You must be in a dungeon to do that.")
        }

        interfaceOption("Kick", "dungeoneering_party:member_*") {
            val index = it.component.removePrefix("member_").toInt()
            val member = dungeonMembers.getOrNull(index) ?: return@interfaceOption
            if (name == member.name) {
                message("You can't kick yourself form a party!")
                return@interfaceOption
            }
            if (this != dungeonLeader && dungeonMembers.size == 2) {
                message("A vote to kick in a 2-player party cannot succeed.")
                return@interfaceOption
            }
            // https://www.youtube.com/watch?v=qVgiDxAIal4
            // TODO kick vote
            member.message("You were kicked from the party.")
            leave(member)
        }

        interfaceOption("Promote", "dungeoneering_party:member_*") {
            val leader = dungeonLeader ?: return@interfaceOption
            val index = it.component.removePrefix("member_").toInt()
            val member = dungeonMembers.getOrNull(index) ?: return@interfaceOption
            if (name != leader.name) {
                message("Only the party leader can promote members.")
                return@interfaceOption
            }
            if (name == member.name) { // Promote self
                message("You can't promote the party leader.")
                return@interfaceOption
            }
            statement("Are you sure you want to promote ${member.name}? They will become the party leader if you do.")
            choice("Promote ${member.name} to party leader?") {
                option("Yes.") {
                    promote(this, member, leave = false)
                }
                option("No.")
            }
        }
    }

    companion object {
        private const val ID = "dungeoneering_party"
        private const val GREEN = 0x007800
        private const val RED = 0x780000

        /**
         * Minutes a dungeon is kept after everyone has logged out
         */
        const val REJOIN_MINUTES = 30

        private class Rejoin(val dungeon: DungeonMap, val key: Long, val variables: Map<String, Any>)

        private val loggedOut = mutableMapOf<String, Rejoin>()

        /**
         * Dungeon progress which isn't saved but is needed to carry on after logging back in.
         * Party membership is excluded as it's rebuilt from whoever is still in the dungeon.
         */
        private fun rejoinVariable(key: String) = when {
            key == "dungeoneering_party_leader" || key.startsWith("dungeoneering_member_") -> false
            key.startsWith("dungeon") || key.startsWith("rand_") -> true
            else -> key == "in_multi_combat" || key == "show_daemonheim_map"
        }

        /**
         * Keep [player]'s place in the dungeon so they can log back into it
         */
        private fun logout(player: Player): Boolean {
            val dungeon = player.dungeonMap ?: return false
            val key: Long = player["instance_key"] ?: return false
            loggedOut.values.removeIf { !Instances.valid(it.dungeon.region, it.key) }
            val temp = (player.variables as PlayerVariables).temp
            loggedOut[player.accountName] = Rejoin(dungeon, key, temp.filterKeys(::rejoinVariable))
            dungeon.players.remove(player.index)
            val others = player.dungeonMembers.filter { it != player }
            if (player.dungeonLeader == player && others.isNotEmpty()) {
                promote(player, others.first(), leave = true)
            }
            for (member in others) {
                member.message("${player.name} has logged out.")
                member.refreshDetails()
            }
            return true
        }

        /**
         * Return [player] to the dungeon they logged out of, if it's still around
         */
        private fun rejoin(player: Player): Boolean {
            val rejoin = loggedOut.remove(player.accountName) ?: return false
            val dungeon = rejoin.dungeon
            if (dungeon.ended || !Instances.valid(dungeon.region, rejoin.key)) {
                return false
            }
            if (dungeon.room(player.tile) == null) {
                // Logged out before being moved to the next floor
                return false
            }
            for ((key, value) in rejoin.variables) {
                player[key] = value
            }
            player.joinInstance(dungeon.region)
            dungeon.players.add(player.index)
            player.open("dungeoneering_spellbook")
            player.open("rand_overlay")
            player.playTrack(DungeonMusic.ambientTrack(dungeon.theme))
            player.strongQueue("dungeon_rejoin") {
                rejoinParty(player, dungeon)
            }
            return true
        }

        private fun rejoinParty(player: Player, dungeon: DungeonMap) {
            val leader = dungeon.members.firstOrNull { it != player && it.dungeonMap === dungeon }?.dungeonLeader
            if (leader == null) {
                // Solo or first back
                player["dungeoneering_party_leader"] = player.name
                player.dungeonMembers = listOf(player)
            } else {
                player["dungeoneering_party_leader"] = leader.name
                val members = leader.dungeonMembers
                leader.dungeonMembers = if (player in members) members else members + player
                for (member in leader.dungeonMembers) {
                    if (member != player) {
                        member.message("${player.name} has logged back in.")
                        member.refreshDetails()
                    }
                }
            }
            player.refreshDetails()
        }

        fun inParty(player: Player) = player.dungeonLeader != null

        val Player.dungeonLeader: Player?
            get() {
                val name: String = get("dungeoneering_party_leader") ?: return null
                if (name == this.name) {
                    return this
                }
                return Players.find(name)
            }

        val Player.inDungeoneering: Boolean
            get() {
                return get("in_dungeoneering", false)
            }

        var Player.dungeonMembers: List<Player>
            get() {
                val leader = dungeonLeader ?: return listOf(this)
                return (0 until 5).mapNotNull { i ->
                    val name = leader.get<String>("dungeoneering_member_$i")
                    name?.let { Players.find(it) }
                }
            }
            set(value) {
                val leader = dungeonLeader ?: return
                for (i in 0 until 5) {
                    val member = value.getOrNull(i)
                    setMember(leader, member, i)
                }
            }

        fun join(player: Player, leader: Player) {
            val members = leader.dungeonMembers
            val index = (0 until 5).firstOrNull { members.getOrNull(it) == null }
            if (index == null) {
                // TODO party full proper message
                return
            }
            if (leader["rand_invite_complexity", 1] > player["dungeoneering_complexity", 1]) {
                player.message("That parties options are too advanced.")
                return
            }
            if (leader["rand_invite_floor", 1] > player["dungeoneering_current_progress", 1]) {
                player.message("That parties options are too advanced.")
                return
            }
            setMember(leader, player, index)
            for (member in leader.dungeonMembers) {
                setMember(member, player, index)
                member.message("${player.name} has joined the party.")
                member.sendMembers()
            }
            player["dungeoneering_party_leader"] = leader.name
            player["dungeoneering_party_floor"] = leader["dungeoneering_party_floor", 1]
            player["dungeoneering_party_complexity"] = leader["dungeoneering_party_complexity", 1]
            player.refreshDetails()
        }

        fun clear(player: Player) {
            stow(player, player.inventory)
            stow(player, player.equipment)
            stow(player, player.beastOfBurden)

            player.clearMinimap()
            player.openTabs(Tab.Options)
            player.closeInterfaces()
            player.inventory.clear()
            player.dismissPet()
            player.equipment.clear()
            player.queue.clear()
            player.levels.clear()
            player.close("rand_overlay")
            player.clear("show_daemonheim_map")
            player.clear("dungeoneering_party_size")
            player.clear("dungeon_deaths")
            player.clear("in_dungeoneering")
            player.clear("in_multi_combat")
            player.clear("dungeon_reward_given")
            player.clearWalkTrigger()
        }

        /**
         * Bank any items that were somehow smuggled into dungeoneering rather than delete
         */
        private fun stow(player: Player, inventory: Inventory) {
            val items = inventory.items.filter { !it.def.contains(Params.DUNGEONEERING) && !it.id.startsWith("ring_of_kinship") }
            if (items.isEmpty()) {
                return
            }
            for (item in items) {
                BankDeposit.deposit(player, inventory, item, item.amount, check = false)
            }
        }

        private fun leaveDungeon(player: Player, last: Boolean) {
            if (!last) {
                val currentClass = player["kinship_class", "none"]
                val kinship = if (currentClass == "none") "ring_of_kinship" else "ring_of_kinship_$currentClass"
                dropAll(player.inventory, player.tile, kinship)
                dropAll(player.equipment, player.tile, kinship)
            }
            val hasParty = player.interfaces.contains("dungeoneering_party")
            clear(player)
            player.longQueue("dungeon_exit") {
                player.tele(3460, 3721, 1)
                if (player["dungeoneering_stored_kinship", false]) {
                    player.clear("dungeoneering_stored_kinship")
                    player.inventory.add("ring_of_kinship")
                }
                player.open(player["dungeoneering_stored_spellbook", "modern_spellbook"]) // TODO use area
                player.clear("dungeoneering_stored_spellbook")
                if (player["dungeoneering_guide_mode", false]) {
                    statement("You have left your dungeon and are now back in the Daemonheim castle. You can exit down by the broken railing to re-enter the lobby and find another party.")
                }
                if (hasParty) {
                    player.open("dungeoneering_party")
                    player.clear("had_party_open")
                }
                if (last) {
                    player.clearInstance()
                }
            }
        }

        private fun dropAll(inventory: Inventory, tile: Tile, kinship: String) {
            for (item in inventory.items) {
                if (item.isEmpty() || item.id == kinship || item.def.contains(Params.DUNGEONEERING_BOUND_AMMO) || item.def.contains(Params.DUNGEONEERING_BOUND_ITEM)) {
                    continue
                }
                FloorItems.add(tile, item.id, item.amount, revealTicks = FloorItems.IMMEDIATE)
            }
        }

        fun disband(player: Player) {
            for (member in player.dungeonMembers) {
                if (member.inDungeoneering) {
                    leaveDungeon(member, true)
                }
                player.dungeonMembers -= member
                member.refreshDetails()
            }
            clearLeader(player)
        }

        fun leave(player: Player) {
            val left = inParty(player)
            val leader = player.dungeonLeader
            val last = player == leader && player.dungeonMembers.size == 1
            if (player.inDungeoneering) {
                leaveDungeon(player, last)
            }
            if (left) {
                player.message("You leave the party.")
            }
            player.dungeonMembers -= player
            if (player == leader && player.dungeonMembers.isNotEmpty()) {
                promote(player, player.dungeonMembers.first(), leave = true)
            }
            for (member in player.dungeonMembers) {
                if (member != player) {
                    member.message("${player.name} has left the party.")
                }
                member.refreshDetails()
            }
            clearLeader(player)
        }

        private fun clearLeader(player: Player) {
            player.clear("dungeoneering_party_leader")
            //            player["dungeoneering_party_floor"] = 0
            //            player["dungeoneering_party_complexity"] = 0
            for (i in 0 until 5) {
                player.clear("dungeoneering_member_$i")
                player.clear("dungeoneering_member_disabled_xp_share_$i")
            }
            player.softTimers.clear("dungeon_continuation")
            player.softTimers.clear("dungeon_complete")
            player.clear("dungeon_next_timer")
            player.clear("dungeon_end_timer")
            player.refreshDetails()
        }

        private fun Player.refreshDetails() {
            val inParty = inParty(this)
            if (inParty) {
                interfaces.sendVisibility(ID, "no_options", false)
                interfaces.sendVisibility(ID, "form_party_group", false)
                if (dungeonLeader == this && !inDungeoneering) {
                    interfaces.sendVisibility(ID, "leave_party_leader", true)
                    interfaces.sendVisibility(ID, "invite_party_leader", true)
                    interfaces.sendVisibility(ID, "leave_party_member", false)
                    interfaces.sendColour(ID, "left_colour", RED)
                    interfaces.sendColour(ID, "right_colour", GREEN)
                    interfaces.sendVisibility(ID, "left_colour", true)
                    interfaces.sendVisibility(ID, "right_colour", true)
                } else {
                    interfaces.sendVisibility(ID, "leave_party_leader", false)
                    interfaces.sendVisibility(ID, "invite_party_leader", false)
                    interfaces.sendVisibility(ID, "leave_party_member", true)
                    interfaces.sendColour(ID, "left_colour", RED)
                    interfaces.sendColour(ID, "right_colour", RED)
                    interfaces.sendVisibility(ID, "left_colour", true)
                    interfaces.sendVisibility(ID, "right_colour", true)
                }
                sendVariable("dungeoneering_party_floor")
                sendVariable("dungeoneering_party_complexity")
            } else {
                if (tile in Areas["daemonheim_castle_exit"]) {
                    interfaces.sendVisibility(ID, "no_options", true)
                    interfaces.sendVisibility(ID, "form_party_group", false)
                    interfaces.sendVisibility(ID, "left_colour", false)
                    interfaces.sendVisibility(ID, "right_colour", false)
                } else {
                    interfaces.sendVisibility(ID, "no_options", false)
                    interfaces.sendVisibility(ID, "form_party_group", true)
                    interfaces.sendColour(ID, "left_colour", GREEN)
                    interfaces.sendColour(ID, "right_colour", GREEN)
                    interfaces.sendVisibility(ID, "left_colour", true)
                    interfaces.sendVisibility(ID, "right_colour", true)
                }
                interfaces.sendVisibility(ID, "leave_party_leader", false)
                interfaces.sendVisibility(ID, "invite_party_leader", false)
                interfaces.sendVisibility(ID, "leave_party_member", false)
                set("dungeoneering_party_floor", 0)
                set("dungeoneering_party_complexity", 0)
            }
            interfaces.sendVisibility(ID, "change_floor_disabled", !inParty)
            interfaces.sendVisibility(ID, "change_complexity_disabled", !inParty && !inDungeoneering)
            interfaces.sendVisibility(ID, "guide_mode_selected", dungeonLeader?.get("dungeoneering_guide_mode") ?: false)
            interfaces.sendVisibility(ID, "guide_mode_disabled", !inParty && dungeonLeader != this)
            interfaces.sendVisibility(ID, "reset_disabled", tile !in Areas["daemonheim"])
            sendVariable("dungeoneering_current_progress")
            sendVariable("dungeoneering_previous_progress")
            sendMembers()
        }

        private fun Player.sendMembers() {
            val members = dungeonMembers
            for (i in 0 until 5) {
                val member = members.getOrNull(i)
                setMember(this, member, i)
                interfaces.sendVisibility(ID, "member_$i", member != null)
                interfaces.sendVisibility(ID, "xp_$i", member != null)
            }
        }

        private fun setMember(player: Player, member: Player?, index: Int) {
            if (member == null) {
                player.clear("dungeoneering_member_$index")
                player.clear("dungeoneering_member_disabled_xp_share_$index")
                return
            }
            player["dungeoneering_member_$index"] = member.name
            player["dungeoneering_member_disabled_xp_share_$index"] = member["dungeoneering_disable_xp_share", false]
        }

        fun setLeader(player: Player) {
            player["dungeoneering_party_leader"] = player.name
            setMember(player, player, 0)
            player["dungeoneering_party_floor"] = DungeonFloor.maxFloor(player)
            player["dungeoneering_party_complexity"] = player["dungeoneering_complexity", 1]
            player.message("You have been set as the party leader.")
            player.refreshDetails()
        }

        fun promote(leader: Player, promote: Player, leave: Boolean = false) {
            val members = leader.dungeonMembers.toMutableList()
            if (members.size > 1) {
                members.remove(promote)
                members.add(0, promote)
            }
            if (leader.softTimers.contains("dungeon_continuation")) {
                promote["dungeon_next_timer"] = leader["dungeon_next_timer", 0]
                leader.softTimers.clear("dungeon_continuation")
                promote.softTimers.start("dungeon_continuation")
            }
            if (leader.softTimers.contains("dungeon_complete")) {
                promote["dungeon_end_timer"] = leader["dungeon_end_timer", 0]
                leader.softTimers.clear("dungeon_complete")
                promote.softTimers.start("dungeon_complete")
            }
            promote["dungeoneering_party_leader"] = promote.name
            promote.dungeonMembers = members
            for (member in members) {
                member["dungeoneering_party_leader"] = promote.name
                member.refreshDetails()
                if (!leave) {
                    member.message("${promote.name} has been promoted.")
                }
            }
        }
    }
}
