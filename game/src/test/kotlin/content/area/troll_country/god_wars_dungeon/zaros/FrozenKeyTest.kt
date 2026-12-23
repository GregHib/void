package content.area.troll_country.god_wars_dungeon.zaros

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import dialogueOption
import itemOnItem
import itemOnNpc
import itemOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import set
import skipDialogues
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrozenKeyTest : WorldTest() {

    private val pieces = arrayOf("frozen_key_piece_armadyl", "frozen_key_piece_bandos", "frozen_key_piece_zamorak", "frozen_key_piece_saradomin")

    @Test
    fun `Assemble four pieces into a key with five charges`() {
        val player = createPlayer()
        player.inventory.add(*pieces)

        player.itemOption("Assemble", "frozen_key_piece_bandos")
        tick(2)

        assertEquals(27, player.inventory.spaces)
        assertEquals(5, player.inventory.charges(player, player.inventory.indexOf("frozen_key")))
    }

    @Test
    fun `Using pieces on each other assembles the key`() {
        val player = createPlayer()
        player.inventory.add(*pieces)

        player.itemOnItem("frozen_key_piece_armadyl", "frozen_key_piece_zamorak")
        tick(2)

        assertTrue(player.inventory.contains("frozen_key"))
    }

    @Test
    fun `Can't assemble a key without every piece`() {
        val player = createPlayer()
        player.inventory.add(*pieces.drop(1).toTypedArray())

        player.itemOption("Assemble", "frozen_key_piece_bandos")
        tick(2)

        assertFalse(player.inventory.contains("frozen_key"))
        assertEquals(25, player.inventory.spaces)
    }

    @ParameterizedTest
    @CsvSource(
        "aviansie_god_wars,armadyl,2840,5290,2",
        "ork_god_wars,bandos,2838,5351,2",
        "saradomin_priest,saradomin,2920,5290,1",
        "spiritual_mage_zamorak,zamorak,2902,5361,2",
    )
    fun `Followers drop their piece inside their stronghold`(id: String, god: String, x: Int, y: Int, level: Int) {
        val tile = Tile(x, y, level)
        val player = createPlayer(tile)

        kill(player, createNPC(id, tile.addX(1)))

        assertTrue(dropped(tile.addX(1), "frozen_key_piece_$god"))
    }

    @ParameterizedTest
    @CsvSource("ork_god_wars,bandos,2865,5313", "aviansie_god_wars,armadyl,2859,5310")
    fun `Followers outside their stronghold don't drop pieces`(id: String, god: String, x: Int, y: Int) {
        val tile = Tile(x, y, 2)
        val player = createPlayer(tile)

        kill(player, createNPC(id, tile.addX(1)))

        assertFalse(dropped(tile.addX(1), "frozen_key_piece_$god"))
    }

    @ParameterizedTest
    @CsvSource(
        "frozen_key,ork_god_wars,bandos,2838,5351",
        "frozen_key_piece_bandos,ork_god_wars,bandos,2838,5351",
        "frozen_key,aviansie_god_wars,armadyl,2840,5290",
    )
    fun `Followers don't drop pieces already owned`(owned: String, id: String, god: String, x: Int, y: Int) {
        val tile = Tile(x, y, 2)
        val player = createPlayer(tile)
        player.inventory.add(owned)

        kill(player, createNPC(id, tile.addX(1)))

        assertFalse(dropped(tile.addX(1), "frozen_key_piece_$god"))
    }

    @Test
    fun `Pieces drop for the owner when their familiar gets the kill`() {
        val tile = Tile(2838, 5351, 2)
        val player = createPlayer(tile)
        val familiar = createNPC("spirit_wolf_familiar", tile.addY(1))
        familiar.ownerIndex = player.index

        kill(familiar, createNPC("ork_god_wars", tile.addX(1)))

        assertTrue(dropped(tile.addX(1), "frozen_key_piece_bandos"))
    }

    @Test
    fun `Bob restores charges at a flat price`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, 99)
        player.inventory.set(0, "frozen_key", 2)
        player.inventory.add("coins", 200_000)
        val bob = createNPC("bob", emptyTile.addY(1))

        player.itemOnNpc(bob, 0)
        tick(1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(5, player.inventory.charges(player, 0))
        assertEquals(50_000, player.inventory.count("coins"))
    }

    @Test
    fun `Check uses`() {
        val player = createPlayer()
        player.inventory.set(0, "frozen_key", 5)

        player.itemOption("Check-uses", "frozen_key")
        tick(1)

        assertTrue(player.containsMessage("5 uses"))
    }

    private fun kill(killer: Character, npc: NPC) {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
            override fun nextInt(from: Int, until: Int) = from
        })
        npc.levels.set(Skill.Constitution, 10)
        npc.directHit(killer, 10)
        tick(8)
    }

    private fun dropped(tile: Tile, id: String) = FloorItems.at(tile.zone).any { items -> items.any { it.id == id } }
}
