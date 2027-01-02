package content.minigame.tai_bwo_wannai_cleanup

import FakeRandom
import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JungleHackingTest : WorldTest() {

    private val jungle = Tile(2813, 3080)

    /**
     * Every section is cut first time, [event] decides whether something is found and [threat] what
     */
    private fun rolls(event: Boolean, gout: Int = 1, threat: Int = 0) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = when (until) {
            101 -> if (event) 0 else 100
            100 -> gout
            99 -> threat
            else -> 0
        }
    })

    private fun hacker(machete: String = "machete"): Player {
        val player = createPlayer(jungle.addX(-1))
        player.levels.set(Skill.Woodcutting, 99)
        player["tai_bwo_wannai_cleanup"] = "started"
        if (machete != "") {
            player.equipment.set(EquipSlot.Weapon.index, machete)
        }
        return player
    }

    private fun find(id: String): GameObject = GameObjects.find(jungle, id)

    private fun current() = GameObjects.at(jungle).first().id

    @ParameterizedTest
    @CsvSource("light,32.0,3", "medium,55.0,5", "dense,80.0,10")
    fun `Cutting back jungle gives a spar, experience and favour`(type: String, xp: Double, favour: Int) {
        rolls(event = false)
        val tile = emptyTile.addY(1)
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 99)
        player["tai_bwo_wannai_cleanup"] = "started"
        player.equipment.set(EquipSlot.Weapon.index, "red_topaz_machete")
        val target = createObject("${type}_jungle_1", tile)

        player.objectOption(target, "Hack")
        tick(40)

        assertEquals("${type}_jungle_cleared", GameObjects.at(tile).first().id)
        assertEquals(1, player.inventory.count("thatch_spar_$type"))
        assertEquals(xp, player.experience.get(Skill.Woodcutting))
        assertEquals(favour, player["tai_bwo_wannai_favour", 0])
        assertEquals("cut_jungle", player["tai_bwo_wannai_cleanup", ""])
        assertTrue(player.containsMessage("This jungle has been cut back to the ground."))
    }

    @Test
    fun `Jungle grows back to how it started`() {
        rolls(event = false)
        val player = hacker()

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(40)
        assertEquals("light_jungle_cleared", current())
        tick(150)

        assertEquals("light_jungle_1", current())
    }

    @Test
    fun `Higher levels hack faster`() {
        rolls(event = false)
        val player = hacker()
        player.levels.set(Skill.Woodcutting, 10)

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(10)
        assertEquals("light_jungle_1", current())
        tick(6)

        assertEquals("light_jungle_2", current())
    }

    @Test
    fun `Failing to cut a section still gives a little experience`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = hacker()

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(8)

        assertEquals("light_jungle_1", current())
        assertEquals(1.0, player.experience.get(Skill.Woodcutting))
    }

    @Test
    fun `Murcaily has to explain first`() {
        val player = hacker()
        player.clear("tai_bwo_wannai_cleanup")

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(3)

        assertTrue(player.containsMessage("I should probably talk to someone like Murcaily"))
    }

    @Test
    fun `Machete has to be held`() {
        val player = hacker(machete = "")
        player.inventory.add("machete")

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(3)

        assertTrue(player.containsMessage("You need to be holding a machete to cut away this jungle."))
    }

    @Test
    fun `Can't hack jungle above woodcutting level`() {
        val player = hacker()
        player.levels.set(Skill.Woodcutting, 9)

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(3)

        assertTrue(player.containsMessage("Woodcutting level of 10"))
    }

    @Test
    fun `Can't hack jungle with a full inventory`() {
        val player = hacker()
        player.inventory.add("bucket", 28)

        player.objectOption(find("light_jungle_1"), "Hack")
        tick(20)

        assertEquals("light_jungle_1", current())
    }

    @ParameterizedTest
    @CsvSource(
        "0,jungle_spider", "21,jungle_spider", "22,tribesman_tai_bwo_wannai", "42,tribesman_tai_bwo_wannai", "43,bush_snake", "63,bush_snake",
        "64,large_mosquito", "72,mosquito_swarm_level_17", "79,mosquito_swarm_level_20", "85,broodoo_victim_blue", "89,broodoo_victim_green",
        "92,broodoo_victim_orange", "93,broodoo_victim_orange",
    )
    fun `Creatures jump out of the jungle and attack`(roll: Int, id: String) {
        rolls(event = true, threat = roll)
        val player = hacker()
        val start = player.tile

        player.objectOption(find("light_jungle_1"), "Hack")
        tickIf { NPCs.none { it.id == id && it.tile == start } }

        assertEquals(start.addX(-1), player.tile)
        val npc = NPCs.first { it.id == id }
        assertEquals(0, player["jungle_event_chance", 0])
        // Hidden until its surprise animation has played
        val hides = id == "jungle_spider" || id == "tribesman_tai_bwo_wannai" || id == "bush_snake"
        assertEquals(hides, npc.transformed)
        tick(1)
        assertEquals(hides, npc.transformed)
        tick(12)
        assertFalse(npc.transformed)
        assertEquals(npc, player.get<Any>("attacker"))
    }

    @Test
    fun `Gem rock holds three gems`() {
        rolls(event = true, threat = 94)
        val player = hacker()
        player.levels.set(Skill.Mining, 99)
        player.inventory.add("rune_pickaxe")

        player.objectOption(find("light_jungle_1"), "Hack")
        tickIf { current() != "gem_rock_tai_bwo_wannai_1" }
        for (id in listOf("gem_rock_tai_bwo_wannai_2", "gem_rock_tai_bwo_wannai_3", "light_jungle_cleared")) {
            tick(2)
            player.objectOption(GameObjects.at(jungle).first(), "Mine")
            tickIf { current() != id }
            assertEquals(id, current())
        }

        assertEquals(3, player.inventory.items.count { it.id.startsWith("uncut_") })
        assertEquals(195.0, player.experience.get(Skill.Mining))
    }

    @Test
    fun `Partly mined gem rock keeps its other gems`() {
        rolls(event = true, threat = 94)
        val player = hacker()
        player.levels.set(Skill.Mining, 99)
        player.inventory.add("rune_pickaxe")
        player.objectOption(find("light_jungle_1"), "Hack")
        tickIf { current() != "gem_rock_tai_bwo_wannai_1" }
        tick(2)
        player.objectOption(GameObjects.at(jungle).first(), "Mine")
        tickIf { current() != "gem_rock_tai_bwo_wannai_2" }

        tick(900)
        assertEquals("gem_rock_tai_bwo_wannai_2", current())
        tick(101)

        assertEquals("light_jungle_1", current())
    }

    @Test
    fun `Everyone digging up a gout tuber gets one`() {
        rolls(event = true, gout = 0)
        val player = hacker()
        val other = createPlayer(jungle.addX(1), "other")
        player.inventory.add("spade")
        other.inventory.add("spade")

        player.objectOption(find("light_jungle_1"), "Hack")
        tickIf { current() != "gout_tuber_plant" }
        assertTrue(player.containsMessage("You hack away the remaining bush to reveal an unusual plant."))
        tick(4)
        val plant = assertNotNull(GameObjects.findOrNull(jungle, "gout_tuber_plant"))
        player.itemOnObject(plant, player.inventory.indexOf("spade"))
        other.itemOnObject(plant, 0)
        tick(8)

        assertEquals(1, player.inventory.count("gout_tuber"))
        assertEquals(1, other.inventory.count("gout_tuber"))
        assertEquals("light_jungle_cleared", current())
    }
}
