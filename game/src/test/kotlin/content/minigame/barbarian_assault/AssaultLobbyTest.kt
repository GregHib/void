package content.minigame.barbarian_assault

import WorldTest
import containsMessage
import dialogueContinue
import dialogueOption
import interfaceOption
import itemOnItem
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class AssaultLobbyTest : WorldTest() {

    private fun soldier(name: String, tile: Tile = room(1)): Player {
        val player = createPlayer(Tile(3200, 3200), name)
        player.tele(tile)
        player["barbarian_assault_tutorial"] = 11
        tick()
        return player
    }

    private fun room(number: Int) = Tables.tile("barbarian_assault_rooms.room_$number.inside")

    private fun Player.useOn(target: Player) {
        val slot = inventory.indexOf("scroll_barbarian_assault")
        closeInterfaces()
        mode = ItemOnPlayerInteract(target, "inventory:inventory", inventory[slot], slot, this)
        tick(3)
    }

    private fun writeRole(leader: Player, option: Int) {
        leader.inventory.add("scroll_barbarian_assault")
        leader.itemOption("Write-Role", "scroll_barbarian_assault")
        tick()
        leader.dialogueOption(option)
        tick()
    }

    private fun recruit(leader: Player, player: Player, role: String) {
        leader.useOn(player)
        assertTrue(player.hasOpen("barbarian_assault_recruit"))
        player.interfaceOption("barbarian_assault_recruit", role, role.replaceFirstChar { it.uppercase() })
        tick()
        player.interfaceOption("barbarian_assault_recruit", "accept", "Accept")
        tick()
        leader.interfaceOption("barbarian_assault_leader", "accept", "Accept")
        tick()
    }

    @Test
    fun `Recruits pick a role and both sides have to accept`() {
        val leader = soldier("leader")
        val recruit = soldier("recruit", room(1).addX(1))
        writeRole(leader, 1)
        val team = leader.assaultTeam!!
        assertEquals("attacker", team.roles[leader])
        leader.useOn(recruit)
        assertTrue(leader.hasOpen("barbarian_assault_leader"))
        assertTrue(recruit.hasOpen("barbarian_assault_recruit"))
        recruit.interfaceOption("barbarian_assault_recruit", "healer", "Healer")
        tick()
        leader.interfaceOption("barbarian_assault_leader", "accept", "Accept")
        tick()
        assertNull(recruit.assaultTeam)
        assertTrue(leader.containsMessage("The other player hasn't confirmed their role yet."))
        recruit.interfaceOption("barbarian_assault_recruit", "accept", "Accept")
        tick()
        leader.interfaceOption("barbarian_assault_leader", "accept", "Accept")
        tick()
        assertEquals(team, recruit.assaultTeam)
        assertEquals("healer", team.roles[recruit])
        assertTrue(recruit.containsMessage("Your application has been accepted."))
        assertFalse(recruit.hasOpen("barbarian_assault_recruit"))
    }

    @Test
    fun `Applicants are told when they're declined`() {
        val leader = soldier("leader")
        val recruit = soldier("recruit", room(1).addX(1))
        writeRole(leader, 1)
        leader.useOn(recruit)
        recruit.interfaceOption("barbarian_assault_recruit", "healer", "Healer")
        tick()
        assertTrue(leader.containsMessage("The applicant has chosen a role."))
        leader.interfaceOption("barbarian_assault_leader", "decline", "Decline")
        tick()
        assertTrue(recruit.containsMessage("Your application has been declined."))
        assertFalse(recruit.hasOpen("barbarian_assault_recruit"))
        assertNull(recruit.assaultTeam)
    }

    @Test
    fun `Scrolls are only taken from the table on saying so`() {
        val player = soldier("player")
        val table = room(1).toCuboid(8).firstNotNullOf { GameObjects.findOrNull(it, "barbarian_assault_scroll_table") }
        for ((option, count) in listOf("line2" to 0, "line1" to 1)) {
            player.objectOption(table, "Take-from")
            tickIf(20) { player.dialogue == null }
            player.dialogueOption(option)
            tick(2)
            assertEquals(count, player.inventory.count("scroll_barbarian_assault"))
        }
    }

    @Test
    fun `Every role has to be covered`() {
        val leader = soldier("leader")
        writeRole(leader, 1)
        val team = leader.assaultTeam!!
        val players = (1..4).map { soldier("recruit_$it", room(1).addX(it % 3 - 1)) }
        recruit(leader, players[0], "attacker")
        assertEquals("attacker", team.roles[players[0]])
        leader.useOn(players[1])
        players[1].interfaceOption("barbarian_assault_recruit", "attacker", "Attacker")
        tick()
        assertNull(team.recruitRole)
        players[1].interfaceOption("barbarian_assault_recruit", "decline", "Decline")
        tick()
        assertTrue(leader.containsMessage("The applicant declined your offer."))
        recruit(leader, players[1], "defender")
        recruit(leader, players[2], "healer")
        assertNotNull(AssaultRooms.unready(team))
        recruit(leader, players[3], "collector")
        assertEquals(5, team.members.size)
        assertNull(AssaultRooms.unready(team))
        players[3].inventory.add("fire_rune")
        assertNotNull(AssaultRooms.unready(team))
    }

    @Test
    fun `Removed players and leaders who walk out`() {
        val leader = soldier("leader")
        val recruit = soldier("recruit", room(1).addX(1))
        val other = soldier("other", room(1).addX(-1))
        writeRole(leader, 1)
        recruit(leader, recruit, "healer")
        recruit(leader, other, "defender")
        leader.open("barbarian_assault_leader")
        leader.interfaceOption("barbarian_assault_leader", "remove_2", "Remove Player")
        tick()
        assertNull(recruit.assaultTeam)
        assertEquals(2, leader.assaultTeam!!.members.size)
        leader.tele(3200, 3200)
        tick(2)
        assertNull(leader.assaultTeam)
        assertNull(other.assaultTeam)
        assertTrue(other.containsMessage("Your leader has left the room and therefore cleared the team!"))
    }

    @Test
    fun `Doors only open for waves which have been reached or with a ticket`() {
        val door = Tables.tile("barbarian_assault_rooms.room_3.inside")
        val outside = Tables.tile("barbarian_assault_rooms.room_3.outside")
        val player = soldier("player", outside)
        fun pass() {
            player.objectOption(GameObjects.find(door, "barbarian_assault_door_3"), "Pass")
            tick(5)
        }
        pass()
        assertEquals(outside, player.tile)
        player.inventory.add("barbarian_assault_ticket_wave_3", 2)
        pass()
        assertTrue(player.tile in Areas["barbarian_assault_room_3"])
        assertEquals(3, player["barbarian_assault_wave", 1])
        assertEquals(1, player.inventory.count("barbarian_assault_ticket_wave_3"))
        pass()
        assertEquals(outside, player.tile)
        player.inventory.add("lobster")
        pass()
        assertEquals(outside, player.tile)
        assertTrue(player.containsMessage("You can't enter the game with any food; the Healer will cure you."))
    }

    @Test
    fun `Quick start sets everyone to the lowest wave once each role is covered`() {
        val door = GameObjects.find(Tile(2605, 5276), "barbarian_assault_door_quick_start")
        val players = (0 until 5).map { soldier("quick_$it", Tile(2605, 5277)) }
        for ((index, player) in players.withIndex()) {
            player["barbarian_assault_wave"] = index + 2
            player.objectOption(door, "Pass")
            tick(3)
            player.dialogueContinue()
            tick()
            player.dialogueOption("line1")
            tick()
            player.dialogueOption("line${index + 1}")
            tick(5)
        }
        // Until the last one in is no longer busy with the door
        tick(5)
        assertTrue(players.all { it.penanceWave != null })
        assertTrue(players.all { it["barbarian_assault_wave", 0] == 2 })
        assertEquals(2, players.first().penanceWave!!.number)
        assertEquals(AssaultTeam.ROLES.toSet(), players.first().assaultTeam!!.roles.values.toSet())
    }

    @Test
    fun `Training has to be finished in order before going below`() {
        val captain = createNPC("captain_cain_barbarian_outpost", Tile(2534, 3568))
        val player = createPlayer(Tile(2534, 3569), "recruit")
        val ladder = GameObjects.find(Tile(2534, 3572), "barbarian_assault_lobby_ladder_down")
        player.objectOption(ladder, "Climb-down")
        tick(6)
        assertTrue(player.tile.y < 4000)
        player.npcOption(captain, "Tutorial")
        tick(4)
        assertTrue(player.containsMessage("You'd best introduce yourself first!"))
        player["barbarian_assault_tutorial"] = 1
        player.open("barbarian_assault_tutorial")
        player.interfaceOption("barbarian_assault_tutorial", "section_4", "Select")
        tick(2)
        assertEquals(1, player["barbarian_assault_tutorial", 0])
        for (section in 1..10) {
            assertTrue(player.hasOpen("barbarian_assault_tutorial")) { "section $section" }
            player.interfaceOption("barbarian_assault_tutorial", "section_$section", "Select")
            var limit = 400
            while (player["barbarian_assault_tutorial", 0] == section && limit-- > 0) {
                tick()
                if (player.dialogue?.contains("multi") == true) {
                    player.dialogueOption("line1")
                } else if (player.dialogue != null) {
                    player.dialogueContinue()
                }
            }
            tick(3)
            assertEquals(section + 1, player["barbarian_assault_tutorial", 0])
            assertEquals(2534, player.tile.x)
        }
        assertTrue(player.inventory.contains("queen_help_book"))
        player.tele(2535, 3572)
        tick()
        player.objectOption(ladder, "Climb-down")
        tick(4)
        assertTrue(player.tile in Areas["barbarian_assault_lobby"])
    }

    @Test
    fun `Changing wave gives a ticket back to it`() {
        val connad = createNPC("commander_connad_barbarian_outpost", Tile(2536, 3577))
        val player = soldier("player", Tile(2536, 3576))
        player["barbarian_assault_wave"] = 6
        player.npcOption(connad, "Talk-to")
        tick(2)
        player.dialogueContinue(4)
        player.dialogueOption("line4")
        tick()
        player.dialogueContinue(3)
        player.dialogueOption("line1")
        tick()
        player.dialogueContinue(2)
        assertEquals(1, player["barbarian_assault_wave", 1])
        assertEquals(1, player.inventory.count("barbarian_assault_ticket_wave_6"))
    }

    @Test
    fun `Armour takes points from every role and uses up a queen kill`() {
        val player = soldier("player", Tile(2536, 3576))
        for (role in AssaultTeam.ROLES) {
            player["barbarian_assault_${role}_points"] = 400
        }
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "fighter_torso", "Buy")
        tick()
        assertFalse(player.inventory.contains("fighter_torso"))
        player["penance_queen_killed"] = true
        player.interfaceOption("barbarian_assault_rewards", "fighter_torso", "Buy")
        tick()
        assertTrue(player.inventory.contains("fighter_torso"))
        assertFalse(player["penance_queen_killed", false])
        assertTrue(AssaultTeam.ROLES.all { AssaultScore.points(player, it) == 25 })
        player.interfaceOption("barbarian_assault_rewards", "runner_boots", "Buy")
        tick()
        assertFalse(player.inventory.contains("runner_boots"))
    }

    @Test
    fun `Levels cost more each time and unlock the master horn`() {
        val player = soldier("player", Tile(2536, 3576))
        player["barbarian_assault_healer_points"] = 500
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "healer_level", "Buy")
        tick()
        assertEquals(2, player.assaultLevel("healer"))
        assertEquals(300, AssaultScore.points(player, "healer"))
        player.interfaceOption("barbarian_assault_rewards", "healer_level", "Buy")
        player.interfaceOption("barbarian_assault_rewards", "healer_level", "Buy")
        tick()
        assertEquals(3, player.assaultLevel("healer"))
        player.interfaceOption("barbarian_assault_rewards", "penance_horn", "Buy")
        tick()
        player.dialogueContinue()
        player.dialogueOption("line2")
        tick()
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "penance_horn", "Buy")
        player.interfaceOption("barbarian_assault_rewards", "penance_master_horn", "Buy")
        tick()
        assertEquals(1, player.inventory.count("penance_horn"))
        player["barbarian_assault_healer_level"] = 5
        player.interfaceOption("barbarian_assault_rewards", "penance_master_horn", "Buy")
        tick()
        assertTrue(player.inventory.contains("penance_master_horn"))
        assertFalse(player.inventory.contains("penance_horn"))
    }

    @Test
    fun `Gambles take points from one role`() {
        val player = soldier("player", Tile(2536, 3576))
        setRandom(Random(4))
        player["barbarian_assault_collector_points"] = 35
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "gamble_high", "Buy")
        tick()
        player.dialogueOption("line1")
        tick()
        assertTrue(player.inventory.isEmpty())
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "gamble_high", "Buy")
        tick()
        player.dialogueOption("line3")
        tick()
        assertEquals(5, AssaultScore.points(player, "collector"))
        assertFalse(player.inventory.isEmpty())
    }

    @Test
    fun `Paint is unlocked once and comes off with a cleaning cloth`() {
        val player = soldier("player", Tile(2536, 3576))
        player["barbarian_assault_attacker_points"] = 60
        player.inventory.add("abyssal_whip")
        player.open("barbarian_assault_rewards")
        player.interfaceOption("barbarian_assault_rewards", "paint_blue", "Buy")
        tick()
        player.dialogueOption("line1")
        tick()
        assertEquals(10, AssaultScore.points(player, "attacker"))
        player.dialogueContinue()
        tick()
        assertTrue(player.hasOpen("barbarian_assault_rewards"))
        player.interfaceOption("barbarian_assault_rewards", "paint_blue", "Buy")
        tick()
        player.dialogueOption("line2")
        tick()
        assertTrue(player.inventory.contains("abyssal_whip"))
        player.interfaceOption("barbarian_assault_rewards", "paint_blue", "Buy")
        tick()
        player.dialogueOption("line1")
        tick()
        assertTrue(player.inventory.contains("abyssal_whip_blue"))
        player.inventory.add("cleaning_cloth")
        player.itemOnItem("cleaning_cloth", "abyssal_whip_blue")
        tick()
        assertTrue(player.inventory.contains("abyssal_whip"))
    }

    @Test
    fun `The horn doubles experience until it runs out`() {
        val player = soldier("player", Tile(3200, 3200))
        player.experience.set(Skill.Firemaking, 14_000_000.0)
        player["penance_horn_potential"] = 105
        player.softTimers.start("firemaking")
        player.experience.add(Skill.Firemaking, 200.0)
        assertEquals(14_000_200.0, player.experience.get(Skill.Firemaking), 0.2)
        player.equipment.set(EquipSlot.Shield.index, "penance_horn")
        player.experience.add(Skill.Firemaking, 200.0)
        assertEquals(14_000_600.0, player.experience.get(Skill.Firemaking), 0.2)
        assertEquals(0, player["penance_horn_potential", 0])
        player.experience.add(Skill.Firemaking, 200.0)
        assertEquals(14_000_800.0, player.experience.get(Skill.Firemaking), 0.2)
        player["penance_horn_potential"] = 100_000
        player.experience.add(Skill.Cooking, 200.0)
        assertEquals(100_000, player["penance_horn_potential", 0])
        // Not from burning logs
        player.softTimers.stop("firemaking")
        player.experience.add(Skill.Firemaking, 200.0)
        assertEquals(100_000, player["penance_horn_potential", 0])
    }

    @Test
    fun `A full set of penance armour restores prayer`() {
        val player = soldier("player", Tile(3200, 3200))
        player.experience.set(Skill.Prayer, 14_000_000.0)
        player.levels.set(Skill.Prayer, 10)
        player.equipment.set(EquipSlot.Hat.index, "runner_hat")
        player.equipment.set(EquipSlot.Chest.index, "fighter_torso")
        player.equipment.set(EquipSlot.Legs.index, "penance_skirt")
        player.equipment.set(EquipSlot.Hands.index, "penance_gloves")
        tick(100)
        assertEquals(10, player.levels.get(Skill.Prayer))
        player.equipment.set(EquipSlot.Feet.index, "runner_boots")
        tick(101)
        assertEquals(13, player.levels.get(Skill.Prayer))
        player.equipment.set(EquipSlot.Feet.index, "")
        tick(50)
        assertEquals(13, player.levels.get(Skill.Prayer))
        player.equipment.set(EquipSlot.Feet.index, "runner_boots")
        player.softTimers.stopAll()
        player.levels.drain(Skill.Prayer, 10)
        tick(101)
        assertEquals(6, player.levels.get(Skill.Prayer))
    }

    @Test
    fun `Interfaces have a working close button`() {
        val player = soldier("player")
        for (id in listOf("barbarian_assault_rewards", "horn_of_glory", "barbarian_assault_tutorial", "egg_launcher", "barbarian_assault_results")) {
            player.open(id)
            player.interfaceOption(id, "close", "Close")
            tick()
            assertFalse(player.hasOpen(id)) { id }
        }
    }

    @Test
    fun `The horn only uses as much potential as small amounts of experience are worth`() {
        val player = soldier("player", Tile(3200, 3200))
        player.equipment.set(EquipSlot.Shield.index, "penance_horn")
        player.experience.set(Skill.Agility, 14_000_000.0)
        player["penance_horn_potential"] = 1_000_000
        repeat(100) {
            player.experience.add(Skill.Agility, 7.5)
        }
        // A full horn is worth 698,800 at level 99
        assertEquals(1_000_000.0 - 750 * 1_000_000.0 / 698_800, player["penance_horn_potential", 0].toDouble(), 100.0)
    }

    @Test
    fun `Filling the horn takes as many waves as it was measured to`() {
        val player = soldier("player", Tile(3200, 3200))
        val waves = (1..10).map { Rows.get("barbarian_assault_waves.wave_$it").int("horn") }
        val stages = mapOf(4 to "only a little", 14 to "less than a quarter", 65 to "around half full", 132 to "almost full", 156 to "is full")
        for (wave in 0 until 156) {
            assertTrue(PenanceHorn.charge(player, waves[wave % 5]))
            assertTrue(PenanceHorn.stage(player).contains(stages[wave + 1] ?: "Your horn"))
        }
        assertFalse(PenanceHorn.charge(player, waves[0]))
    }

    @Test
    fun `Nobody is taken into the arena while they have items put aside`() {
        val leader = soldier("leader")
        val recruit = soldier("recruit", room(1).addX(1))
        writeRole(leader, 1)
        recruit(leader, recruit, "healer")
        assertNull(AssaultRooms.unready(recruit, "healer"))
        recruit.open("price_checker")
        assertNotNull(AssaultRooms.unready(recruit, "healer"))
    }

    @Test
    fun `Quick start passes over anyone who isn't ready until they are`() {
        val players = (0 until 6).map { soldier("quick_$it", Tile(2605, 5274)) }
        for ((index, player) in players.withIndex()) {
            player["quick_start_role"] = (AssaultTeam.ROLES + "any" + "attacker")[index]
        }
        players.first().inventory.add("lobster", 28)
        players.first().tele(2605, 5277)
        tick()
        for (player in players) {
            player.tele(2605, 5277)
            tick()
            player["quick_start_role"] = (AssaultTeam.ROLES + "any" + "attacker")[players.indexOf(player)]
            player.tele(2605, 5274)
            tick()
        }
        tick(6)
        assertNull(players.first().penanceWave)
        assertTrue(players.drop(1).all { it.penanceWave != null })
    }

    @Test
    fun `Nobody is taken into the arena part way through a teleport`() {
        val player = soldier("player")
        assertNull(AssaultRooms.unready(player, "attacker"))
        Teleport.teleport(player, Tile(3200, 3200), "jewellery")
        assertNotNull(AssaultRooms.unready(player, "attacker"))
        tick(2)
        assertNotNull(AssaultRooms.unready(player, "attacker"))
    }
}
