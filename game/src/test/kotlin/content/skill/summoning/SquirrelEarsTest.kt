package content.skill.summoning

import WorldTest
import containsMessage
import content.skill.summoning.pet.pet
import dialogueContinue
import io.mockk.*
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.GraphicDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.TimerApi
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.zone.GraphicAddition
import world.gregs.voidps.network.login.protocol.encode.zone.ZoneUpdate
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import java.util.concurrent.TimeUnit

class SquirrelEarsTest : WorldTest() {

    @Test
    fun `summons both squirrel minions from worn ears`() {
        assertEquals(1180, GraphicDefinitions.get("squirrel_minion_dismiss").id)
        assertEquals(8372, AnimationDefinitions.get("expression_rodent_happy").id)
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        check(player.equipment[EquipSlot.Hat.index].def["worn_option_1", ""] == "Summon Minion") {
            "Worn option: ${player.equipment[EquipSlot.Hat.index].def["worn_option_1", ""]}"
        }

        player.summon()
        tick()

        val minions = player.squirrels()
        assertEquals(
            setOf("charlie_the_squirrel_pet_easter_2010", "fluffy_pet_easter_2010"),
            minions.map { it.id }.toSet(),
        )
        assertTrue(player.timers.contains("squirrel_minions"))
        assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
    }

    @Test
    fun `dismissing either squirrel removes both and starts the cooldown`() {
        listOf(CHARLIE, FLUFFY).forEachIndexed { index, id ->
            val player = createPlayer(Tile(3200, 3200 + index * 20), "dismiss_$id")
            player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
            player.summon()
            tick(2)
            val squirrel = NPCs.first { it.ownerIndex == player.index && it.id == id }
            squirrel.tile = player.tile

            player.npcOption(squirrel, "Dismiss")
            tick(3)

            assertEquals(0, player.squirrels().size)
            assertTrue(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
            assertFalse(player.timers.contains("squirrel_minions"))

            player.summon()
            tick()
            assertEquals(0, player.squirrels().size)
        }
    }

    @Test
    fun `dismissing the follower also removes the squirrel tied to it`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        player.dismissFamiliar()
        tick()

        assertEquals(0, player.squirrels().size)
        assertTrue(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
    }

    @Test
    fun `summoning twice in one tick only summons one pair`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")

        player.summon()
        player.summon()
        tick()

        assertEquals(2, player.squirrels().size)
    }

    @Test
    fun `Charlie follows the player and Fluffy follows Charlie`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()
        val charlie = player.follower!!
        val fluffy = NPCs.first { it.id == FLUFFY && it.ownerIndex == player.index }

        assertEquals(CHARLIE, charlie.id)
        assertEquals(player, (charlie.mode as Follow).target)
        assertEquals(charlie, (fluffy.mode as Follow).target)

        player.tele(3200, 3240)
        tick(5)

