package world.gregs.voidps.engine.client.ui

import io.mockk.verify
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.network.login.protocol.encode.closeInterface
import world.gregs.voidps.network.login.protocol.encode.openInterface

internal class InterfacesTest : InterfaceTest() {

    @Test
    fun `Unknown interfaces throw exceptions`() {
        val name = "unknown"
        InterfaceDefinitions.clear()
        assertFalse(interfaces.contains(name))
        assertNull(interfaces.get(name))
        assertFalse(interfaces.close(name))
        assertFalse(interfaces.open(name))
        verify(exactly = 0) {
            client.closeInterface(any())
            InterfaceApi.close(any(), any())
            client.openInterface(any(), any(), any())
            InterfaceApi.open(any(), any())
        }
    }

    @Test
    fun `Unopened interface can't be interacted`() {
        val name = "zero"
        InterfaceDefinitions.set(arrayOf(InterfaceDefinition(type = "type")), mapOf(name to 0), emptyMap())
        assertFalse(interfaces.contains(name))
        assertFalse(interfaces.close(name))
        assertFalse(interfaces.remove(name))
        assertNull(interfaces.get("type"))
        verify(exactly = 0) {
            client.closeInterface(any())
            InterfaceApi.close(any(), any())
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Invalid interface`(resizable: Boolean) {
        interfaces.resizable = resizable
        val name = "zero"
        InterfaceDefinitions.clear()
        assertFalse(interfaces.open(name))
    }

    @Test
    fun `Interfaces of the same type replace each other across different parts of the screen`() {
        val frame = InterfaceDefinition(id = 0, stringId = "frame", type = "root", fixed = -1, resizable = -1)
        val slotOne = InterfaceDefinition.pack(0, 6)
        val slotTwo = InterfaceDefinition.pack(0, 7)
        val one = InterfaceDefinition(id = 1, stringId = "one", type = "overlay", fixed = slotTwo, resizable = slotOne)
        val two = InterfaceDefinition(id = 2, stringId = "two", type = "overlay", fixed = slotTwo, resizable = slotTwo)
        InterfaceDefinitions.set(arrayOf(frame, one, two), mapOf("frame" to 0, "one" to 1, "two" to 2), emptyMap())
        interfaces.resizable = true
        interfaces.open("frame")
        interfaces.open("one")
        interfaces.open("two")
        assertTrue(interfaces.contains("two"))
        assertFalse(interfaces.contains("one"))
        verify(exactly = 1) { client.closeInterface(slotOne) }
        interfaces.resizable = false
        interfaces.open("one")
        // Opening in the same place already replaces it on the client
        verify(exactly = 0) { client.closeInterface(slotTwo) }
    }
}
