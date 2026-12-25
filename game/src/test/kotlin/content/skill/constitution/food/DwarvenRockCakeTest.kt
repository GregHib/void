package content.skill.constitution.food

import WorldTest
import containsMessage
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.combat.killer
import content.entity.player.bank.bank
import floorItemOption
import interfaceOnFloorItem
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class DwarvenRockCakeTest : WorldTest() {

    private val Player.hitpoints: Int
        get() = levels.get(Skill.Constitution)

    private fun take(gloves: String? = null, block: (Player) -> Unit = {}): Player {
        val player = createPlayer(emptyTile)
        if (gloves != null) {
            player.equipment.set(EquipSlot.Hands.index, gloves)
        }
        block(player)
        val cake = createFloorItem("dwarven_rock_cake", emptyTile.addY(1))
        tick()
        player.floorItemOption(cake, "Take")
        tick(3)
        return player
    }

    @ParameterizedTest
    @ValueSource(strings = ["dwarven_rock_cake", "dwarven_rock_cake_cooled"])
    fun `Eating hurts without using up the cake`(cake: String) {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Constitution, 90)
        player.inventory.add(cake)

        player.itemOption("Eat", cake)
        player.itemOption("Eat", cake)
        assertEquals(80, player.hitpoints)

        tick(3)
        player.itemOption("Eat", cake)
        assertEquals(70, player.hitpoints)
        assertEquals(1, player.inventory.count(cake))
    }

    @ParameterizedTest
    @ValueSource(strings = ["dwarven_rock_cake", "dwarven_rock_cake_cooled"])
    fun `Eating can't kill`(cake: String) {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Constitution, 20)
        player.inventory.add(cake)

        player.itemOption("Eat", cake)

        assertEquals(20, player.hitpoints)
        assertTrue(player.inventory.contains(cake))
    }

    @Test
    fun `Eating doesn't take credit from whoever kills you`() {
        val player = createPlayer(emptyTile)
        val opponent = createPlayer(emptyTile.addY(1))
        player.inventory.add("dwarven_rock_cake")

        player.itemOption("Eat", "dwarven_rock_cake")
        player.directHit(opponent, 5)

        assertEquals(85, player.hitpoints)
        assertEquals(opponent, player.killer)
    }

    @Test
    fun `Bare hands are burnt and drop the cake`() {
        val player = take()
        val tile = emptyTile.addY(1)
        assertTrue(FloorItems.at(tile).isEmpty())

        tick(13)

        assertFalse(player.inventory.contains("dwarven_rock_cake"))
        assertEquals(player.name, FloorItems.first(tile, "dwarven_rock_cake").owner)
        assertTrue(player.hitpoints in 80..81) // Might have regenerated since
    }

    @Test
    fun `Cake is still dropped when disconnecting while burnt`() {
        val player = take()
        val tile = emptyTile.addY(1)
        assertTrue(FloorItems.at(tile).isEmpty())

        Despawn.player(player)
        Players.remove(player)
        tick(13)

        assertEquals(player.name, FloorItems.first(tile, "dwarven_rock_cake").owner)
    }

    @Test
    fun `Burnt hands can't kill`() {
        val player = take { it.levels.set(Skill.Constitution, 25) }

        tick(13)

        assertTrue(player.containsMessage("You burn your hands"))
        assertTrue(player.hitpoints >= 25)
    }

    @Test
    fun `Gloves protect from the heat`() {
        val player = take("leather_gloves")

        assertTrue(player.inventory.contains("dwarven_rock_cake"))
        assertEquals(100, player.hitpoints)
    }

    @Test
    fun `Ice gloves cool the cake`() {
        val player = take("ice_gloves")

        assertTrue(player.inventory.contains("dwarven_rock_cake_cooled"))
        assertFalse(player.inventory.contains("dwarven_rock_cake"))
        assertFalse(player.softTimers.contains("rock_cake_cooling"))
    }

    @Test
    fun `Full inventory leaves the cake alone`() {
        val player = take { it.inventory.add("shark", 28) }

        tick(13)

        assertEquals(100, player.hitpoints)
        assertTrue(FloorItems.at(emptyTile.addY(1)).isNotEmpty())
    }

    @Test
    fun `Telegrab takes the cake safely`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("law_rune")
        player.inventory.add("air_rune")
        val cake = createFloorItem("dwarven_rock_cake", emptyTile.addY(3))
        tick()

        player.interfaceOnFloorItem("modern_spellbook", "telekinetic_grab", cake)
        tick(6)

        assertTrue(player.inventory.contains("dwarven_rock_cake"))
        assertEquals(100, player.hitpoints)
    }

    @Test
    fun `Icefiend's dying breath cools carried cakes`() {
        val player = createPlayer(Tile(3004, 3476))
        player.inventory.add("dwarven_rock_cake")
        player.bank.add("dwarven_rock_cake")
        val icefiend = createNPC("icefiend", Tile(3004, 3477))
        tick()

        icefiend.damage(1000, source = player)
        tick(8)

        assertTrue(player.inventory.contains("dwarven_rock_cake_cooled"))
        assertFalse(player.inventory.contains("dwarven_rock_cake"))
        assertTrue(player.bank.contains("dwarven_rock_cake"))
    }

    @Test
    fun `Icefiend killed by a familiar cools its owner's cakes`() {
        val player = createPlayer(Tile(3004, 3476))
        player.inventory.add("dwarven_rock_cake")
        val familiar = createNPC("spirit_wolf_familiar", Tile(3005, 3477))
        familiar.ownerIndex = player.index
        val icefiend = createNPC("icefiend", Tile(3004, 3477))
        tick()

        icefiend.damage(1000, source = familiar)
        tick(8)

        assertTrue(player.inventory.contains("dwarven_rock_cake_cooled"))
    }

    @Test
    fun `Cakes keep cooling after death`() {
        val player = take("leather_gloves")
        player.bank.add("dwarven_rock_cake")

        player.directHit(1000)
        tick(10)
        assertFalse(player.dead)
        assertTrue(player.softTimers.contains("rock_cake_cooling"))

        player.softTimers.clear("rock_cake_cooling")
        player["rock_cake_cooling"] = epochSeconds() - 10
        player.softTimers.start("rock_cake_cooling")
        tick(2)
        assertTrue(player.bank.contains("dwarven_rock_cake_cooled"))
    }

    @Test
    fun `Cakes cool after four hours`() {
        val player = take("leather_gloves")
        player.bank.add("dwarven_rock_cake", 2)
        val remaining = player["rock_cake_cooling", 0] - epochSeconds()
        assertEquals(TimeUnit.HOURS.toSeconds(4).toDouble(), remaining.toDouble(), 5.0)

        // Logged out until after it's cooled
        player.softTimers.stop("rock_cake_cooling")
        player["rock_cake_cooling"] = epochSeconds() - 10
        Spawn.player(player)
        tick(2)

        assertTrue(player.inventory.contains("dwarven_rock_cake_cooled"))
        assertEquals(2, player.bank.count("dwarven_rock_cake_cooled"))
        assertFalse(player.bank.contains("dwarven_rock_cake"))
        assertFalse(player.contains("rock_cake_cooling"))
        assertFalse(player.softTimers.contains("rock_cake_cooling"))
    }
}
