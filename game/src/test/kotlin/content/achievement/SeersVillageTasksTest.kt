package content.achievement

import WorldTest
import content.entity.combat.hit.directHit
import dialogueOption
import itemOnNpc
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SeersVillageTasksTest : WorldTest() {

    @AfterEach
    fun resetSkipping() {
        skipMissing(false)
    }

    private fun skipMissing(skip: Boolean) {
        val properties = Properties()
        properties.putAll(settings)
        properties["quests.requirements.skipMissing"] = skip.toString()
        Settings.load(properties)
        SettingsReload.now()
    }

    private val clockwise = listOf(
        Tile(2739, 3489),
        Tile(2739, 3492),
        Tile(2742, 3492),
        Tile(2742, 3489),
        Tile(2740, 3489),
    )

    private fun Player.follow(path: List<Tile>) {
        for (tile in path) {
            instructions.trySend(Walk(tile.x, tile.y))
            tickIf(20) { this.tile != tile }
        }
    }

    @Test
    fun `Walk clockwise around the statue`() {
        val player = createPlayer(Tile(2741, 3489))

        player.follow(clockwise)

        assertTrue(player["why_task", false])
    }

    @Test
    fun `Walking anticlockwise or stopping doesn't count`() {
        val player = createPlayer(Tile(2740, 3489))
        player.follow(listOf(Tile(2742, 3489), Tile(2742, 3492), Tile(2739, 3492), Tile(2739, 3489), Tile(2741, 3489)))
        assertFalse(player["why_task", false])

        player.follow(clockwise.take(2))
        tick(2)
        player.follow(clockwise.drop(2))
        assertFalse(player["why_task", false])
    }

    @Test
    fun `Running around the statue doesn't count`() {
        val player = createPlayer(Tile(2741, 3489))
        player.running = true

        player.follow(clockwise)

        assertFalse(player["why_task", false])
    }

    @Test
    fun `Five pots of flour`() {
        val player = createPlayer(Tile(2733, 3581))
        val barrel = GameObjects.find(Tile(2733, 3582), "barrel_of_flour_sinclair_mansion")
        player.inventory.add("empty_pot", 5)

        repeat(5) {
            assertFalse(player["bunch_of_flours_task", false])
            player.objectOption(barrel, "Take From")
            tick(2)
        }

        assertEquals(5, player.inventory.count("pot_of_flour"))
        assertTrue(player["bunch_of_flours_task", false])
    }

    @Test
    fun `Cider only counts in the inn`() {
        val player = createPlayer(Tile(2694, 3491))
        val man = createNPC("man", Tile(2695, 3491))
        player.inventory.add("cider", 5)

        for (slot in 0 until 5) {
            assertFalse(player["happy_hour_task", false])
            player.itemOnNpc(man, slot)
            tick(3)
        }

        assertEquals(0, player.inventory.count("cider"))
        assertTrue(player["happy_hour_task", false])
    }

    @Test
    fun `Galahad makes tea`() {
        val player = createPlayer(emptyTile)
        val galahad = createNPC("galahad", emptyTile.addX(1))

        player.npcOption(galahad, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("cup_of_tea"))
        assertTrue(player["stir_galahad_task", false])
    }

    @Test
    fun `Poison chalice from Stankers to King Arthur`() {
        val player = createPlayer(emptyTile)
        val stankers = createNPC("stankers", emptyTile.addX(1))
        player.npcOption(stankers, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("poison_chalice"))

        val arthur = createNPC("king_arthur_camelot_castle", emptyTile.addX(-1))
        player.itemOnNpc(arthur, 0)
        tick(2)

        assertEquals(0, player.inventory.count("poison_chalice"))
        assertTrue(player["la_morte_darthur_task", false])
    }

    @Test
    fun `Thormac enchants staves, cheaper after the hard tasks`() {
        skipMissing(true)
        for ((discount, cost) in listOf(false to 40_000, true to 27_000)) {
            val player = createPlayer(emptyTile)
            if (discount) {
                player.addVarbit("task_rewards_claimed", "seers_village_hard")
            }
            player.inventory.add("coins", 40_000)
            player.inventory.add("air_battlestaff")
            val thormac = createNPC("thormac_sorcerers_tower", emptyTile.addX(1))

            player.npcOption(thormac, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(2)
            player.skipDialogues()

            assertTrue(player["its_a_slightly_magical_stick_task", false])
            assertEquals(1, player.inventory.count("mystic_air_staff"))
            assertEquals(40_000 - cost, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Catch a pet fish`() {
        val player = createPlayer(Tile(2832, 3442))
        player.inventory.add("tiny_net", "fishbowl_seaweed")
        val aquarium = GameObjects.find(Tile(2831, 3442), "aquarium_catherby")

        player.objectOption(aquarium, "Fish-in")
        tickIf(20) { player.inventory.contains("fishbowl_seaweed") }

        assertEquals(0, player.inventory.count("fishbowl_seaweed"))
        assertTrue(player["at_least_it_doesnt_need_walking_task", false])
    }

    @Test
    fun `Tower archers have to die in one trip to a regular longbow`() {
        val player = createPlayer(Tile(2668, 3440, 2))
        fun kill(id: String) {
            val archer = createNPC(id, player.tile.addX(1))
            archer.directHit(player, 5000)
            tick(8)
        }
        player.equipment.set(EquipSlot.Weapon.index, "yew_longbow")
        kill("tower_archer_north")
        assertFalse(player.containsVarbit("sniper_training_steps", "north"))

        player.equipment.set(EquipSlot.Weapon.index, "longbow")
        for (side in listOf("east", "west", "north", "south")) {
            assertFalse(player["sniper_training_task", false])
            kill("tower_archer_$side")
        }

        assertTrue(player["sniper_training_task", false])
    }
}