        assertTrue(charlie.tile.distanceTo(player.tile) <= 2) { "Charlie at ${charlie.tile}" }
        assertTrue(fluffy.tile.distanceTo(player.tile) <= 3) { "Fluffy at ${fluffy.tile}" }
    }

    @Test
    fun `squirrel minions block familiar and pet summoning`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        player.summonFamiliar(NPCDefinitions.get("spirit_wolf_familiar"), restart = false)
        assertEquals(CHARLIE, player.follower?.id)
    }

    @Test
    fun `squirrel minions block ordinary pet summoning`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        player.inventory.add("pet_kitten")
        player.itemOption("Drop", "pet_kitten")
        tick(3)

        assertTrue(player.inventory.contains("pet_kitten"))
        assertNull(player.pet)
        assertTrue(player.containsMessage("You already have a follower."))
    }

    @Test
    fun `logging out removes the squirrels and starts a saved cooldown`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        Despawn.player(player)
        tick()

        assertEquals(0, player.squirrels().size)
        assertFalse(player.timers.contains("squirrel_minions"))
        assertTrue((player.variables as PlayerVariables).data.containsKey("squirrel_minion_cooldown"))
    }

    @Test
    fun `squirrels use transcript dialogue for owner and other players`() {
        val owner = createPlayer(Tile(3200, 3200))
        owner.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        owner.summon()
        tick()
        val fluffy = NPCs.first { it.ownerIndex == owner.index && it.id == "fluffy_pet_easter_2010" }

        fluffy.tile = owner.tile
        owner.npcOption(fluffy, "Talk-to")
        tick()
        assertTrue(owner.dialogue?.startsWith("dialogue_chat") == true)
        owner.skipDialogues()
        assertNull(owner.dialogue)

        val charlie = NPCs.first { it.ownerIndex == owner.index && it.id == "charlie_the_squirrel_pet_easter_2010" }
        charlie.tile = owner.tile
        owner.npcOption(charlie, "Talk-to")
        tick()
        assertTrue(owner.dialogue?.startsWith("dialogue_npc_chat") == true)
        assertTrue(charlie.visuals.say.text.isEmpty())
        owner.skipDialogues()
        assertNull(owner.dialogue)

        val other = createPlayer(Tile(3200, 3201))
        fluffy.tile = other.tile
        other.npcOption(fluffy, "Talk-to")
        tick()
        assertTrue(other.dialogue?.startsWith("dialogue_chat") == true)
        other.skipDialogues()
        assertNull(other.dialogue)

        charlie.tile = other.tile
        val interfaces = spyk(other.interfaces)
        other.interfaces = interfaces
        val lines = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(lines)) } answers { callOriginal() }
        val animations = mutableListOf<Int>()
        every { interfaces.sendAnimation(any(), any(), capture(animations)) } answers { callOriginal() }
        other.npcOption(charlie, "Talk-to")
        tick()
        assertTrue(other.dialogue?.startsWith("dialogue_chat") == true)
        other.dialogueContinue()
        assertTrue(lines.contains("Hello. You smell nice.")) {
            "Captured dialogue lines: $lines"
        }
        assertTrue(animations.contains(AnimationDefinitions.get("expression_rodent_happy").id)) {
            "Captured chathead animations: $animations"
        }
        other.skipDialogues()
        assertNull(other.dialogue)
    }

    @Test
    fun `fluffy overhead timer starts and is stopped with minions`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        assertTrue(player.timers.contains("squirrel_charlie_overhead"))
        assertTrue(player.timers.contains("squirrel_fluffy_overhead"))
        assertTrue(
            player.timers.remaining("squirrel_charlie_overhead") in
                (TimeUnit.SECONDS.toTicks(30) - 1)..TimeUnit.SECONDS.toTicks(60),
        )
        assertTrue(
            player.timers.remaining("squirrel_fluffy_overhead") in
                (TimeUnit.SECONDS.toTicks(30) - 1)..TimeUnit.SECONDS.toTicks(60),
        )
        val fluffy = NPCs.first { it.ownerIndex == player.index && it.id == "fluffy_pet_easter_2010" }
        fluffy.tile = player.tile
        player.npcOption(fluffy, "Dismiss")
        tick(3)

        assertFalse(player.timers.contains("squirrel_charlie_overhead"))
        assertFalse(player.timers.contains("squirrel_fluffy_overhead"))
    }

    @Test
    fun `squirrels independently speak overhead while following`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        TimerApi.tick(player, "squirrel_charlie_overhead")
        val charlie = player.squirrels().first { it.id == CHARLIE }
        val fluffy = player.squirrels().first { it.id == FLUFFY }
        assertTrue(charlie.visuals.say.text.isNotEmpty())
        assertTrue(fluffy.visuals.say.text.isEmpty())

        TimerApi.tick(player, "squirrel_fluffy_overhead")
        assertTrue(fluffy.visuals.say.text.isNotEmpty())
    }

    @Test
    fun `lifetime expiry removes minions without timer lookup failure`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.summon()
        tick()

        mockkObject(ZoneBatchUpdates)
        try {
            tick(TimeUnit.MINUTES.toTicks(2))
            assertEquals(2, player.squirrels().size)
            assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))

            tick(TimeUnit.MINUTES.toTicks(1))

            assertEquals(0, player.squirrels().size)
            assertFalse(player.timers.contains("squirrel_minions"))
            assertTrue(player.hasClock("squirrel_minion_cooldown", epochSeconds()))

            val updates = mutableListOf<ZoneUpdate>()
            verify { ZoneBatchUpdates.add(any<Zone>(), capture(updates)) }
            val smoke = updates.filterIsInstance<GraphicAddition>()
            assertEquals(2, smoke.count { it.id == GraphicDefinitions.get("squirrel_minion_dismiss").id })
        } finally {
            unmockkObject(ZoneBatchUpdates)
        }
    }

    private fun Player.summon() {
        itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
    }

    private fun Player.squirrels(): List<NPC> = NPCs.filter { it.ownerIndex == index && (it.id == CHARLIE || it.id == FLUFFY) }

    private companion object {
        const val CHARLIE = "charlie_the_squirrel_pet_easter_2010"
        const val FLUFFY = "fluffy_pet_easter_2010"
    }
}
