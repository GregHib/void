package world.gregs.voidps.storage

import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import world.gregs.voidps.engine.data.AbuseReport
import world.gregs.voidps.engine.data.Offence
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals

class DatabaseStorageTest :
    StorageTest(),
    DatabaseTest {

    override val storage = DatabaseStorage()

    @Test
    fun `Store an abuse report`() {
        val report = AbuseReport(
            reporter = "mod_steve",
            reported = "Durial321",
            rule = 6,
            ruleName = "Macroing",
            mute = true,
            suggestion = "extra info",
            time = 1234567890,
            evidence = listOf("[00:00:01] public: free armour trimming", "[00:00:02] public: selling gf"),
        )

        storage.saveReport(report)

        transaction {
            val row = ReportsTable.selectAll().single()
            assertEquals(report.reporter, row[ReportsTable.reporter])
            assertEquals(report.reported, row[ReportsTable.reported])
            assertEquals(report.rule, row[ReportsTable.rule])
            assertEquals(report.ruleName, row[ReportsTable.ruleName])
            assertEquals(report.mute, row[ReportsTable.mute])
            assertEquals(report.suggestion, row[ReportsTable.suggestion])
            assertEquals(report.time, row[ReportsTable.time])
            assertEquals(report.evidence, row[ReportsTable.evidence])
        }
    }

    @Test
    fun `Accounts created at the same time all succeed`() {
        val threads = Executors.newFixedThreadPool(8)
        try {
            val created = threads.invokeAll((0 until 80).map { i -> Callable { !storage.exists("new$i") && storage.create(save.copy(name = "new$i", offers = emptyArray())) } })
            assertEquals(80, created.count { it.get() })
        } finally {
            threads.shutdownNow()
        }
    }

    @Test
    fun `Only one of the same name is created at the same time`() {
        val threads = Executors.newFixedThreadPool(8)
        try {
            val created = threads.invokeAll((0 until 16).map { i -> Callable { storage.create(save.copy(name = if (i % 2 == 0) "Same" else "same", offers = emptyArray())) } })
            assertEquals(1, created.count { it.get() })
        } finally {
            threads.shutdownNow()
        }
    }

    @Test
    fun `Store and take back offences`() {
        storage.save(listOf(save))
        val offence = Offence(save.name.uppercase(), "mod_steve", Offence.MUTE, 15, "Scamming", 100, 200, "15:900", listOf("[00:00:01] public: free armour trimming"))
        storage.saveOffence(offence)
        storage.saveOffence(offence.copy(expires = 50))
        storage.saveOffence(offence.copy(type = Offence.BAN, blackMark = null, expires = Int.MAX_VALUE))
        assertThrows<IllegalStateException> {
            storage.saveOffence(offence.copy(account = "nobody"))
        }

        val offences = storage.offences(save.name)
        assertEquals(3, offences.size)
        assertEquals(offence.copy(account = save.name, id = offences.first().id), offences.first())

        storage.endOffences(save.name, Offence.MUTE, 150)
        assertEquals(listOf(150, 50, Int.MAX_VALUE), storage.offences(save.name).map { it.expires })

        storage.liftOffence(offences.last().id, 160)
        storage.liftOffence(offences.last().id, 170)
        assertEquals(listOf(null, null, 160), storage.offences(save.name).map { it.lifted })
        assertEquals(emptyList(), storage.offences("nobody"))
    }

    @Test
    fun `Saving variable with invalid format throws exception`() {
        assertThrows<IllegalArgumentException> {
            storage.save(listOf(save.copy(variables = mapOf("invalid_float" to 0.2f))))
        }
    }

    @Test
    fun `Load variable with invalid format throws exception`() {
        storage.save(listOf(save))
        transaction {
            val id = AccountsTable.selectAll().where { AccountsTable.name eq save.name }.first()[AccountsTable.id]
            VariablesTable.insert {
                it[playerId] = id
                it[name] = "invalid"
                it[type] = -1
            }
        }
        assertThrows<IllegalArgumentException> {
            storage.load(save.name)
        }
    }

    @Test
    fun `Load variable with missing value throws null pointer`() {
        storage.save(listOf(save))
        transaction {
            val id = AccountsTable.selectAll().where { AccountsTable.name eq save.name }.first()[AccountsTable.id]
            VariablesTable.insert {
                it[playerId] = id
                it[name] = "invalid"
                it[type] = 1
            }
        }
        assertThrows<NullPointerException> {
            storage.load(save.name)
        }
    }
}
