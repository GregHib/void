package world.gregs.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.FileInputStream
import kotlin.concurrent.thread

class ConfigFileWriterTest {

    @Test
    fun `Atomic write replaces a file which is being read`(@TempDir directory: File) {
        val file = directory.resolve("save.toml")
        file.writeText("old")
        val stream = FileInputStream(file)
        val reader = thread {
            Thread.sleep(50)
            stream.close()
        }

        Config.atomicFileWriter(file) { write("new") }

        reader.join()
        assertEquals("new", file.readText())
    }
}
