package content.skill.summoning

import WorldTest
import containsMessage
import content.skill.summoning.pet.pet
import dialogueContinue
import io.mockk.*
import itemOption
import messages
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.GraphicDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.npc.NPCs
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

        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        assertTrue(player.hasSquirrelMinions())
        val minions = NPCs.filter { it.ownerIndex == player.index }
        assertEquals(
            setOf("charlie_the_squirrel_pet_easter_2010", "fluffy_pet_easter_2010"),
            minions.map { it.id }.toSet(),
        )
        assertTrue(minions.all { it.tile != player.tile && it.tile.distanceTo(player.tile) <= 8 })
        assertEquals(2, minions.map { it.tile }.toSet().size)
        assertTrue(player.timers.contains("squirrel_minions"))
        assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
    }

    @Test
    fun `dismissal removes both minions and allows immediate resummoning`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick(TimeUnit.MINUTES.toTicks(1))
        val squirrel = NPCs.first { it.ownerIndex == player.index && it.id == "charlie_the_squirrel_pet_easter_2010" }
        squirrel.tile = player.tile

        player.npcOption(squirrel, "Dismiss")
        tick(3)

        assertFalse(player.hasSquirrelMinions())
        assertEquals(0, NPCs.count { it.ownerIndex == player.index && it.id in setOf("charlie_the_squirrel_pet_easter_2010", "fluffy_pet_easter_2010") })
        assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))

        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()
        assertTrue(player.hasSquirrelMinions())
    }

    @Test
    fun `squirrel minions block familiar and pet summoning`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        assertTrue(player.hasSquirrelMinions())
        player.summonFamiliar(NPCDefinitions.get("spirit_wolf_familiar"), restart = false)
        assertNull(player.follower)
    }

    @Test
    fun `squirrel minions block ordinary pet summoning`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        player.inventory.add("pet_kitten")
        player.itemOption("Drop", "pet_kitten")
        tick(3)

        assertTrue(player.inventory.contains("pet_kitten"))
        assertNull(player.pet)
        assertTrue(player.containsMessage("You already have a follower."))
    }

    @Test
    fun `player despawn removes squirrel minions without starting cooldown`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        Despawn.player(player)
        tick()

        assertFalse(player.hasSquirrelMinions())
        assertEquals(0, NPCs.count { it.ownerIndex == player.index && it.id.endsWith("_squirrel_pet_easter_2010") })
        assertFalse(player.timers.contains("squirrel_minions"))
        assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
    }

    @Test
    fun `summoning fails when no safe spawn tile is available`() {
        val player = createPlayer(Tile(3200, 3200))
        (-1..1).flatMap { x ->
            (-1..1).map { y -> x to y }
        }.filterNot { pair -> pair.first == 0 && pair.second == 0 }
            .forEach { pair -> createObject("inviswall", player.tile.add(pair.first, pair.second)) }
        tick()

        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        assertFalse(player.hasSquirrelMinions())
        assertTrue(player.containsMessage("You cannot summon your squirrels at this time."))
    }

    @Test
    fun `squirrels use transcript dialogue for owner and other players`() {
        val owner = createPlayer(Tile(3200, 3200))
        owner.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        owner.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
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
        other.npcOption(charlie, "Talk-to")
        tick()
        assertTrue(other.dialogue?.startsWith("dialogue_chat") == true)
        other.dialogueContinue()
        assertTrue(lines.contains("Hello. You smell nice.")) {
            "Captured dialogue lines: $lines"
        }
        other.skipDialogues()
        assertNull(other.dialogue)
    }

    @Test
    fun `fluffy overhead timer starts and is stopped with minions`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        assertTrue(player.timers.contains("squirrel_minion_charlie_overhead"))
        assertTrue(player.timers.contains("squirrel_minion_fluffy_overhead"))
        assertTrue(
            player.timers.remaining("squirrel_minion_charlie_overhead") in
                (TimeUnit.SECONDS.toTicks(30) - 1)..TimeUnit.SECONDS.toTicks(60),
        )
        assertTrue(
            player.timers.remaining("squirrel_minion_fluffy_overhead") in
                (TimeUnit.SECONDS.toTicks(30) - 1)..TimeUnit.SECONDS.toTicks(60),
        )
        val fluffy = NPCs.first { it.ownerIndex == player.index && it.id == "fluffy_pet_easter_2010" }
        fluffy.tile = player.tile
        player.npcOption(fluffy, "Dismiss")
        tick(3)

        assertFalse(player.timers.contains("squirrel_minion_charlie_overhead"))
        assertFalse(player.timers.contains("squirrel_minion_fluffy_overhead"))
    }

    @Test
    fun `squirrels independently speak overhead while following`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        TimerApi.tick(player, "squirrel_minion_charlie_overhead")
        val charlie = player.squirrelMinions.first { it.id == "charlie_the_squirrel_pet_easter_2010" }
        val fluffy = player.squirrelMinions.first { it.id == "fluffy_pet_easter_2010" }
        assertTrue(charlie.visuals.say.text.isNotEmpty())
        assertTrue(fluffy.visuals.say.text.isEmpty())

        TimerApi.tick(player, "squirrel_minion_fluffy_overhead")
        assertTrue(fluffy.visuals.say.text.isNotEmpty())
    }

    @Test
    fun `lifetime expiry removes minions without timer lookup failure`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        mockkObject(ZoneBatchUpdates)
        try {
            tick(TimeUnit.MINUTES.toTicks(2))
            assertTrue(player.hasSquirrelMinions())
            assertFalse(player.hasClock("squirrel_minion_cooldown", epochSeconds()))

            tick(TimeUnit.MINUTES.toTicks(1))

            assertFalse(player.hasSquirrelMinions())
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

    @Test
    fun `cooldown prevents resummoning after logout and login`() {
        val player = createPlayer(Tile(3200, 3200))
        player.equipment.set(EquipSlot.Hat.index, "squirrel_ears")
        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick(TimeUnit.MINUTES.toTicks(3))

        assertTrue(player.hasClock("squirrel_minion_cooldown", epochSeconds()))
        Despawn.player(player)
        Spawn.player(player)

        player.itemOption(
            "Summon Minion",
            "squirrel_ears",
            id = "worn_equipment",
            component = "hat_slot",
            optionIndex = 1,
            inventory = "worn_equipment",
            slot = EquipSlot.Hat.index,
        )
        tick()

        assertFalse(player.hasSquirrelMinions())
        assertTrue(player.messages.any { it == "You have to wait 30 minutes before summoning your squirrels again." })
    }
}
