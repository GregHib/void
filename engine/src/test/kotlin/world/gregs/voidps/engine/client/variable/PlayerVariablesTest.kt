package world.gregs.voidps.engine.client.variable

import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.config.VariableDefinition
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.sendVarbit
import world.gregs.voidps.network.login.protocol.encode.sendVarp

internal class PlayerVariablesTest {

    private lateinit var variables: PlayerVariables
    private lateinit var client: Client
    private lateinit var data: MutableMap<String, Any>

    @BeforeEach
    fun setup() {
        client = mockk(relaxed = true)
        data = mutableMapOf()
        variables = PlayerVariables(mockk<Player>(relaxed = true), data)
        variables.client = client
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.VarpEncoderKt")
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.VarbitEncoderKt")
    }

    @AfterEach
    fun teardown() {
        unmockkStatic("world.gregs.voidps.network.login.protocol.encode.VarpEncoderKt")
        unmockkStatic("world.gregs.voidps.network.login.protocol.encode.VarbitEncoderKt")
        VariableDefinitions.clear()
    }

    @Test
    fun `Send all sends negative varp default`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1112, IntValues, -1, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarp(1112, -1) }
    }

    @Test
    fun `Send all sends mapped negative varp default`() {
        // Given
        val values = VariableValues(mapOf("offers" to -1, "buy" to 0, "sell" to 1), "map", "offers")
        val variable = VariableDefinition.VarpDefinition(1113, values, "offers", true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarp(1113, -1) }
    }

    @Test
    fun `Send all sends negative varbit default`() {
        // Given
        val variable = VariableDefinition.VarbitDefinition(53, IntValues, -1, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarbit(53, -1) }
    }

    @Test
    fun `Send all sends positive varp default`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(42, BooleanValues, true, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarp(42, 1) }
    }

    @Test
    fun `Send all omits zero varp default`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1110, IntValues, 0, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 0) { client.sendVarp(any(), any()) }
    }

    @Test
    fun `Send all sends stored value differing from default`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1112, IntValues, -1, true, true)
        data[KEY] = 0
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarp(1112, 0) }
    }

    @Test
    fun `Send all sends stored non-zero default`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1112, IntValues, -1, true, true)
        data[KEY] = -1
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.sendAll()
        // Then
        verify(exactly = 1) { client.sendVarp(1112, -1) }
    }

    @Test
    fun `Setting an unstored default sends it`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1110, IntValues, 0, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.set(KEY, 0)
        // Then
        verify(exactly = 1) { client.sendVarp(1110, 0) }
    }

    @Test
    fun `Setting a stored value back to default sends it once`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1110, IntValues, 0, true, true)
        data[KEY] = 5
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.set(KEY, 0)
        // Then
        verify(exactly = 1) { client.sendVarp(1110, 0) }
    }

    @Test
    fun `Setting an unchanged value sends it again`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1110, IntValues, 0, true, true)
        data[KEY] = 5
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.set(KEY, 5)
        // Then
        verify(exactly = 1) { client.sendVarp(1110, 5) }
    }

    @Test
    fun `Setting without refresh doesn't send`() {
        // Given
        val variable = VariableDefinition.VarpDefinition(1110, IntValues, 0, true, true)
        VariableDefinitions.set(mapOf(KEY to variable))
        // When
        variables.set(KEY, 0, refresh = false)
        // Then
        verify(exactly = 0) { client.sendVarp(any(), any()) }
    }

    companion object {
        private const val KEY = "key"
    }
}
