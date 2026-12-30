package content.minigame.stealing_creation

import WorldTest
import containsMessage
import content.social.clan.clan
import content.social.clan.ownClan
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class StealingCreationClanTest : WorldTest() {

    private val inside = Tile(3142, 3624)

    private val configured = Settings["stealingCreation.clanMinTeamSize", ""]

    @BeforeEach
    fun setup() {
        createNPC("head_mystic", Tile(3134, 3633))
        tick()
    }

    @AfterEach
    fun restore() {
        Settings.load(mapOf("stealingCreation.clanMinTeamSize" to configured))
    }

    @Test
    fun `The clan area is entered over its stile by members of a clan chat carrying nothing`() {
        val owner = createPlayer(Tile(3137, 3627), "owner")
        val stile = GameObjects.at(Tile(3138, 3627)).first { it.id == "stealing_creation_clan_stile" }

        owner.objectOption(stile, "Climb-over")
        tick(8)
        assertTrue(owner.containsMessage("You need to be in a clan chat channel"))
        assertFalse(owner.tile in Areas["stealing_creation_clan_lobby"])

        owner.clan = owner.ownClan
        owner.inventory.add("coins")
        owner.objectOption(stile, "Climb-over")
        tick(8)
        assertFalse(owner.tile in Areas["stealing_creation_clan_lobby"])

        owner.inventory.clear()
        owner.objectOption(stile, "Climb-over")
        tick(10)
        assertTrue(owner.tile in Areas["stealing_creation_clan_lobby"])
        assertTrue(owner.hasOpen("stealing_creation_clan_lobby"))
        assertEquals("owner", owner["stealing_creation_clan_leader", ""].substringBefore(" ("))
        assertTrue(owner.options.has(1))

        owner.objectOption(stile, "Climb-over")
        tick(10)
        assertFalse(owner.tile in Areas["stealing_creation_clan_lobby"])
        assertFalse(owner.hasOpen("stealing_creation_clan_lobby"))
        assertEquals("Trade with", owner.options.get(4))
    }

    @Test
    fun `A clan with nobody ranked waiting can't challenge`() {
        val owner = createPlayer(Tile(3135, 3630), "owner")
        val member = member(owner, "member", ClanRank.Friend)

        member.tele(inside)
        tick()

        assertTrue(member.containsMessage("None of the present clan members have a high enough rank to ally or challenge."))
        assertEquals("You have no clan leader.", member["stealing_creation_clan_leader", ""])
        assertFalse(member.options.has(1))
    }

    @Test
    fun `The highest rank waiting leads, the first to arrive of two the same`() {
        val owner = createPlayer(Tile(3135, 3630), "owner")
        val captain = member(owner, "captain", ClanRank.Captain)
        val second = member(owner, "second", ClanRank.Captain)
        val general = member(owner, "general", ClanRank.General)

        captain.tele(inside)
        tick()
        second.tele(inside.addY(1))
        tick()
        // Named with how many of the clan are waiting
        assertEquals("captain (2)", second["stealing_creation_clan_leader", ""])
        assertTrue(captain.containsMessage("You are now your clan's leader and may ally and challenge other clans."))
        assertFalse(second.containsMessage("You are now your clan's leader"))

        general.tele(inside.addY(2))
        tick()
        assertEquals("general", captain["stealing_creation_clan_leader", ""].substringBefore(" ("))

        general.tele(Tile(3135, 3630))
        tick()
        assertEquals("captain", second["stealing_creation_clan_leader", ""].substringBefore(" ("))
    }

    @Test
    fun `A challenge the other leader answers starts a game between the clans`() {
        Settings.load(mapOf("stealingCreation.clanMinTeamSize" to "2"))
        val (first, firstMember) = clan("first", inside)
        val (second, secondMember) = clan("second", inside.addX(2))
        val third = member(second, "third", ClanRank.Recruit)
        third.tele(inside.add(2, 2))
        tick()

        // Another ranked member can ask, but the answer is put to their leader
        firstMember.playerOption(second, "Challenge")
        tick(3)
        assertTrue(firstMember.containsMessage("Challenging enemy."))
        second.playerOption(firstMember, "Challenge")
        tick(3)
        assertNull(StealingCreation.controller(first))
        // Someone arriving while the challenge is open is told of it
        assertFalse(firstMember.containsMessage("making preparations"))
        val late = member(first, "late", ClanRank.Recruit)
        late.tele(inside.addY(3))
        tick()
        assertTrue(late.containsMessage("You notice that your clan is already making preparations."))
        late.tele(Tile(3150, 3640))
        tick()
        first.playerOption(second, "Challenge")
        tick(3)

        // Sides needn't be even
        val npc = StealingCreation.controller(first)
        assertNotNull(npc)
        assertEquals(setOf(second, secondMember, third), StealingCreation.players(npc!!, "blue").toSet())
        assertEquals(listOf(first, firstMember), StealingCreation.players(npc, "red"))
        assertEquals("Attack", first.options.get(1))

        // Clans play each other, nobody waiting in the pens is asked to join them
        val player = createPlayer(Tile(3133, 3627))
        StealingCreationLobby.assign(player)
        tick(2)
        assertTrue(player in StealingCreationLobby.waiting("blue"))
        assertNull(player.dialogue)
    }

    @Test
    fun `A side short of the minimum can't be challenged`() {
        Settings.load(mapOf("stealingCreation.clanMinTeamSize" to "3"))
        val (first, _) = clan("first", inside)
        val (second, _) = clan("second", inside.addX(2))

        first.playerOption(second, "Challenge")
        tick(3)

        assertTrue(first.containsMessage("Both sides need at least 3 players"))
    }

    @Test
    fun `Allied clans fight on one side, no more than three together`() {
        Settings.load(mapOf("stealingCreation.clanMinTeamSize" to "2"))
        val (first, firstMember) = clan("first", inside)
        val (second, secondMember) = clan("second", inside.addX(2))
        val (third, _) = clan("third", inside.addX(4))
        val (fourth, _) = clan("fourth", inside.add(4, 3))
        val (enemy, enemyMember) = clan("enemy", inside.add(0, 4))

        // Any ranked member can offer and agree
        firstMember.playerOption(secondMember, "Ally")
        tick(3)
        secondMember.playerOption(firstMember, "Ally")
        tick(3)
        assertEquals("second", first["stealing_creation_clan_ally", ""].substringBefore(" ("))
        assertEquals("first", second["stealing_creation_clan_ally", ""].substringBefore(" ("))
        assertTrue(first.containsMessage("allied with second_member's"))
        assertTrue(second.containsMessage("allied with first_member's"))
        assertFalse(second.containsMessage("allied with second_member's"))

        third.playerOption(first, "Ally")
        tick(3)
        first.playerOption(third, "Ally")
        tick(3)
        assertEquals(setOf("first", "third"), setOf(second["stealing_creation_clan_ally", ""].substringBefore(" ("), second["stealing_creation_clan_ally_2", ""].substringBefore(" (")))

        fourth.playerOption(first, "Ally")
        tick(3)
        assertTrue(fourth.containsMessage("No more than 3 clans"))

        enemy.playerOption(first, "Challenge")
        tick(3)
        first.playerOption(enemy, "Challenge")
        tick(3)

        val npc = StealingCreation.controller(first)!!
        assertEquals(setOf(enemy, enemyMember), StealingCreation.players(npc, "blue").toSet())
        assertEquals(6, StealingCreation.players(npc, "red").size)
        assertNull(StealingCreation.controller(fourth))
    }

    @Test
    fun `A clan that leaves is no longer an ally`() {
        val (first, firstMember) = clan("first", inside)
        val (second, secondMember) = clan("second", inside.addX(2))
        first.playerOption(second, "Ally")
        tick(3)
        second.playerOption(first, "Ally")
        tick(3)
        assertEquals("second", first["stealing_creation_clan_ally", ""].substringBefore(" ("))

        second.tele(Tile(3135, 3630))
        secondMember.tele(Tile(3135, 3629))
        tick(2)

        assertEquals("You have no allied clans.", first["stealing_creation_clan_ally", ""])
        assertEquals("first", firstMember["stealing_creation_clan_leader", ""].substringBefore(" ("))
    }

    /**
     * A clan of its owner and one recruit, both waiting in the clan area
     */
    private fun clan(name: String, tile: Tile): Pair<Player, Player> {
        val owner = createPlayer(tile, name)
        owner.clan = owner.ownClan
        val member = member(owner, "${name}_member", ClanRank.Recruit)
        // Arrive from outside so they're counted in
        owner.tele(Tile(3135, 3630))
        tick()
        owner.tele(tile)
        member.tele(tile.addY(1))
        tick()
        return owner to member
    }

    private fun member(owner: Player, name: String, rank: ClanRank): Player {
        val clan = owner.ownClan!!
        val player = createPlayer(Tile(3135, 3628), name)
        clan.friends = clan.friends + (player.accountName to rank)
        player.clan = clan
        return player
    }
}
