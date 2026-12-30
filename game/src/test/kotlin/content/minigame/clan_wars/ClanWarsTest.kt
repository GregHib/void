package content.minigame.clan_wars

import WorldTest
import containsMessage
import content.area.wilderness.inMultiCombat
import content.area.wilderness.inPvp
import content.area.wilderness.inWilderness
import content.entity.combat.Target
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.player.bank.bank
import content.skill.magic.jewellery.jewelleryTeleport
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.prayersBlocked
import content.skill.ranged.Ammo
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.follower
import content.skill.summoning.summonFamiliar
import content.social.clan.clan
import content.social.clan.ownClan
import content.social.friend.FriendsList
import continueDialogue
import dialogueOption
import interfaceOnItem
import interfaceOption
import itemOption
import messages
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.rsmod.game.pathfinder.StepValidator
import playerOption
import set
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.suspend.Suspension
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

internal class ClanWarsTest : WorldTest() {

    private val hall = Tile(3268, 3680)

    @BeforeEach
    fun clearWars() {
        ClanWarsBattle.clear()
        setRandom(Random(0))
    }

    @Test
    fun `Only captains and above can challenge`() {
        val leader = leader("red", 0)
        val member = member(leader, "member", 1)
        val opponent = leader("blue", 2)
        assertEquals("Challenge", leader.options.get(1))
        assertFalse(member.options.has(1))

        leader.playerOption(member, "Challenge")
        tick()
        assertTrue(leader.containsMessage("You can't challenge someone from your own clan."))
        val recruit = member(opponent, "recruit", 3)
        leader.playerOption(recruit, "Challenge")
        tick(3)
        assertTrue(leader.containsMessage("They don't have a high-enough rank to accept a challenge."))
        assertNull(leader.clanWar)
    }

    @Test
    fun `Challenge option changes with the area and clan`() {
        val leader = leader("red", 0)
        assertEquals("Challenge", leader.options.get(1))
        FriendsList.leaveClan(leader, false)
        assertFalse(leader.options.has(1))
        join(leader, leader)
        assertEquals("Challenge", leader.options.get(1))
    }

    @Test
    fun `Challenging each other opens the setup screen`() {
        val (red, blue) = setup()
        assertEquals("clan_wars_setup", red.menu)
        assertEquals("clan_wars_setup", blue.menu)
        assertTrue(red.hasOpen("clan_wars_overview"))
        assertFalse(red.hasOpen("inventory"))
        assertEquals(blue.index, red["clan_wars_challenge", -1])
        assertEquals(red.clanWar, blue.clanWar)
    }

    @Test
    fun `Rules are shared and changing one resets accepts`() {
        val (red, blue) = setup()
        red.interfaceOption("clan_wars_setup", "accept", "Accept")
        assertTrue(red["clan_wars_accepted", false])
        assertTrue(blue["clan_wars_opponent_accepted", false])
        blue.interfaceOption("clan_wars_setup", "victory_3", "100 kills")
        blue.interfaceOption("clan_wars_setup", "time_limit_12", "8:00")
        blue.interfaceOption("clan_wars_setup", "item_loss", "Toggle")
        blue.interfaceOption("clan_wars_setup", "no_food", "Toggle")
        blue.interfaceOption("clan_wars_setup", "arena", "Select", slot = 19)
        repeat(3) {
            blue.interfaceOption("clan_wars_setup", "magic", "Toggle")
        }
        for (player in listOf(red, blue)) {
            assertEquals(3, player["clan_wars_victory", 0])
            assertEquals(12, player["clan_wars_time_limit", 0])
            assertEquals(1, player["clan_wars_item_loss", 0])
            assertEquals(1, player["clan_wars_no_food", 0])
            assertEquals(4, player["clan_wars_arena", 0])
            assertEquals(3, player["clan_wars_magic", 0])
            assertFalse(player["clan_wars_accepted", false])
            assertFalse(player["clan_wars_opponent_accepted", false])
        }
        assertEquals(100, red.clanWar!!.target)
        blue.interfaceOption("clan_wars_setup", "no_food", "Toggle")
        assertEquals(0, red["clan_wars_no_food", 0])
    }

    @Test
    fun `Rules without a way to fight can't be accepted`() {
        val (red, _) = setup()
        red.interfaceOption("clan_wars_setup", "no_melee", "Toggle")
        red.interfaceOption("clan_wars_setup", "no_ranged", "Toggle")
        red.interfaceOption("clan_wars_setup", "no_summoning", "Toggle")
        repeat(2) {
            red.interfaceOption("clan_wars_setup", "magic", "Toggle")
        }
        red.interfaceOption("clan_wars_setup", "accept", "Accept")
        assertFalse(red["clan_wars_accepted", false])
    }

    @Test
    fun `Closing the setup screen calls the challenge off for both`() {
        val (red, blue) = setup()
        red.interfaceOption("clan_wars_setup", "item_loss", "Toggle")
        red.interfaceOption("clan_wars_setup", "close", "Close")
        tick()
        for (player in listOf(red, blue)) {
            assertNull(player.menu)
            assertNull(player.clanWar)
            assertTrue(player.hasOpen("inventory"))
            assertEquals(0, player["clan_wars_item_loss", 0])
        }
    }

    @Test
    fun `Logging out calls the challenge off`() {
        val (red, blue) = setup()
        Despawn.player(red)
        assertNull(blue.clanWar)
        assertNull(blue.menu)
    }

