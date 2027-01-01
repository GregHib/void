package world.gregs.config

import java.io.*
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Methods for reading and writing toml configuration files
 */
object Config {

    fun fileReader(path: String, maxStringLength: Int = 100, block: ConfigReader.() -> Unit) {
        ConfigReader(BufferedInputStream(FileInputStream(path)), maxStringLength, path).use(block)
    }

    fun fileReader(file: File, maxStringLength: Int = 100, block: ConfigReader.() -> Unit) {
        ConfigReader(BufferedInputStream(FileInputStream(file)), maxStringLength, file.path).use(block)
    }

    fun stringReader(string: String, maxStringLength: Int = 100, block: ConfigReader.() -> Unit) {
        ConfigReader(BufferedInputStream(string.byteInputStream()), maxStringLength).use(block)
    }

    fun fileWriter(path: String, block: Writer.() -> Unit) {
        BufferedWriter(FileWriter(path)).use { output ->
            block.invoke(output)
        }
    }

    fun fileWriter(file: File, block: Writer.() -> Unit) {
        BufferedWriter(FileWriter(file)).use { output ->
            block.invoke(output)
        }
    }

    fun atomicFileWriter(file: File, block: Writer.() -> Unit) {
        val temp = File(file.absoluteFile.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use { stream ->
            val output = BufferedWriter(OutputStreamWriter(stream))
            block.invoke(output)
            output.flush()
            stream.fd.sync()
        }
        replace(temp, file)
    }

    // Windows won't replace a file while something else has it open, so wait for them to close it
    private fun replace(source: File, target: File) {
        var attempt = 1
        while (true) {
            try {
                try {
                    Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                return
            } catch (e: AccessDeniedException) {
                if (attempt >= 10) {
                    throw e
                }
                Thread.sleep(attempt++ * 10L)
            }
        }
    }

    fun stringWriter(block: Writer.() -> Unit): String {
        val stringWriter = StringWriter()
        BufferedWriter(stringWriter).use { output ->
            block.invoke(output)
        }
        return stringWriter.buffer.toString()
    }
}
