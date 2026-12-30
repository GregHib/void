package content.minigame.mobilising_armies

import WorldTest
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.type.Tile

class MobilisingArmiesSpecialUnitsTest : WorldTest() {

    @Test
    fun `Cannon strikes every squad in its line once`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_cannon"] = 2
        val own = squad(game, "red", 1)
        val enemy = squad(game, "blue", 2)
        val stacked = squad(game, "blue", 3)
        val aside = squad(game, "blue", 4)
        val spot = own.tile.addX(20)
        own.tele(spot.addY(3))
        enemy.tele(spot.addY(6))
        stacked.tele(spot.addY(6))
        aside.tele(spot.add(3, 4))

        red.place("cannon_n", spot)
        assertEquals(1, red["mobilising_armies_cannon", 0])
        assertEquals(1, red["mobilising_armies_orders", 0])
        assertTrue(red.inventory.contains("special_unit_contract"))
        tick(2)
        assertEquals(5300, own["mobilising_armies_life_points", 0])
        tick(2)

        // Footage, 2010-2012: 1,104 to 1,934 a squad, friend or foe
        assertTrue(5300 - own["mobilising_armies_life_points", 0] in 1100..1950)
        assertTrue(10100 - enemy["mobilising_armies_life_points", 0] in 1100..1950)
        assertTrue(10100 - stacked["mobilising_armies_life_points", 0] in 1100..1950)
        assertEquals(10100, aside["mobilising_armies_life_points", 0])
        val after = enemy["mobilising_armies_life_points", 0]
        tick(10)
        assertEquals(after, enemy["mobilising_armies_life_points", 0])
    }

    @Test
    fun `Cannons can't be put on a squad or off the island`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_cannon"] = 1
        red.place("cannon_e", squad(game, "blue", 1).tile.add(1, 1))
        assertTrue(red["mobilising_armies_chat", emptyList<String>()].contains("Game: You can't deploy a cannon to the same location as a squad."))
        red.place("cannon_e", game.tile.add(70, 10))
        assertTrue(red["mobilising_armies_chat", emptyList<String>()].contains("Game: You can't deploy a cannon to that location."))
        assertEquals(1, red["mobilising_armies_cannon", 0])
    }

    @Test
    fun `Using the last special unit takes the contract`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_cannon"] = 1
        val enemy = squad(game, "blue", 1)
        enemy["mobilising_armies_life_points"] = 100

        red.place("cannon_e", enemy.tile.addX(-3))
        assertFalse(red.inventory.contains("special_unit_contract"))
        tick(4)
        // A squad defeated by a special unit counts like any other
        assertEquals(1, red["mobilising_armies_squads_defeated", 0])
        assertEquals(9, Squads.squads(game, "blue").size)

        red.place("cannon_e", enemy.tile.addX(-3))
        assertTrue(red["mobilising_armies_chat", emptyList<String>()].contains("Game: You don't have any special units of that type."))
        assertEquals(1, red["mobilising_armies_orders", 0])
    }

    @Test
    fun `Chinchompa explodes after its fuse`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_chinchompa"] = 1
        val light = squad(game, "red", 1)
        val heavy = squad(game, "blue", 2)
        val far = squad(game, "blue", 3)
        val spot = light.tile.addX(20)
        light.tele(spot.addX(1))
        heavy.tele(spot.add(-3, -3))
        far.tele(spot.addY(3))

        red.place("mine", spot)
        tick(8)
        assertEquals(10100, heavy["mobilising_armies_life_points", 0])
        tick(3)

        assertTrue(5300 - light["mobilising_armies_life_points", 0] in 1171..1533)
        assertTrue(10100 - heavy["mobilising_armies_life_points", 0] in 680..844)
        assertEquals(10100, far["mobilising_armies_life_points", 0])
        assertEquals(0, red["mobilising_armies_chinchompa", 0])
    }

    @Test
    fun `Glider strikes one enemy squad and never one's own`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_glider"] = 1
        val own = squad(game, "red", 2)
        val enemy = squad(game, "blue", 2)
        val beside = squad(game, "blue", 3)
        beside.tele(enemy.tile)

        red.glider(own)
        tick(2)
        assertEquals(1, red["mobilising_armies_glider", 0])
        assertEquals("Game: You can't target your own units.", red["mobilising_armies_chat_line", ""])

        red.glider(enemy)
        tick(4)
        assertEquals(10100, enemy["mobilising_armies_life_points", 0])
        tick(4)
        assertEquals(0, red["mobilising_armies_glider", 0])
        assertEquals(10100, own["mobilising_armies_life_points", 0])
        // Footage, August 2010: 1,382 and about 1,718 on heavy squads
        assertTrue(10100 - enemy["mobilising_armies_life_points", 0] in 1400..1700)
        assertEquals(10100, beside["mobilising_armies_life_points", 0])
    }

    @Test
    fun `Distractor takes orders away until it is gone`() {
        val (red, blue) = battle()
        val game = red.game()!!
        blue["mobilising_armies_distractor"] = 1
        val squad = squad(game, "red", 1)
        val far = squad(game, "red", 2)
        far.tele(squad.tile.addX(20))
        red.npcOption(squad, "Select")
        tick()
        Squads.move(squad, squad.tile.addY(10))
        assertEquals("move", squad["mobilising_armies_order", ""])

        blue.place("distract", squad.tile.addX(2))
        tick(2)
        assertEquals("idle", squad["mobilising_armies_order", ""])
        assertTrue(SpecialUnits.distracted(squad))
        assertFalse(SpecialUnits.distracted(far))
        val stood = squad.tile
        red.place("button2", squad.tile.addY(10), "mobilising_armies_side_command")
        assertTrue(red["mobilising_armies_chat", emptyList<String>()].contains("Game: The squad is distracted - you'll have to wait before sending any commands."))
        tick(3)
        assertEquals(stood, squad.tile)
        assertEquals("idle", squad["mobilising_armies_order", ""])

        // Footage: 22 to 26 seconds
        tick(40)
        assertFalse(SpecialUnits.distracted(squad))
        red.place("button2", squad.tile.addY(10), "mobilising_armies_side_command")
        assertEquals("move", squad["mobilising_armies_order", ""])
    }

    @Test
    fun `Squads walk round a barricade until the battle is cleared away`() {
        val (red, blue) = battle()
        val game = red.game()!!
        red["mobilising_armies_barricade"] = 1
        val squad = squad(game, "red", 1)
        val spot = squad.tile.addY(3)

        // The up arrow: a wall running east to west, seven tiles long
        red.place("barricade2", spot)
        assertEquals(0, red["mobilising_armies_barricade", 0])
        assertEquals("mobilising_armies_barricade_end", GameObjects.getLayer(spot.addX(-3), ObjectLayer.GROUND)?.id)
        assertEquals("mobilising_armies_barricade", GameObjects.getLayer(spot, ObjectLayer.GROUND)?.id)
        assertEquals("mobilising_armies_barricade_end", GameObjects.getLayer(spot.addX(3), ObjectLayer.GROUND)?.id)
        assertNull(GameObjects.getLayer(spot.addX(4), ObjectLayer.GROUND))
        assertNull(GameObjects.getLayer(spot.addY(1), ObjectLayer.GROUND))

        // Squads find their way round
        val beyond = squad.tile.addY(6)
        Squads.move(squad, beyond)
        tick(30)
        assertEquals(beyond, squad.tile)
        assertEquals("idle", squad["mobilising_armies_order", ""])

        // A squad sent where it can't stand stops as near as it can get and waits for orders
        Squads.move(squad, spot)
        assertEquals("move", squad["mobilising_armies_order", ""])
        tick(30)
        assertNotEquals(spot, squad.tile)
        assertEquals("idle", squad["mobilising_armies_order", ""])

        // Gone with the rest of the battle once everyone has left
        game["mobilising_armies_over"] = true
        Despawn.player(red)
        Despawn.player(blue)
        tick(3)
        assertNull(GameObjects.getLayer(spot, ObjectLayer.GROUND))
    }

    private fun squad(game: NPC, colour: String, slot: Int): NPC = Squads.squads(game, colour).first { it["mobilising_armies_slot", 0] == slot }

    private fun Player.place(component: String, tile: Tile, id: String = "mobilising_armies_side_special") {
        val definition = InterfaceDefinitions.getComponent(id, component)!!
        get<InstructionHandlers>().handle(this, InteractInterfaceTile(tile.x, tile.y, definition.id shr 16, definition.id and 0xffff, -1, -1))
    }

    private fun Player.glider(target: NPC) {
        val definition = InterfaceDefinitions.getComponent("mobilising_armies_side_special", "glider")!!
        get<InstructionHandlers>().handle(this, InteractInterfaceNPC(target.index, definition.id shr 16, definition.id and 0xffff, -1, -1))
    }

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(4000, 5921), name)
        player.inventory.add("dwarf_squad_light")
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy").drop(1)) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        player.inventory.add("special_unit_contract")
        return player
    }

    /**
     * A Conflict between two players, red is always the first
     */
    private fun battle(): Pair<Player, Player> {
        val first = commander("first")
        val second = commander("second")
        MobilisingArmiesGame.start("conflict", listOf(first, second))
        tick(8)
        return if (first["mobilising_armies_team", "none"] == "red") first to second else second to first
    }
}