    @Test
    fun `Clans can only be in one war at a time`() {
        val (red, _) = war()
        val captain = member(red, "captain", 4, ClanRank.Captain)
        val other = leader("green", 5)
        captain.playerOption(other, "Challenge")
        tick()
        assertTrue(captain.containsMessage("Your clan is already in a war."))
        other.playerOption(captain, "Challenge")
        tick()
        assertTrue(other.containsMessage("Their clan appears to be fighting already."))
    }

    @Test
    fun `Both leaders are taken to opposite ends of the arena`() {
        val (red, blue) = war()
        assertTrue(Instances.reserved(red.tile.region))
        assertTrue(red.within("classic_south"))
        assertTrue(blue.within("classic_north"))
        assertTrue(red.hasOpen("clan_wars_battle"))
        assertTrue(red.inPvp)
        assertFalse(red.inWilderness)
        assertTrue(red.inMultiCombat)
        assertFalse(red.containsMessage("Get ready for "))
        assertEquals("Attack", red.options.get(1))
        assertEquals(1, red["clan_wars_players", 0])
        assertEquals(1, red["clan_wars_opponents", 0])
        assertTrue(red["clan_wars_clock", 0] in 195..200)
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3, 4])
    fun `Barrier splits the arena until the war starts`(arena: Int) {
        val (red, blue) = war("arena" to arena)
        val war = red.clanWar!!
        assertTrue(red.within("${war.arena.rowId}_south"))
        assertTrue(blue.within("${war.arena.rowId}_north"))
        assertFalse(reachable(red, blue.tile))
        assertFalse(Target.attackable(red, blue))
        assertTrue(red.containsMessage("The war hasn't started yet."))
        tick(200)
        assertEquals(ClanWarStage.Fighting, war.stage)
        tick(8)
        assertTrue(reachable(red, blue.tile))
        assertTrue(Target.attackable(red, blue))
        for (view in war.arena.tileList("views")) {
            assertTrue(view in Areas["clan_wars_${war.arena.rowId}"])
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3, 4])
    fun `Viewing areas are cut off from the battle`(arena: Int) {
        val (red, blue) = war("arena" to arena)
        val war = red.clanWar!!
        for (leader in listOf(red, blue)) {
            val viewer = member(leader, "${leader.accountName}_viewer", 3)
            viewer.enterPortal("watch")
            assertTrue(viewer in war.viewers)
            assertTrue(viewer.within("${war.arena.rowId}_${war.fighting(leader)!!.side}_viewing"))
            assertFalse(reachable(viewer, red.tile))
            assertFalse(reachable(viewer, blue.tile))
            assertNotNull(nearest(viewer, "clan_wars_viewing_portal"))
            assertNotNull(nearest(leader, "clan_wars_exit_portal"))
            val orb = nearest(viewer, "clan_wars_viewing_orb")!!.tile
            for (tile in Areas["clan_wars_${war.arena.rowId}_${war.fighting(leader)!!.side}_viewing"]) {
                viewer.tele(tile.add(war.offset))
                assertTrue(listOf(orb.addX(1), orb.addX(-1), orb.addY(1), orb.addY(-1)).any { reachable(viewer, it) }, "$tile")
            }
        }
    }

    @Test
    fun `War is aborted if a clan doesn't have enough fighters`() {
        val (red, blue) = war("ignore_stragglers" to 1)
        tick(202)
        assertEquals(1, red["clan_wars_result", 0])
        assertEquals(1, blue["clan_wars_result", 0])
        assertEquals("clan_wars_result", red.menu)
        assertTrue(red.tile in Areas["clan_wars"])
        assertLeft(red)
    }

    @Test
    fun `Knocking out the other clan wins`() {
        val (red, blue) = started()
        val absent = member(blue, "absent", 3)
        kill(blue, red)
        assertEquals(4, red["clan_wars_result", 0])
        assertEquals(8, blue["clan_wars_result", 0])
        assertTrue(absent.containsMessage("Your clan has been defeated in battle."))
        for (player in listOf(red, blue)) {
            assertTrue(player.tile in Areas["clan_wars"])
            assertEquals("clan_wars_result", player.menu)
            assertEquals("Challenge", player.options.get(1))
            assertLeft(player)
        }
    }

    @Test
    fun `Clans knocking each other out is a draw`() {
        val (red, blue) = started()
        red.directHit(blue, red.levels.get(Skill.Constitution))
        blue.directHit(blue, blue.levels.get(Skill.Constitution))
        tick(15)
        assertEquals(3, red["clan_wars_result", 0])
        assertEquals(3, blue["clan_wars_result", 0])
        assertLeft(red)
        assertLeft(blue)
    }

    @Test
    fun `Knocked out players watch and can't return`() {
        val (red, blue) = started(extra = 1)
        val war = red.clanWar!!
        kill(blue, red)
        assertEquals(ClanWarStage.Fighting, war.stage)
        assertTrue(blue in war.viewers)
        assertTrue(blue.within("classic_north_viewing"))
        assertFalse(blue.inPvp)
        assertFalse(blue.options.has(1))
        assertFalse(Target.attackable(red, blue))
        assertEquals(1, red["clan_wars_kills", 0])
        assertEquals(1, blue["clan_wars_opponent_kills", 0])

        leave(blue)
        assertTrue(blue.tile in Areas["clan_wars"])
        assertTrue(blue.containsMessage("You have been invited to a clan war!"))
        blue.enterPortal("fight")
        assertTrue(blue.containsMessage("This battle can't accept new players now that it's started. You can watch from here."))
        assertNull(blue.clanWarTeam)
        assertTrue(blue in war.viewers)
        assertEquals(1, war.teams[0].kills)
    }

    @Test
    fun `Players can return to kill count wars until the target is reached`() {
        val (red, blue) = started("victory" to 1, extra = 1)
        val war = red.clanWar!!
        kill(blue, red)
        leave(blue)
        assertTrue(blue.containsMessage("You have been invited to a clan war!"))
        blue.enterPortal("fight")
        assertEquals("north", blue.clanWarTeam?.side)
        assertTrue(blue.containsMessage("Get ready for "))
        assertEquals(2, red["clan_wars_opponents", 0])

        war.teams[0].kills = 24
        kill(blue, red)
        assertEquals(5, red["clan_wars_result", 0])
        assertEquals(9, blue["clan_wars_result", 0])
    }

    @ParameterizedTest
    @CsvSource("0,7,11", "15,6,10")
    fun `Time running out picks the leading clan`(victory: Int, win: Int, loss: Int) {
        val (red, blue) = started("victory" to victory, "time_limit" to 1, extra = 1)
        assertEquals(4, red["clan_wars_clock", -1])
        kill(blue, red)
        tick(300)
        assertEquals(ClanWarStage.Fighting, red.clanWar?.stage)
        tick(200)
        assertEquals(win, red["clan_wars_result", 0])
        assertEquals(loss, blue["clan_wars_result", 0])
    }

    @ParameterizedTest
    @CsvSource("0,3", "15,2")
    fun `Time running out on equal scores is a draw`(victory: Int, draw: Int) {
        val (red, blue) = started("victory" to victory, "time_limit" to 1)
        tick(505)
        assertEquals(draw, red["clan_wars_result", 0])
        assertEquals(draw, blue["clan_wars_result", 0])
    }

    @Test
    fun `Leaving counts as a kill`() {
        val (red, blue) = started(extra = 1)
        val war = red.clanWar!!
        leave(blue)
        assertEquals(1, war.teams[0].kills)
        assertEquals(1, red["clan_wars_opponents", 0])
        assertLeft(blue)
        val last = war.teams[1].fighters.single()
        FriendsList.leaveClan(last, false)
        tick(7)
        assertEquals(4, red["clan_wars_result", 0])
        assertTrue(last.tile in Areas["clan_wars"])
        assertLeft(last)
    }

    @Test
    fun `Logging out leaves the player in the hall`() {
        val (red, blue) = started()
        Despawn.player(blue)
        assertTrue(blue.tile in Areas["clan_wars"])
        assertFalse(blue.contains("instance_offset"))
        tick(3)
        assertEquals(4, red["clan_wars_result", 0])
    }

    @Test
    fun `Leaving during the countdown isn't a kill`() {
        val (red, blue) = war()
        val war = red.clanWar!!
        leave(blue)
        assertEquals(0, war.teams[0].kills)
        assertEquals(ClanWarStage.Countdown, war.stage)
        blue.enterPortal("fight")
        assertEquals("north", blue.clanWarTeam?.side)
    }

    @Test
    fun `Items are kept in safe wars`() {
        val (red, blue) = started()
        blue.inventory.add("abyssal_whip")
        kill(blue, red)
        assertEquals(1, blue.inventory.count("abyssal_whip"))
    }

    @Test
    fun `Everything is dropped for the killer in dangerous wars`() {
        val (red, blue) = started("item_loss" to 1, extra = 1)
        blue.inventory.add("abyssal_whip")
        blue.inventory.add("shark", 2)
        val tile = blue.tile
        kill(blue, red)
        assertTrue(blue.inventory.isEmpty())
        val drops = FloorItems.at(tile.zone).flatten()
        assertEquals(1, drops.count { it.id == "abyssal_whip" && it.tile == tile && it.owner == red.name })
        assertEquals(2, drops.count { it.id == "shark" })
        assertTrue(blue in red.clanWar!!.viewers)
    }

    @Test
    fun `Items lost to the final blow can be collected in the hall`() {
        val (red, blue) = started("item_loss" to 1)
        blue.inventory.add("abyssal_whip")
        kill(blue, red)
        assertEquals(8, blue["clan_wars_result", 0])
        assertTrue(blue.inventory.isEmpty())
        val drop = floorItems(red.tile).single { it.id == "abyssal_whip" }
        assertTrue(drop.tile in Areas["clan_wars"])
        assertEquals(red.name, drop.owner)
    }

    @ParameterizedTest
    @CsvSource("0,0", "0,3", "1,0", "1,3")
    fun `Logging out while dying doesn't change what's lost`(itemLoss: Int, ticks: Int) {
        val (red, blue) = started("item_loss" to itemLoss, extra = 1)
        blue.inventory.add("abyssal_whip")
        val tile = blue.tile
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(ticks)
        assertTrue(blue.dead)
        Despawn.player(blue)
        assertEquals(1 - itemLoss, blue.inventory.count("abyssal_whip"))
        assertEquals(itemLoss, FloorItems.at(tile).count { it.id == "abyssal_whip" && it.owner == red.name })
        assertTrue(blue.levels.get(Skill.Constitution) > 0)
        assertTrue(blue.tile in Areas["clan_wars"])
        assertLeft(blue, "in_multi_combat") // Cleared by logging out and set again by logging in
    }

    @Test
    fun `Leaving the clan takes a few seconds to leave the war`() {
        val (red, blue) = started("victory" to 1, extra = 1)
        FriendsList.leaveClan(blue, false)
        tick(3)
        assertNotNull(blue.clanWarTeam)
        assertTrue(Target.attackable(red, blue))
        tick(4)
        assertTrue(blue.tile in Areas["clan_wars"])
        assertLeft(blue)
        assertEquals(1, red["clan_wars_kills", 0])
    }

    @Test
    fun `Players can be killed before leaving the clan takes them out of the war`() {
        val (red, blue) = started("item_loss" to 1, extra = 1)
        blue.inventory.add("abyssal_whip")
        val tile = blue.tile
        FriendsList.leaveClan(blue, false)
        tick()
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(15)
        assertTrue(blue.inventory.isEmpty())
        assertEquals(1, FloorItems.at(tile.zone).flatten().count { it.id == "abyssal_whip" && it.owner == red.name })
        assertTrue(blue.tile in Areas["clan_wars"])
        assertLeft(blue)
        assertEquals(1, red["clan_wars_kills", 0])
    }

    @Test
    fun `Coming back to the clan in time stays in the war`() {
        val (_, blue) = started(extra = 1)
        val clan = blue.clan!!
        FriendsList.leaveClan(blue, false)
        tick(2)
        blue["clan"] = clan
        tick(6)
        assertNotNull(blue.clanWarTeam)
    }

    @Test
    fun `Dying to something other than a player doesn't leave a gravestone`() {
        val (_, blue) = started("item_loss" to 1, extra = 1)
        blue.inventory.add("abyssal_whip")
        val tile = blue.tile
        blue.damage(blue.levels.get(Skill.Constitution))
        tick(15)
        assertTrue(blue.inventory.isEmpty())
        assertEquals(1, FloorItems.at(tile.zone).flatten().count { it.id == "abyssal_whip" })
        assertFalse(blue.contains("gravestone_time"))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `Leaving the clan while dying doesn't change what's lost`(itemLoss: Int) {
        val (red, blue) = started("item_loss" to itemLoss, extra = 1)
        blue.inventory.add("abyssal_whip")
        val tile = blue.tile
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(2)
        FriendsList.leaveClan(blue, false)
        tick(15)
        assertEquals(1 - itemLoss, blue.inventory.count("abyssal_whip"))
        assertEquals(itemLoss, FloorItems.at(tile.zone).flatten().count { it.id == "abyssal_whip" && it.owner == red.name })
        assertTrue(blue.tile in Areas["clan_wars"])
        assertLeft(blue)
        assertEquals(1, red["clan_wars_kills", 0])
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `Familiars drop what they carry within reach in safe wars`(extra: Int) {
        val (red, blue) = started(extra = extra)
        blue.levels.set(Skill.Summoning, 99)
        blue.summonFamiliar(NPCDefinitions.get("pack_yak_familiar"), restart = false)
        tick(4)
        assertNotNull(blue.follower)
        assertTrue(blue.beastOfBurden.add("shark"))
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(15)
        assertNull(blue.follower)
        val shark = (blue.tile.x - 20..blue.tile.x + 20)
            .flatMap { x -> (blue.tile.y - 20..blue.tile.y + 20).flatMap { y -> FloorItems.at(Tile(x, y)) } }
            .first { it.id == "shark" }
        assertTrue(reachable(blue, shark.tile))
    }

    @Test
    fun `Retribution hurts the other clan`() {
        val (red, blue) = started(extra = 1)
        blue.levels.set(Skill.Prayer, 99)
        red.tele(blue.tile.addX(1))
        blue.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "retribution")
        val health = red.levels.get(Skill.Constitution)
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(4)
        assertTrue(red.levels.get(Skill.Constitution) < health || red.dead)
    }

    @Test
    fun `Fired ammo is returned after leaving`() {
        val (red, blue) = started(extra = 1)
        red.equipment.set(13, "rune_arrow", 100)
        repeat(30) {
            Ammo.remove(red, blue, "rune_arrow", 1)
        }
        assertEquals(70, red.equipment.count("rune_arrow"))
        assertTrue(FloorItems.at(blue.tile.zone).isEmpty())
        leave(red)
        assertEquals(100, red.equipment.count("rune_arrow"))
    }

    @Test
    fun `Fired ammo is banked if there's no space for it`() {
        val (red, blue) = started(extra = 1)
        red.equipment.set(13, "rune_arrow", 2)
        repeat(2) {
            Ammo.remove(red, blue, "rune_arrow", 1)
        }
        red.inventory.add("shark", 28)
        leave(red)
        assertEquals(2, red.bank.count("rune_arrow"))
    }

    @Test
    fun `Rules stop food, potions, prayer and summoning`() {
        val (red, _) = setup { red ->
            red.levels.set(Skill.Summoning, 99)
            red.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
            red.levels.boost(Skill.Attack, 10)
            red.levels.boost(Skill.Prayer, 10)
            red.inventory.add("shark")
            red.inventory.add("super_attack_4")
            tick(4)
            assertNotNull(red.follower)
        }
        for (rule in listOf("no_food", "no_potions", "no_prayer", "no_summoning")) {
            red.interfaceOption("clan_wars_setup", rule, "Toggle")
        }
        acceptBoth(red, red.clanWar!!.teams[1].leader)
        assertNull(red.follower)
        assertEquals(0, red.levels.getOffset(Skill.Attack))
        assertEquals(10, red.levels.getOffset(Skill.Prayer))
        assertTrue(red.prayersBlocked())
        red.itemOption("Eat", "shark")
        red.itemOption("Drink", "super_attack_4")
        tick(2)
        assertEquals(1, red.inventory.count("shark"))
        assertEquals(1, red.inventory.count("super_attack_4"))
        leave(red)
        assertFalse(red.prayersBlocked())
        red.itemOption("Eat", "shark")
        tick(2)
        assertEquals(0, red.inventory.count("shark"))
    }

    @Test
    fun `Familiars dismissed by the rules drop what they carry in the arena`() {
        val (red, blue) = setup { red ->
            red.levels.set(Skill.Summoning, 99)
            red.summonFamiliar(NPCDefinitions.get("pack_yak_familiar"), restart = false)
            tick(4)
            assertTrue(red.beastOfBurden.add("shark"))
        }
        red.interfaceOption("clan_wars_setup", "no_summoning", "Toggle")
        acceptBoth(red, blue)
        assertNull(red.follower)
        val shark = floorItems(red.tile).single { it.id == "shark" }
        assertTrue(reachable(red, shark.tile))
    }

    @Test
    fun `Overloads wear off when potions are banned`() {
        val (red, blue) = setup { red ->
            red.levels.set(Skill.Constitution, 990)
            red.inventory.add("overload_4")
            red.itemOption("Drink", "overload_4")
            tick(2)
            assertTrue(red.levels.getOffset(Skill.Attack) > 0)
        }
        red.interfaceOption("clan_wars_setup", "no_potions", "Toggle")
        acceptBoth(red, blue)
        tick(60)
        assertFalse(red.timers.contains("overload"))
        assertEquals(0, red.levels.getOffset(Skill.Attack))
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false", "2,false", "3,false")
    fun `Magic rule applies to spells which aren't attacks`(rule: Int, allowed: Boolean) {
        val (red, _) = started("magic" to rule)
        red.levels.set(Skill.Magic, 99)
        red.levels.set(Skill.Defence, 99)
        red.inventory.add("astral_rune", 4)
        red.inventory.add("death_rune", 2)
        red.inventory.add("earth_rune", 10)
        red.open("lunar_spellbook")
        red.interfaceOption("lunar_spellbook", "vengeance", "Cast")
        tick()
        assertEquals(allowed, red.contains("vengeance"))
        assertEquals(!allowed, red.containsMessage("You're not permitted to use that spell in this war."))
        assertEquals(if (allowed) 0 else 4, red.inventory.count("astral_rune"))
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Being teleported by others is only blocked when items are lost`(itemLoss: Int, allowed: Boolean) {
        val (red, _) = started("item_loss" to itemLoss, extra = 1)
        red["tele_other_target"] = "lumbridge"
        red.open("teleport_other")
        red.continueDialogue("teleport_other", "continue", "Continue", 0)
        tick(6)
        assertEquals(allowed, red.tile in Areas["lumbridge_teleport"])
        assertEquals(allowed, red.clanWar == null)
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Ring of life isn't used up when teleporting is blocked`(itemLoss: Int, allowed: Boolean) {
        val (red, blue) = started("item_loss" to itemLoss, extra = 1)
        red.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        val health = red.levels.get(Skill.Constitution)
        red.directHit(blue, health - 1)
        tick(8)
        assertEquals(allowed, red.equipment[EquipSlot.Ring.index].isEmpty())
        assertEquals(allowed, red.clanWar == null)
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Void familiars only teleport their owner when items are kept`(itemLoss: Int, allowed: Boolean) {
        val (red, blue) = started("item_loss" to itemLoss, extra = 1)
        summon(red, "void_shifter_familiar")
        assertEquals(allowed, FamiliarSpecialMoves.instant.getValue("void_shifter_familiar").invoke(red))
        tick(5)
        assertEquals(allowed, red.clanWar == null)

        summon(blue, "void_shifter_familiar")
        blue.directHit(red, blue.levels.get(Skill.Constitution) - 1)
        assertEquals(allowed, blue.clanWar == null)
        val warnings = blue.messages.size
        blue.levels.restore(Skill.Constitution, 1)
        assertEquals(warnings, blue.messages.size)
    }

    @ParameterizedTest
    @CsvSource("0,amulet_of_glory_3", "1,amulet_of_glory_4")
    fun `Jewellery isn't used up when teleporting is blocked`(itemLoss: Int, remaining: String) {
        val (red, _) = started("item_loss" to itemLoss, extra = 1)
        red.equipment.set(EquipSlot.Amulet.index, "amulet_of_glory_4")
        jewelleryTeleport(red, "worn_equipment", EquipSlot.Amulet.index, Areas["edgeville_teleport"])
        tick(6)
        assertEquals(remaining, red.equipment[EquipSlot.Amulet.index].id)
        assertEquals(itemLoss == 0, red.clanWar == null)
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Potions can't be shared when they're banned`(banned: Int, allowed: Boolean) {
        val (red, _) = started("no_potions" to banned, extra = 1)
        val ally = red.clanWar!!.teams[0].fighters.last()
        ally.tele(red.tile.addY(1))
        red.levels.set(Skill.Magic, 84)
        red.inventory.add("astral_rune", 3)
        red.inventory.add("earth_rune", 12)
        red.inventory.add("water_rune", 10)
        red.inventory.add("super_strength_4")
        red.open("lunar_spellbook")
        red.interfaceOnItem("lunar_spellbook", "boost_potion_share", Item("super_strength_4"), red.inventory.indexOf("super_strength_4"))
        tick(4)
        assertEquals(allowed, red.levels.getOffset(Skill.Strength) > 0)
        assertEquals(allowed, ally.levels.getOffset(Skill.Strength) > 0)
        assertEquals(if (allowed) 0 else 1, red.inventory.count("super_strength_4"))
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Bunyips can't swallow food when it's banned`(banned: Int, allowed: Boolean) {
        val (red, _) = started("no_food" to banned, extra = 1)
        summon(red, "bunyip_familiar")
        red.levels.set(Skill.Cooking, 99)
        red.inventory.add("raw_shark")
        assertEquals(allowed, FamiliarSpecialMoves.itemTarget.getValue("bunyip_familiar").invoke(red, Item("raw_shark")))
        assertEquals(if (allowed) 0 else 1, red.inventory.count("raw_shark"))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `Items lost to a familiar go to its owner`(extra: Int) {
        val (red, blue) = started("item_loss" to 1, extra = extra)
        summon(red, "steel_titan_familiar")
        blue.inventory.add("abyssal_whip")
        val tile = blue.tile
        blue.directHit(red.follower!!, blue.levels.get(Skill.Constitution))
        tick(15)
        // Dropped in the hall when it ends the war
        val drop = floorItems(if (extra == 0) red.tile else tile).single { it.id == "abyssal_whip" }
        assertEquals(red.name, drop.owner)
    }

    @Test
    fun `Free-for-all overlay doesn't replace the war's`() {
        val (red, _) = started("arena" to 4)
        val offset = red.clanWar!!.offset
        for (x in listOf(2739, 2740, 2739)) {
            red.tele(Tile(x, 5530).add(offset))
            assertTrue(red.hasOpen("clan_wars_battle"))
        }
    }

    @Test
    fun `Only the middle of the quarry is multicombat`() {
        val (red, _) = started("arena" to 2)
        val offset = red.clanWar!!.offset
        assertFalse(red.inMultiCombat)
        for (y in 5519..5552) {
            red.tele(Tile(2911, y).add(offset))
            assertEquals(y in 5520..5551, red.inMultiCombat, "y $y")
        }
        for (x in 2885..2938) {
            red.tele(Tile(x, 5530).add(offset))
            assertEquals(x in 2896..2927, red.inMultiCombat, "x $x")
        }
    }

    @Test
    fun `A friend's war can't be watched once it has ended`() {
        val (red, blue) = started()
        val outsider = createPlayer(hall.addX(1).addY(1), "outsider")
        outsider.friends[blue.accountName] = ClanRank.Friend
        outsider.objectOption(GameObjects.find(Tile(3270, 3673), "clan_wars_challenge_portal"), "Enter")
        tickIf { outsider.dialogue == null }
        outsider.dialogueOption("line1")
        tick()
        blue.directHit(red, blue.levels.get(Skill.Constitution))
        tick(3)
        assertEquals(ClanWarStage.Finished, blue.clanWar?.stage)
        (outsider.suspension as Suspension.NameEntry).resume(blue.name)
        tick()
        assertNull(outsider.clanWar)
        assertTrue(outsider.containsMessage("That friend isn't in a clan war."))
    }

    @ParameterizedTest
    @CsvSource("0,true", "1,false")
    fun `Teleporting is only blocked when items are lost`(itemLoss: Int, allowed: Boolean) {
        val (red, _) = started("item_loss" to itemLoss)
        assertEquals(allowed, Teleport.takeOff(red, "modern", "varrock_teleport"))
        assertEquals(!allowed, red.containsMessage("You can't teleport away from a war."))
    }

    @Test
    fun `Combat styles can be turned off`() {
        val (red, blue) = started("no_melee" to 1)
        red.tele(blue.tile.addX(1))
        red.playerOption(blue, "Attack")
        tick(6)
        assertTrue(red.containsMessage("You're not permitted to use melee in this war."))
        assertEquals(blue.levels.getMax(Skill.Constitution), blue.levels.get(Skill.Constitution))
    }

    @Test
    fun `Ranged can be turned off`() {
        val (red, blue) = started("no_ranged" to 1)
        red.levels.set(Skill.Ranged, 99)
        red.equipment.set(EquipSlot.Weapon.index, "magic_shortbow")
        red.equipment.set(EquipSlot.Ammo.index, "rune_arrow", 100)
        red.tele(blue.tile.addX(1))
        red.playerOption(blue, "Attack")
        tick(6)
        assertTrue(red.containsMessage("You're not permitted to use ranged in this war."))
        assertEquals(100, red.equipment.count("rune_arrow"))
    }

    @ParameterizedTest
    @CsvSource(
        "0,modern_spellbook,wind_strike,true",
        "0,ancient_spellbook,ice_barrage,true",
        "1,modern_spellbook,wind_strike,true",
        "1,ancient_spellbook,ice_barrage,false",
        "2,modern_spellbook,wind_strike,false",
        "2,modern_spellbook,entangle,true",
        "3,modern_spellbook,entangle,false",
    )
    fun `Magic can be limited`(rule: Int, book: String, spell: String, allowed: Boolean) {
        val (red, blue) = started("magic" to rule)
        red.open(book)
        red["spell"] = spell
        CombatApi.prepare(red, blue, "magic")
        assertEquals(!allowed, red.containsMessage("You're not permitted to use that spell in this war."))
    }

    @ParameterizedTest
    @CsvSource("0,true", "3,false")
    fun `Only one player can attack another outside of multicombat`(arena: Int, multi: Boolean) {
        val (red, blue) = started("arena" to arena, extra = 1)
        val ally = red.clanWar!!.teams[0].fighters.last()
        red.tele(blue.tile.addX(1))
        ally.tele(blue.tile.addX(-1))
        red.playerOption(blue, "Attack")
        tick(3)
        assertEquals(multi, Target.attackable(ally, blue))
        assertEquals(!multi, ally.containsMessage("Someone else is already fighting your opponent."))
    }

    @Test
    fun `Fighters can't attack their own clan`() {
        val (red, _) = started(extra = 1)
        val ally = red.clanWar!!.teams[0].fighters.last()
        assertFalse(Target.attackable(red, ally))
        assertTrue(red.containsMessage("That player is on your side. Don't attack them!"))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3, 4])
    fun `Orbs show the walled in tiles of an arena`(arena: Int) {
        val (red, _) = war("arena" to arena)
        val war = red.clanWar!!
        val steps = get<StepValidator>()
        for (view in war.arena.tileList("views")) {
            val tile = view.add(war.offset)
            for ((x, y) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                assertFalse(steps.canTravel(tile.level, tile.x, tile.y, x, y, 1, 0), "$view $x $y")
                assertFalse(steps.canTravel(tile.level, tile.x + x, tile.y + y, -x, -y, 1, 0), "$view $x $y")
            }
        }
    }

    @Test
    fun `Clan members are told when a war starts`() {
        val (red, blue) = setup()
        val members = listOf(member(red, "red_member", 3), member(blue, "blue_member", 4))
        acceptBoth(red, blue)
        for (member in members) {
            assertTrue(member.containsMessage("Your clan has been challenged to a clan war!"))
            assertTrue(member.containsMessage("Battle will commence in 2 minutes."))
            assertFalse(member.containsMessage("You have been invited to a clan war!"))
        }
        assertFalse(red.containsMessage("Your clan has been challenged to a clan war!"))
    }

    @Test
    fun `Orbs move viewers around the arena and back`() {
        val (red, _) = war()
        val viewer = member(red, "viewer", 3)
        viewer.enterPortal("watch")
        val back = viewer.tile
        viewer.objectOption(nearest(viewer, "clan_wars_viewing_orb")!!, "Use")
        tickIf { !viewer.hasOpen("clan_wars_orb") }
        val war = red.clanWar!!
        assertEquals(war.arena.tileList("views")[4].add(war.offset), viewer.tile)
        viewer.interfaceOption("clan_wars_orb", "north_west", "View")
        assertEquals(war.arena.tileList("views")[0].add(war.offset), viewer.tile)
        viewer.interfaceOption("clan_wars_orb", "stop", "Exit")
        assertTrue(viewer.tile.distanceTo(back) < 15)
        assertTrue(viewer.hasOpen("inventory"))
    }

    @Test
    fun `Teleporting while looking through an orb leaves the war`() {
        val (red, _) = started()
        val viewer = member(red, "viewer", 3)
        viewer.enterPortal("watch")
        viewer.objectOption(nearest(viewer, "clan_wars_viewing_orb")!!, "Use")
        tickIf { !viewer.hasOpen("clan_wars_orb") }
        val destination = Tile(3221, 3218)
        viewer.tele(destination)
        tick(2)
        assertEquals(destination, viewer.tile)
        assertFalse(viewer.appearance.hidden)
        assertFalse(viewer.hasOpen("clan_wars_orb"))
        assertLeft(viewer)
    }

    @Test
    fun `Reading the rules doesn't leave them behind`() {
        val (red, _) = started("item_loss" to 1)
        val reader = member(red, "reader", 3)
        reader.objectOption(GameObjects.find(Tile(3270, 3673), "clan_wars_challenge_portal"), "Enter")
        tickIf { reader.menu != "clan_wars_setup" }
        tick(3)
        assertEquals(1, reader["clan_wars_item_loss", 0])
        reader.interfaceOption("clan_wars_setup", "close", "Close")
        tick()
        assertEquals(0, reader["clan_wars_item_loss", 0])
        reader["in_pvp"] = true
        assertFalse(reader.losesItemsInWar)
    }

    @Test
    fun `War ending returns viewers looking through an orb`() {
        val (red, blue) = started()
        val viewer = member(red, "viewer", 3)
        viewer.enterPortal("watch")
        viewer.objectOption(nearest(viewer, "clan_wars_viewing_orb")!!, "Use")
        tickIf { !viewer.hasOpen("clan_wars_orb") }
        kill(blue, red)
        assertTrue(viewer.tile in Areas["clan_wars"])
        assertFalse(viewer.hasOpen("clan_wars_orb"))
        assertEquals(4, viewer["clan_wars_result", 0])
    }

    @Test
    fun `Outsiders can watch a random war and aren't shown the result`() {
        val (red, blue) = started()
        val outsider = createPlayer(hall.addX(3), "outsider")
        ClanWarsBattle.watch(outsider, ClanWarsBattle.random()!!)
        assertEquals(red.clanWar, outsider.clanWar)
        kill(blue, red)
        assertTrue(outsider.tile in Areas["clan_wars"])
        assertFalse(outsider.contains("clan_wars_result"))
        assertNull(outsider.menu)
    }

    @Test
    fun `Being moved elsewhere counts as leaving`() {
        val (red, blue) = started()
        val destination = Tile(3221, 3218)
        blue.tele(destination)
        assertLeft(blue, "instance_offset")
        tick(3)
        assertEquals(destination, blue.tile)
        assertLeft(blue)
        assertEquals(4, red["clan_wars_result", 0])
    }

    @Test
    fun `Finished arenas are freed`() {
        val (red, blue) = started()
        val instance = Instances.owner(red.tile)!!
        kill(blue, red)
        tick(400)
        assertFalse(Instances.isInstance(instance))
        assertNull(ClanWarsBattle.war(red.clan!!))
    }

    private fun assertLeft(player: Player, vararg except: String) {
        assertNull(player.clanWar)
        assertFalse(player.inPvp)
        if ("in_multi_combat" !in except) {
            assertEquals(Areas.get(player.tile.zone).any { "multi_combat" in it.tags && player.tile in it.area }, player.inMultiCombat)
        }
        assertFalse(player.hasOpen("clan_wars_battle"))
        for (variable in listOf("instance_offset", "clan_wars_inside", "clan_wars_item_loss", "clan_wars_players", "no_food_message", "clan_wars_death") - except.toSet()) {
            assertFalse(player.contains(variable), variable)
        }
    }

    private fun Player.within(name: String): Boolean = tile.minus(clanWar!!.offset) in Areas["clan_wars_$name"]

    /**
     * The closest object to the [player] starting with [id] which they can get to
     */
    private fun nearest(player: Player, id: String): GameObject? {
        val tile = player.tile
        return (tile.x - 30..tile.x + 30)
            .flatMap { x -> (tile.y - 30..tile.y + 30).flatMap { y -> GameObjects.at(Tile(x, y)) } }
            .filter { it.id.startsWith(id) }
            .minByOrNull { it.tile.distanceTo(tile) }
    }

    private fun floorItems(tile: Tile) = (tile.x - 20..tile.x + 20).flatMap { x -> (tile.y - 20..tile.y + 20).flatMap { y -> FloorItems.at(Tile(x, y)) } }

    private fun summon(player: Player, familiar: String) {
        player.levels.set(Skill.Summoning, 99)
        player.summonFamiliar(NPCDefinitions.get(familiar), restart = false)
        tick(4)
        assertNotNull(player.follower)
    }

    private fun leave(player: Player) {
        ClanWarsBattle.leave(player)
        tick(2)
    }

    private fun kill(target: Player, source: Player) {
        target.directHit(source, target.levels.get(Skill.Constitution))
        tick(15)
    }

    private fun Player.enterPortal(option: String) {
        val portal = GameObjects.find(Tile(3270, 3673), "clan_wars_challenge_portal")
        objectOption(portal, "Enter")
        tickIf { menu != "clan_wars_setup" }
        tick(2)
        assertEquals(-1, this["clan_wars_challenge", 0])
        interfaceOption("clan_wars_setup", option, option.replaceFirstChar { it.uppercase() })
        tick()
    }

    private fun leader(name: String, x: Int): Player {
        val player = createPlayer(hall.addX(x), name)
        player.ownClan!!.name = name
        player.ownClan!!.joinRank = ClanRank.None
        join(player, player)
        return player
    }

    private fun member(leader: Player, name: String, x: Int, rank: ClanRank = ClanRank.Friend): Player {
        val player = createPlayer(hall.addX(x % 5).addY(1), name)
        leader.clan!!.friends += player.accountName to rank
        join(player, leader)
        return player
    }

    private fun join(player: Player, leader: Player) {
        player.clan = leader.ownClan
        leader.ownClan!!.members.add(player)
    }

    private fun setup(block: (Player) -> Unit = {}): Pair<Player, Player> {
        val red = leader("red", 0)
        block(red)
        val blue = leader("blue", 1)
        red.playerOption(blue, "Challenge")
        tick()
        assertTrue(blue.containsMessage("wishes to challenge your clan"))
        blue.playerOption(red, "Challenge")
        tick()
        return red to blue
    }

    private fun acceptBoth(red: Player, blue: Player) {
        red.interfaceOption("clan_wars_setup", "accept", "Accept")
        blue.interfaceOption("clan_wars_setup", "accept", "Accept")
        tick()
    }

    private fun war(vararg rules: Pair<String, Int>): Pair<Player, Player> {
        val (red, blue) = setup()
        red.clanWar!!.rules.putAll(rules)
        acceptBoth(red, blue)
        assertEquals(ClanWarStage.Countdown, red.clanWar?.stage)
        return red to blue
    }

    private fun started(vararg rules: Pair<String, Int>, extra: Int = 0): Pair<Player, Player> {
        val (red, blue) = war(*rules)
        repeat(extra) {
            for (leader in listOf(red, blue)) {
                ClanWarsBattle.fight(member(leader, "${leader.accountName}_$it", it), red.clanWar!!)
            }
        }
        tick(201)
        assertEquals(ClanWarStage.Fighting, red.clanWar?.stage)
        return red to blue
    }

    /**
     * Whether [target] can be walked to from [player]'s tile
     */
    private fun reachable(player: Player, target: Tile): Boolean {
        val steps = get<StepValidator>()
        val visited = hashSetOf(player.tile)
        val queue = ArrayDeque(visited)
        while (queue.isNotEmpty()) {
            val tile = queue.removeFirst()
            if (tile == target) {
                return true
            }
            for ((x, y) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                if (steps.canTravel(tile.level, tile.x, tile.y, x, y, 1, 0)) {
                    val next = tile.add(x, y)
                    if (visited.add(next)) {
                        queue.add(next)
                    }
                }
            }
        }
        return false
    }
}
