package content.social.report

import WorldTest
import containsMessage
import content.bot.Bot
import content.social.chat.ChatHistory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.Offence
import world.gregs.voidps.engine.data.Reports
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import world.gregs.voidps.network.login.registration.RegistrationResponse
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class PunishmentsTest : WorldTest() {

    @BeforeEach
    fun clearOffences() {
        offences.clear()
    }

    @Test
    fun `Black marks accumulate up to the permanent punishment limit`() = runTest {
        val player = createPlayer(name = "offender")

        repeat(BLACK_MARK_LIMIT) {
            player.addBlackMark(Rule.MacroingOrUseOfBots)
        }

        assertEquals(BLACK_MARK_LIMIT, player.blackMarks)
    }

    @Test
    fun `Expired black marks degrade`() = runTest {
        val player = createPlayer(name = "offender")
        player["black_marks"] = listOf("7:1", "15:$PERMANENT")

        assertEquals(1, player.blackMarks)
        assertEquals(listOf("15:$PERMANENT"), player.activeBlackMarks())
    }

    @Test
    fun `Real world trading marks never expire`() = runTest {
        val player = createPlayer(name = "offender")

        player.addBlackMark(Rule.BreakingRealWorldLaws)

        assertTrue(player.activeBlackMarks().single().endsWith(":$PERMANENT"))
    }

    @Test
    fun `Mute adds a black mark`() = runTest {
        val player = createPlayer(name = "offender")

        player.mute()

        assertEquals(1, player.blackMarks)
    }

    @Test
    fun `Mute for a report records the rule broken`() = runTest {
        val player = createPlayer(name = "offender")

        player.mute(rule = Rule.Scamming)

        assertTrue(player.activeBlackMarks().single().startsWith("${Rule.Scamming.id}:"))
    }

    @Test
    fun `Ban adds a black mark`() = runTest {
        val player = createPlayer(name = "offender")

        player.ban()

        assertEquals(1, player.blackMarks)
    }

    @Test
    fun `Punished player is saved straight away`() = runTest {
        settings["storage.disabled"] = "false"
        val player = createPlayer(name = "offender")
        val saveQueue = SaveQueue(mockk(relaxed = true))

        Punishments(get(), get(), get(), Worlds.Single, saveQueue, reports).punish(moderator, "offender", Punishment.Mute)

        assertTrue(player.isMuted)
        assertTrue(saveQueue.saving("offender"))
    }

    @Test
    fun `Banned player flag`() = runTest {
        val player = createPlayer(name = "offender")
        assertFalse(player.isBanned)

        player.ban(48)
        assertTrue(player.isBanned)

        player.unban()
        assertFalse(player.isBanned)

        player.permBan()
        assertTrue(player.isBanned)
    }

    @Test
    fun `Player on another world is punished there`() = runTest {
        val worlds = worlds()
        createAccount("offender")
        every { worlds.world("offender") } returns 2
        every { worlds.send("punish", *anyVararg(), world = 2) } answers {
            received.getValue("punished").invoke(listOf("1", "4"))
        }

        assertEquals(4, punishments(worlds).punish(moderator, "offender", Punishment.Mute, 5, Rule.Scamming))

        verify(exactly = 1) { worlds.send("punish", "16", "1", "offender", "Mute", "5", "${Rule.Scamming.id}", "moderator", world = 2) }
        assertNull(get<Storage>().load("offender")!!.variables["muted_until"])
    }

    @Test
    fun `Account is punished here if its world doesn't have it`() = runTest {
        val worlds = worlds()
        createAccount("offender")
        every { worlds.world("offender") } returns 2
        every { worlds.send("punish", *anyVararg(), world = 2) } answers {
            received.getValue("punished").invoke(listOf("1", "-1"))
        }

        assertEquals(0, punishments(worlds).punish(moderator, "offender", Punishment.Mute))
        assertTrue(get<Storage>().load("offender")!!.variables.containsKey("muted_until"))
    }

    @Test
    fun `Account isn't punished again here if its world doesn't answer`() = runTest {
        val worlds = worlds()
        createAccount("offender")
        every { worlds.world("offender") } returns 2

        assertNull(punishments(worlds).punish(moderator, "offender", Punishment.Mute))

        assertFalse(get<Storage>().load("offender")!!.variables.containsKey("muted_until"))
        assertTrue(moderator.containsMessage("The world 'offender' is on didn't answer."))
    }

    @Test
    fun `Player is punished instead of a bot with their name`() = runTest {
        createAccount("offender")
        val bot = createPlayer(name = "shared_bot_1:offender")
        bot["bot"] = Bot(bot)
        bot["display_name"] = "offender"

        assertEquals(0, punishments(worlds()).punish(moderator, "offender", Punishment.Ban))

        assertFalse(bot.isBanned)
        assertEquals(1, punishments(worlds()).punish(moderator, "offender", Punishment.Ban))
    }

    @Test
    fun `World which stopped isn't asked`() = runTest {
        val worlds = worlds()
        createAccount("offender")
        every { worlds.world("offender") } returns 3

        assertEquals(0, punishments(worlds).punish(moderator, "offender", Punishment.Ban))

        verify(exactly = 0) { worlds.send(any(), *anyVararg(), world = any()) }
    }

    @Test
    fun `Punishments are kept with their evidence`() = runTest {
        val player = createPlayer(name = "offender")
        ChatHistory.add(player, "public", "free armour trimming")

        punishments(worlds()).punish(moderator, "offender", Punishment.Mute, 5, Rule.Scamming)

        val offence = offences.single()
        assertEquals("offender", offence.account)
        assertEquals("moderator", offence.moderator)
        assertEquals(Offence.MUTE, offence.type)
        assertEquals(Rule.Scamming.title, offence.ruleName)
        assertEquals(player["muted_until", 0], offence.expires)
        assertEquals(player.activeBlackMarks().single(), offence.blackMark)
        assertTrue(offence.evidence.single().endsWith("public: free armour trimming"))
    }

    @Test
    fun `Offline bans are kept`() = runTest {
        createAccount("absentee")

        punishments(worlds()).punish(moderator, "absentee", Punishment.Ban)

        val offence = offences.single()
        assertEquals(Offence.BAN, offence.type)
        assertEquals("Moderator discretion", offence.ruleName)
        val variables = get<Storage>().load("absentee")!!.variables
        assertEquals(variables["banned_until"], offence.expires)
        assertEquals(variables["black_marks"], listOf(offence.blackMark))
    }

    @Test
    fun `Permanent punishments are only kept when given`() = runTest {
        val player = createPlayer(name = "offender")
        val punishments = punishments(worlds())

        punishments.punish(moderator, "offender", Punishment.PermMute)
        assertTrue(offences.isEmpty())

        repeat(BLACK_MARK_LIMIT) {
            player.addBlackMark()
        }
        punishments.punish(moderator, "offender", Punishment.PermMute)
        assertEquals(PERMANENT, offences.single().expires)
        assertNull(offences.single().blackMark)
    }

    @Test
    fun `Unmuting ends mutes on record`() = runTest {
        createPlayer(name = "offender")

        punishments(worlds()).punish(moderator, "offender", Punishment.Unmute)

        verify(exactly = 1) { reports.end("offender", Offence.MUTE, any()) }
        assertTrue(offences.isEmpty())
    }

    @Test
    fun `Offence is kept by the world the player is on`() = runTest {
        val worlds = worlds()
        createPlayer(name = "offender")
        punishments(worlds)

        received.getValue("punish").invoke(listOf("2", "7", "offender", "Mute", "5", "${Rule.Scamming.id}", "mod_steve"))

        assertEquals("mod_steve", offences.single().moderator)
    }

    @Test
    fun `Another world can punish players here`() = runTest {
        val worlds = worlds()
        punishments(worlds)
        val player = createPlayer(name = "offender")

        received.getValue("punish").invoke(listOf("2", "7", "offender", "Mute", "5", "${Rule.Scamming.id}"))
        assertTrue(player.isMuted)
        assertTrue(player.activeBlackMarks().single().startsWith("${Rule.Scamming.id}:"))
        verify { worlds.send("punished", "7", "0", world = 2) }

        received.getValue("punish").invoke(listOf("2", "8", "offender", "Ban", "5", ""))
        assertTrue(player.isBanned)
        assertTrue(player["logged_out", false])

        received.getValue("punish").invoke(listOf("2", "9", "stranger", "Mute", "5", ""))
        verify { worlds.send("punished", "9", "-1", world = 2) }
    }

    @Test
    fun `Moderator is told when a player's world can't be reached`() = runTest {
        val storage: AccountStorage = mockk()
        coEvery { storage.edit("offender", any(), any()) } throws IllegalStateException("Account offender is in use on another world.")
        createAccount("offender")

        assertNull(Punishments(storage, get(), get(), Worlds.Single, get(), reports).punish(moderator, "offender", Punishment.Mute))
        assertTrue(moderator.containsMessage("Unable to reach the world 'offender' is on."))

        assertNull(punishments(worlds()).punish(moderator, "nobody", Punishment.Mute))
        assertTrue(moderator.containsMessage("Unable to find player 'nobody'."))
    }

    private val moderator by lazy { createPlayer(name = "moderator") }
    private val offences = mutableListOf<Offence>()
    private val reports: Reports = mockk(relaxed = true) {
        every { queue(capture(offences)) } returns Unit
    }
    private val received = mutableMapOf<String, (List<String>) -> Unit>()

    private fun worlds(): Worlds {
        val worlds: Worlds = mockk(relaxed = true)
        every { worlds.receive(any(), any()) } answers { received[firstArg()] = secondArg() }
        every { worlds.list() } returns listOf(WorldListing(2, 0), WorldListing(16, 0))
        return worlds
    }

    private fun punishments(worlds: Worlds) = Punishments(get(), get(), get(), worlds, get(), reports)

    private suspend fun createAccount(name: String) {
        get<AccountDefinitions>().remove(name)
        File(settings["storage.players.path"] as String, "$name.toml").delete()
        assertEquals(RegistrationResponse.SUCCESS, get<PlayerAccountLoader>().create(name, "hash", displayName = null, "localhost"))
    }
}
