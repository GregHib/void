import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class MainTest {
    @Test
    fun `CI environment detection accepts common enabled values`() {
        assertTrue(Main.isCi("true"))
        assertTrue(Main.isCi("TRUE"))
        assertTrue(Main.isCi("1"))
        assertTrue(Main.isCi("yes"))
        assertTrue(Main.isCi("enabled"))
    }

    @Test
    fun `CI environment detection accepts common disabled values`() {
        assertFalse(Main.isCi(null))
        assertFalse(Main.isCi(""))
        assertFalse(Main.isCi("false"))
        assertFalse(Main.isCi("0"))
        assertFalse(Main.isCi("no"))
        assertFalse(Main.isCi("off"))
    }
}
