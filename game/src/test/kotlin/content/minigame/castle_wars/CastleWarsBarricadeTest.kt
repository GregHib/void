package content.minigame.castle_wars

import WorldTest
import content.entity.effect.transform
import floorItemOption
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.LineValidator
import org.rsmod.game.pathfinder.flag.CollisionFlag
import walk
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.instruction.handle.interactOn
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class CastleWarsBarricadeTest : WorldTest() {

    private val tile = Tile(2400, 3100)

    private fun player(): Player {
        // Spawning inside the arena without a team sends players back to the lobby, so walk in once equipped
        val player = createPlayer(Areas["castle_wars_teleport"].random())
        player.equipment.set(EquipSlot.Cape.index, "saradomin_cloak_castle_wars")
        player.tele(tile)
        player.inventory.add("barricade_castle_wars")
        return player
    }

    @Test
    fun `Barricades can't be set up on stepping stones or rocks`() {
        for (blocked in listOf(Tile(2378, 3085), Tile(2391, 9501), Tile(2391, 9502), Tile(2392, 9501), Tile(2392, 9502))) {
            assertNoBarricade(blocked)
        }
    }

    @Test
    fun `Barricades can't be set up on mined rocks`() {
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_3")
        for (blocked in listOf(Tile(2391, 9501), Tile(2391, 9502), Tile(2392, 9501), Tile(2392, 9502))) {
            assertNoBarricade(blocked)
        }
    }

    private fun assertNoBarricade(blocked: Tile) {
        val player = player()
        player.tele(blocked)
        tick()

        player.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(0, NPCs.count { it.id.startsWith("castle_wars_barricade_") }, "$blocked")
        assertEquals(1, player.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Barricades can't be stacked in the same tick`() {
        val first = player()
        val second = player()

        first.itemOption("Set-up", "barricade_castle_wars")
        second.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(1, NPCs.count { it.id.startsWith("castle_wars_barricade_") })
        assertEquals(1, second.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Barricades can't be stacked on later ticks`() {
        val first = player()
        val second = player()

        first.itemOption("Set-up", "barricade_castle_wars")
        tick(5)
        second.tele(tile)
        tick()
        second.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(1, NPCs.count { it.id.startsWith("castle_wars_barricade_") })
    }

    @Test
    fun `Setting up a barricade doesn't move the player and plays an animation`() {
        val player = player()

        player.itemOption("Set-up", "barricade_castle_wars")
        // Item options run immediately and visuals are reset at the end of each tick
        assertEquals(AnimationDefinitions.get("castle_wars_barricade_setup").id, player.visuals.animation.force)
        assertEquals(1, NPCs.at(tile).count { it.id == "castle_wars_barricade_saradomin" })
        tick()

        assertEquals(tile, player.tile)
        assertEquals(0, player.delay)
        assertEquals(1, NPCs.at(tile).count { it.id == "castle_wars_barricade_saradomin" })
    }

    @Test
    fun `Barricades block players and attacks on the tick they're set up`() {
        for (setUp in listOf(false, true)) {
            val player = player()
            val runner = player()
            runner.tele(tile.addY(1))
            tick()

            runner.walk(tile.addY(-2))
            if (setUp) {
                player.itemOption("Set-up", "barricade_castle_wars")
            }

            val flags = Collisions[tile.x, tile.y, tile.level]
            assertEquals(setUp, flags and CollisionFlag.OBJECT_PROJECTILE_BLOCKER != 0)
            tick()
            assertEquals(setUp, runner.tile == tile.addY(1))
        }
    }

    @Test
    fun `Setting up a barricade cancels picking up an item`() {
        val player = player()
        val item = createFloorItem("bronze_dagger", tile.add(0, 3))

        player.floorItemOption(item, "Take")
        tick()
        player.itemOption("Set-up", "barricade_castle_wars")
        val placedAt = player.tile
        tick(5)

        assertEquals(placedAt, player.tile)
        assertEquals(0, player.inventory.count("bronze_dagger"))
        assertEquals(1, NPCs.at(placedAt).count { it.id == "castle_wars_barricade_saradomin" })
    }

    @Test
    fun `Teams can only set up 20 barricades`() {
        repeat(20) { createNPC("castle_wars_barricade_saradomin", tile.add(it + 2, 0)) }
        val player = player()

        player.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(20, NPCs.count { it.id == "castle_wars_barricade_saradomin" })
        assertEquals(1, player.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Players can't walk through or path around barricades`() {
        val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3200, 3260))
        val player = createPlayer(Tile(3200, 3262))
        tick()

        player.walk(Tile(3200, 3258))
        tick(8)

        // The route ignores the barricade so the player walks straight up to it and stops
        assertEquals(Tile(3200, 3261), player.tile)
        assertTrue(barricade.tile.y == 3260)
    }

    @Test
    fun `Players wait at a barricade and carry on once it's gone`() {
        for (id in listOf("castle_wars_barricade_saradomin", "castle_wars_barricade_saradomin_burning")) {
            val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3222, 3218))
            barricade.transform(id)
            val player = createPlayer(Tile(3222, 3220))
            val item = createFloorItem("bronze_dagger", Tile(3222, 3216))

            player.floorItemOption(item, "Take")
            tick(8)

            assertEquals(Tile(3222, 3219), player.tile, id)
            assertEquals(0, player.inventory.count("bronze_dagger"), id)

            NPCs.remove(barricade)
            tick(6)

            assertEquals(1, player.inventory.count("bronze_dagger"), id)
        }
    }

    @Test
    fun `Players walking into a barricade carry on once it's gone`() {
        val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3222, 3218))
        barricade.transform("castle_wars_barricade_saradomin_burning")
        val player = createPlayer(Tile(3222, 3220))
        tick()

        player.walk(Tile(3222, 3216))
        tick(8)

        assertEquals(Tile(3222, 3219), player.tile)

        NPCs.remove(barricade)
        tick(6)

        assertEquals(Tile(3222, 3216), player.tile)
    }

    @Test
    fun `Players blocked by a barricade go after their target when it moves`() {
        createNPC("castle_wars_barricade_saradomin", Tile(3222, 3218))
        val target = createPlayer(Tile(3222, 3216))
        val player = createPlayer(Tile(3222, 3220))

        player.mode = Follow(player, target)
        tick(4)
        assertEquals(Tile(3222, 3219), player.tile)

        target.tele(3225, 3219)
        tick(5)

        assertEquals(1, player.tile.distanceTo(target.tile))
    }

    @Test
    fun `Arrows can't be shot over barricades`() {
        for (id in listOf("castle_wars_barricade_saradomin", "castle_wars_barricade_saradomin_burning")) {
            val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3222, 3218))
            barricade.transform(id)
            val target = createNPC("rat", Tile(3222, 3216))
            target["movement_delay"] = 100
            val player = archer()
            tick()

            player.npcOption(target, "Attack")

            assertFalse(attacks(player), id)
            NPCs.remove(barricade)
            NPCs.remove(target)
            tick()
        }
    }

    @Test
    fun `Spells can't be cast over barricades`() {
        createNPC("castle_wars_barricade_saradomin", Tile(3222, 3218))
        val target = createNPC("rat", Tile(3222, 3216))
        target["movement_delay"] = 100
        val player = mage()
        tick()

        player.interactOn(target, "modern_spellbook", "wind_strike")

        assertFalse(attacks(player))
    }

    @Test
    fun `Arrows reach the target without a barricade`() {
        val target = createNPC("rat", Tile(3222, 3216))
        target["movement_delay"] = 100
        val player = archer()
        tick()

        player.npcOption(target, "Attack")

        assertTrue(attacks(player))
    }

    @Test
    fun `Spells reach the target without a barricade`() {
        val target = createNPC("rat", Tile(3222, 3216))
        target["movement_delay"] = 100
        val player = mage()
        tick()

        player.interactOn(target, "modern_spellbook", "wind_strike")

        assertTrue(attacks(player))
    }

    private fun archer(): Player {
        val player = createPlayer(Tile(3222, 3220))
        player.levels.set(Skill.Ranged, 75)
        player.equipment.set(EquipSlot.Weapon.index, "magic_shortbow")
        player.equipment.set(EquipSlot.Ammo.index, "rune_arrow", 100)
        return player
    }

    private fun mage(): Player {
        val player = createPlayer(Tile(3222, 3220))
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("air_rune", 100)
        player.inventory.add("mind_rune", 100)
        return player
    }

    /**
     * Whether [player] plays an animation, such as shooting or casting, in the next few ticks
     */
    private fun attacks(player: Player): Boolean {
        var attacked = false
        repeat(8) {
            tick()
            attacked = attacked || player.visuals.animation.force != -1
        }
        return attacked
    }

    @Test
    fun `Attacks can't pass over barricades`() {
        val player = createPlayer(Tile(3200, 3261))
        val target = createNPC("rat", Tile(3200, 3259))
        val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3200, 3260))
        tick()
        val validator = get<LineValidator>()

        assertFalse(validator.hasLineOfSight(player, target))
        assertTrue(validator.hasLineOfSight(player, barricade))

        NPCs.remove(barricade)
        tick()

        assertTrue(validator.hasLineOfSight(player, target))
    }

    @Test
    fun `Clicking away can't avoid the damage of a dropped explosive potion`() {
        val player = createPlayer(Tile(3200, 3200))
        player.experience.set(Skill.Constitution, 14_000_000.0)
        player.levels.set(Skill.Constitution, 990)
        player.inventory.add("explosive_potion")
        tick()
        val inventory = InterfaceDefinitions.getComponent("inventory", "inventory")!!
        val drop = ItemDefinitions.get("explosive_potion").options.indexOf("Drop")

        // Instructions are sent through the game loop so they're processed at the same point of a tick as a client's
        player.instructions.trySend(InteractInterface(InterfaceDefinition.id(inventory.id), InterfaceDefinition.componentId(inventory.id), ItemDefinitions.get("explosive_potion").id, 0, drop))
        repeat(6) {
            tick()
            player.instructions.trySend(Walk(3204, 3200))
        }

        assertEquals(840, player.levels.get(Skill.Constitution))
    }
}
