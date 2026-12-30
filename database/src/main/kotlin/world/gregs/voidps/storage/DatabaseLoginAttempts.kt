package world.gregs.voidps.storage

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.transactions.transaction
import world.gregs.voidps.network.login.LoginAttempts
import world.gregs.voidps.storage.DatabaseWorlds.Companion.now

/**
 * Counts failed logins to any world together, so moving between worlds doesn't allow more guesses
 */
internal class DatabaseLoginAttempts(
    private val accountLimit: Int = 5,
    private val addressLimit: Int = 20,
    private val window: Long = 5 * 60_000L,
) : LoginAttempts() {

    override fun blocked(account: String, address: String): Boolean = transaction {
        val now = now()
        exceeded(accountKey(account), accountLimit, now) || exceeded(addressKey(address), addressLimit, now)
    }

    override fun failed(account: String, address: String) = transaction {
        val now = now()
        LoginAttemptsTable.deleteWhere { start less now - window }
        for (key in listOf(accountKey(account), addressKey(address))) {
            val counted = LoginAttemptsTable.update({ LoginAttemptsTable.key eq key }) {
                it.update(count) { count + 1 }
            }
            if (counted == 0) {
                LoginAttemptsTable.insert {
                    it[LoginAttemptsTable.key] = key
                    it[count] = 1
                    it[start] = now
                }
            }
        }
    }

    override fun succeeded(account: String) {
        transaction {
            LoginAttemptsTable.deleteWhere { key eq accountKey(account) }
        }
    }

    private fun exceeded(key: String, limit: Int, now: Long): Boolean {
        val row = LoginAttemptsTable.selectAll().where { LoginAttemptsTable.key eq key }.singleOrNull() ?: return false
        return now - row[LoginAttemptsTable.start] < window && row[LoginAttemptsTable.count] >= limit
    }

    private fun accountKey(account: String) = "account:${account.lowercase()}"

    private fun addressKey(address: String) = "address:$address"
}
