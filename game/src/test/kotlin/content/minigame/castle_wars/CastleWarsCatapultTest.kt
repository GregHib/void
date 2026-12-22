package content.minigame.castle_wars

import WorldTest
import containsMessage
import content.entity.combat.hit.hit
import interfaceOption
import itemOnObject
import itemOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import set
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class CastleWarsCatapultTest : WorldTest() {

    private val lobby = Tile(2442, 3090)
    private lateinit var players: Map<String, List<Player>>

    // South west tile of square 4,5 on the catapult map
    private val square = Tile(2392, 3096)

    @BeforeEach
    fun startGame() {
        createNPC("lanthus", Tile(2442, 3089))
        val saradomin = mutableListOf<Player>()
        val zamorak = mutableListOf<Player>()
        repeat(2) {
            saradomin.add(join("saradomin"))
            zamorak.add(join("zamorak"))
        }
        tick(501)
        players = mapOf("saradomin" to saradomin, "zamorak" to zamorak)
    }

    @Test
    fun `Each team can aim at the 33 squares on their side of the river`() {
        for (team in listOf("saradomin", "zamorak")) {
            val player = operate(team)
            val aimed = mutableListOf<Pair<Int, Int>>()
            for (y in 1..8) {
                for (x in 1..8) {
                    if ((x <= 2 && y <= 2) || (x >= 7 && y >= 7)) {
                        continue
                    }
                    player.clear("catapult_x")
                    player.clear("catapult_y")
                    player.aim(x, y)
                    if (player["catapult_x", 0] == x && player["catapult_y", 0] == y) {
                        aimed.add(x to y)
                    }
                }
            }
            assertEquals(33, aimed.size, team)
        }
    }

    @Test
    fun `Firing a rock damages enemies in the square once it lands`() {
        val operator = operate("saradomin")
        val enemy = players.getValue("zamorak").first()
        enemy.tele(square.add(2, 2))
        tick()
        val health = enemy.levels.get(Skill.Constitution)

        operator.aim(4, 5)
        operator.fire()

        assertEquals(1, operator.inventory.count("rock_castle_wars"))
        assertEquals(health, enemy.levels.get(Skill.Constitution))
        tick(5)

        val damage = enemy.levels.getMax(Skill.Constitution) * 125 / 1000
        assertEquals(health - damage, enemy.levels.get(Skill.Constitution))
        assertTrue(operator.containsMessage("The catapult fires and..."))
        assertTrue(operator.containsMessage("for $damage damage!"))
    }

    @Test
    fun `Decorative armour can protect against a rock`() {
        val (operator, enemy, health) = fireAtArmouredEnemy()

        assertEquals(health, enemy.levels.get(Skill.Constitution))
        assertTrue(operator.containsMessage("It missed ${enemy.name} - their decorative armour protected them."))
        assertFalse(operator.containsMessage("It didn't hit anyone."))
    }

    @Test
    fun `Incomplete decorative armour sets don't protect against a rock`() {
        val (_, enemy, health) = fireAtArmouredEnemy(full = false)

        assertTrue(enemy.levels.get(Skill.Constitution) < health)
    }

    @Test
    fun `Players outside of the square aren't hit`() {
        val operator = operate("saradomin")
        val enemy = players.getValue("zamorak").first()
        enemy.tele(square.add(12, 2))
        tick()
        val health = enemy.levels.get(Skill.Constitution)

        operator.aim(4, 5)
        operator.fire()
        tick(15)

        assertEquals(health, enemy.levels.get(Skill.Constitution))
        assertTrue(operator.containsMessage("It didn't hit anyone."))
    }

    @Test
    fun `Only teammates who haven't completed Catapult Construction are hit`() {
        val operator = operate("saradomin")
        val teammate = players.getValue("saradomin")[1]
        val engineer = players.getValue("zamorak").first()
        teammate.tele(square.add(2, 2))
        engineer.tele(square.add(3, 3))
        teammate["catapult_construction"] = "completed"
        tick()
        val health = teammate.levels.get(Skill.Constitution)
        val enemyHealth = engineer.levels.get(Skill.Constitution)

        operator.aim(4, 5)
        operator.fire()
        tick(15)

        assertEquals(health, teammate.levels.get(Skill.Constitution))
        assertTrue(engineer.levels.get(Skill.Constitution) < enemyHealth)
    }

    @Test
    fun `Teammates are only hit when friendly fire is enabled`() {
        val operator = operate("saradomin")
        val teammate = players.getValue("saradomin")[1]
        val enemy = players.getValue("zamorak").first()
        teammate.tele(square.add(2, 2))
        enemy.tele(square.add(3, 3))
        tick()
        val health = teammate.levels.get(Skill.Constitution)
        val enemyHealth = enemy.levels.get(Skill.Constitution)

        Settings.load(mapOf("castleWars.catapultFriendlyFire" to "false"))
        try {
            operator.aim(4, 5)
            operator.fire()
            tick(15)
        } finally {
            Settings.load(mapOf("castleWars.catapultFriendlyFire" to "true"))
        }

        assertEquals(health, teammate.levels.get(Skill.Constitution))
        assertTrue(enemy.levels.get(Skill.Constitution) < enemyHealth)
    }

    @Test
    fun `Another rock can't be fired until the last has landed`() {
        val operator = operate("saradomin")
        operator.aim(4, 5)

        operator.fire()
        operator.fire()
        assertEquals(1, operator.inventory.count("rock_castle_wars"))

        tick(15)
        operator.fire()
        assertEquals(0, operator.inventory.count("rock_castle_wars"))
    }

    @Test
    fun `A rock isn't used without picking a square`() {
        val operator = operate("saradomin")

        operator.fire()

        assertEquals(2, operator.inventory.count("rock_castle_wars"))
        assertNull(operator.get<Int>("castle_wars_catapult_landing"))
    }

    @Test
    fun `Rocks only destroy enemy barricades`() {
        val operator = operate("saradomin")
        val enemy = createNPC("castle_wars_barricade_zamorak", square.add(1, 1))
        val friendly = createNPC("castle_wars_barricade_saradomin", square.add(3, 3))

        operator.aim(4, 5)
        operator.fire()
        tick(15)

        assertFalse(exists(enemy))
        assertTrue(exists(friendly))
        assertTrue(operator.containsMessage("It hit some enemy defences!"))
    }

    @Test
    fun `Views can be changed and flares signalled while the controls are open`() {
        val operator = operate("saradomin")
        operator.interfaceOption(ID, "view_button_2", "View 2")
        tick()
        assertEquals(2, operator["castle_wars_catapult_view", 1])
        operator.interfaceOption(ID, "view_3", "View 3")
        tick()
        assertEquals(3, operator["castle_wars_catapult_view", 1])

        val spotter = players.getValue("saradomin")[1]
        spotter.tele(square)
        spotter.inventory.add("flare")
        spotter.open("inventory")
        tick()
        spotter.itemOption("Ignite", "flare")
        tick(20)

        assertFalse(spotter.inventory.contains("flare"))
        operator.interfaceOption(ID, "close", "Close")
        tick()
        assertFalse(operator.hasOpen(ID))
    }

    private fun fireAtArmouredEnemy(full: Boolean = true): Triple<Player, Player, Int> {
        val operator = operate("saradomin")
        val enemy = players.getValue("zamorak").first()
        enemy.equipment.set(EquipSlot.Chest.index, "profound_decorative_platebody")
        if (full) {
            enemy.equipment.set(EquipSlot.Legs.index, "profound_decorative_platelegs")
            enemy.equipment.set(EquipSlot.Shield.index, "profound_decorative_shield")
        }
        enemy.tele(square.add(2, 2))
        tick()
        val health = enemy.levels.get(Skill.Constitution)

        operator.aim(4, 5)
        operator.fire()
        tick(5)
        return Triple(operator, enemy, health)
    }

    private fun exists(npc: NPC) = NPCs.at(npc.tile).contains(npc)

    private fun join(team: String): Player {
        val player = createPlayer(lobby)
        player.open(player.interfaces.gameFrame)
        val portal = createObject("${team}_portal_castle_wars", lobby.addX(1))
        player.objectOption(portal, "Enter")
        tick(3)
        return player
    }

    @Test
    fun `Burning the enemy catapult destroys it`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2384, 3117)
        val catapult = createObject("castle_wars_catapult_zamorak", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("tinderbox")
        tick()

        player.itemOnObject(catapult, player.inventory.indexOf("tinderbox"))
        tick(3)

        assertTrue(GameObjects.contains(GameObject(ObjectDefinitions.get("castle_wars_catapult_zamorak_burning").id, tile, catapult.shape, catapult.rotation)))
        tick(20)
        assertTrue(GameObjects.contains(GameObject(ObjectDefinitions.get("castle_wars_catapult_zamorak_broken").id, tile, catapult.shape, catapult.rotation)))
        assertEquals(true, CastleWars.status("castle_wars_zamorak_catapult_destroyed"))
    }

    @Test
    fun `Water puts out a burning catapult`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2413, 3088)
        val catapult = createObject("castle_wars_catapult_saradomin_burning", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("bucket_of_water")
        tick()

        player.itemOnObject(catapult, player.inventory.indexOf("bucket_of_water"))
        tick(3)
        tick(20)

        assertTrue(GameObjects.contains(GameObject(ObjectDefinitions.get("castle_wars_catapult_saradomin").id, tile, catapult.shape, catapult.rotation)))
        assertEquals(1, player.inventory.count("bucket"))
        assertTrue(player.containsMessage("You put out the fire!"))
        assertFalse(CastleWars.status("castle_wars_saradomin_catapult_destroyed") as Boolean)
    }

    @Test
    fun `Toolkit repairs your team's broken catapult`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2413, 3088)
        val catapult = createObject("castle_wars_catapult_saradomin_broken", tile)
        CastleWars.updateStatus("castle_wars_saradomin_catapult_destroyed", true)
        player.tele(tile.addX(-1))
        player.inventory.add("toolkit_castle_wars")
        tick()

        player.objectOption(catapult, "Repair")
        tick(3)

        assertTrue(GameObjects.contains(GameObject(ObjectDefinitions.get("castle_wars_catapult_saradomin").id, tile, catapult.shape, catapult.rotation)))
        assertFalse(CastleWars.status("castle_wars_saradomin_catapult_destroyed") as Boolean)
    }

    @Test
    fun `Can't repair the enemy catapult`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2384, 3117)
        val catapult = createObject("castle_wars_catapult_zamorak_broken", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("toolkit_castle_wars")
        tick()

        player.objectOption(catapult, "Repair")
        tick(3)

        assertTrue(player.containsMessage("You don't want to repair your opponents' catapult."))
        assertTrue(GameObjects.contains(catapult))
    }

    @Test
    fun `Explosive potion destroys the enemy catapult`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2384, 3117)
        val catapult = createObject("castle_wars_catapult_zamorak", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("explosive_potion")
        tick()

        player.itemOnObject(catapult, player.inventory.indexOf("explosive_potion"))
        tick(3)

        assertTrue(GameObjects.contains(GameObject(ObjectDefinitions.get("castle_wars_catapult_zamorak_broken").id, tile, catapult.shape, catapult.rotation)))
        assertEquals(0, player.inventory.count("explosive_potion"))
        assertEquals(true, CastleWars.status("castle_wars_zamorak_catapult_destroyed"))
    }

    @Test
    fun `Can't burn your own catapult`() {
        val player = players.getValue("saradomin").first()
        val tile = Tile(2413, 3088)
        val catapult = createObject("castle_wars_catapult_saradomin", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("tinderbox")
        tick()

        player.itemOnObject(catapult, player.inventory.indexOf("tinderbox"))
        tick(3)

        assertTrue(player.containsMessage("You don't want to damage your own catapult!"))
        assertTrue(GameObjects.contains(catapult))
    }

    @Test
    fun `Being attacked closes the catapult controls`() {
        val operator = operate("saradomin")
        val enemy = players.getValue("zamorak").first()

        enemy.hit(operator, offensiveType = "crush", damage = 10)
        tick(2)

        assertFalse(operator.hasOpen(ID))
    }

    private fun operate(team: String): Player {
        val player = players.getValue(team).first()
        val tile = if (team == "saradomin") Tile(2413, 3088) else Tile(2384, 3117)
        val catapult = createObject("castle_wars_catapult_$team", tile)
        player.tele(tile.addX(-1))
        player.inventory.add("rock_castle_wars", 2)
        tick()
        player.objectOption(catapult, "Operate")
        tick(3)
        assertTrue(player.hasOpen(ID))
        return player
    }

    private fun Player.aim(x: Int, y: Int) {
        interfaceOption(ID, "target_${x}_$y", "Select")
        tick()
    }

    private fun Player.fire() {
        interfaceOption(ID, "fire", "Fire")
        tick()
    }

    private companion object {
        private const val ID = "castle_wars_catapult_controls"
    }
}
