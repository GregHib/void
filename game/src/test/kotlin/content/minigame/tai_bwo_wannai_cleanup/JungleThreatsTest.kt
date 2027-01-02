package content.minigame.tai_bwo_wannai_cleanup

import WorldTest
import containsMessage
import content.entity.combat.Target
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import itemOnItem
import itemOnNpc
import itemOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JungleThreatsTest : WorldTest() {

    private val village = Tile(2790, 3060)

    private fun villager(stage: String = "started", tile: Tile = village): Player {
        val player = createPlayer(tile)
        player["tai_bwo_wannai_cleanup"] = stage
        player.levels.set(Skill.Constitution, 990)
        return player
    }

    private fun kill(player: Player, id: String, tile: Tile = player.tile.addX(1)): NPC {
        val npc = createNPC(id, tile)
        npc.directHit(player, npc.levels.get(Skill.Constitution), "instant_kill")
        tick(2)
        return npc
    }

    @ParameterizedTest
    @CsvSource(
        "jungle_spider,10", "tribesman_tai_bwo_wannai,10", "bush_snake,10", "large_mosquito,10", "mosquito_swarm_level_17,10",
        "mosquito_swarm_level_20,10", "broodoo_victim_blue,30", "broodoo_victim_green,30", "broodoo_victim_orange,30",
    )
    fun `Killing a creature from the jungle earns favour`(id: String, favour: Int) {
        val player = villager()

        kill(player, id)

        assertEquals(favour, player["tai_bwo_wannai_favour", 0])
        assertTrue(player.containsMessage("You get favour for killing a threat to the village."))
    }

    @ParameterizedTest
    @CsvSource("large_mosquito,17.5,1", "mosquito_swarm_level_17,35.0,3", "mosquito_swarm_level_20,75.0,5")
    fun `Mosquitoes give agility experience and proboscises`(id: String, xp: Double, amount: Int) {
        val player = villager()

        val npc = kill(player, id)
        tick(8)

        assertEquals(xp, player.experience.get(Skill.Agility))
        assertEquals(amount, FloorItems.at(npc.tile).first { it.id == "proboscis" }.amount)
    }

    @Test
    fun `Tribesmen from the jungle only drop bones`() {
        val player = villager()

        val npc = kill(player, "tribesman_tai_bwo_wannai")
        tick(8)

        assertEquals(listOf("bones"), FloorItems.at(npc.tile).map { it.id })
    }

    @ParameterizedTest
    @ValueSource(strings = ["tribesman", "jungle_spider_hazelmeres_island"])
    fun `Creatures in the village count once sticks have been claimed`(id: String) {
        val player = villager()
        kill(player, id)
        assertEquals(0, player["tai_bwo_wannai_favour", 0])

        player["tai_bwo_wannai_cleanup"] = "rewarded"
        kill(player, id, village.addY(1))

        assertEquals(10, player["tai_bwo_wannai_favour", 0])
    }

    @Test
    fun `Creatures elsewhere don't count`() {
        val player = villager("rewarded", emptyTile)

        kill(player, "tribesman")

        assertEquals(0, player["tai_bwo_wannai_favour", 0])
    }

    @Test
    fun `Favour stops at one hundred percent and completes a task`() {
        val player = villager()
        player["tai_bwo_wannai_favour"] = 995
        assertFalse(player["they_like_me_they_really_like_me_task", false])

        kill(player, "bush_snake")

        assertEquals(1000, player["tai_bwo_wannai_favour", 0])
        assertEquals(100, player["tai_bwo_wannai_favour_percentage", 0])
        assertTrue(player["they_like_me_they_really_like_me_task", false])
        assertTrue(player.containsMessage("Your Favour total is now full"))
    }

    @Test
    fun `Favour is only shown around the village`() {
        val player = villager()
        assertTrue(player.hasOpen("tai_bwo_wannai_favour"))

        player.tele(emptyTile)
        tick(2)

        assertFalse(player.hasOpen("tai_bwo_wannai_favour"))
    }

    @ParameterizedTest
    @CsvSource(
        "broodoo_victim_blue,cooked_meat,,Cooking",
        "broodoo_victim_blue,cabbage,,Cooking",
        "broodoo_victim_green,antipoison_3,antipoison_2,Herblore",
        "broodoo_victim_green,antipoison++_1,vial,Herblore",
        "broodoo_victim_orange,relicyms_balm_4,relicyms_balm_3,Herblore",
    )
    fun `Broodoo victims are hurt by what they lacked`(id: String, item: String, left: String?, skill: String) {
        val player = villager()
        val victim = createNPC(id, village.addX(1))
        player.inventory.add(item)

        player.itemOnNpc(victim, 0)
        tick(3)

        assertEquals(900, victim.levels.get(Skill.Constitution))
        assertEquals(20.0, player.experience.get(Skill.of(skill)!!))
        assertEquals(0, player.inventory.count(item))
        if (left != null) {
            assertEquals(1, player.inventory.count(left))
        }
    }

    @ParameterizedTest
    @CsvSource("broodoo_victim_blue,antipoison_3", "broodoo_victim_green,cooked_meat", "broodoo_victim_green,antipoison_mix_2", "broodoo_victim_green,antipoison+_unf", "broodoo_victim_green,antipoison++_unf", "broodoo_victim_orange,antipoison_3", "broodoo_victim_blue,beer")
    fun `Broodoo victims ignore anything else`(id: String, item: String) {
        val player = villager()
        val victim = createNPC(id, village.addX(1))
        player.inventory.add(item)

        player.itemOnNpc(victim, 0)
        tick(3)

        assertEquals(1000, victim.levels.get(Skill.Constitution))
        assertEquals(1, player.inventory.count(item))
    }

    @Test
    fun `Broodoo victims take a quarter of normal damage`() {
        val player = villager()
        val victim = createNPC("broodoo_victim_green", village.addX(1))

        player.hit(victim, offensiveType = "slash", damage = 200)
        tick(3)

        assertEquals(950, victim.levels.get(Skill.Constitution))
    }

    @Test
    fun `Missing a broodoo victim is still a miss`() {
        val player = villager()
        val victim = createNPC("broodoo_victim_green", village.addX(1))

        assertEquals(-1, Target.damageLimitModifiers(player, victim, -1, "magic"))
        assertEquals(0, Target.damageLimitModifiers(player, victim, 0, "magic"))
    }

    @Test
    fun `Insect repellent halves a mosquitoes stats`() {
        val player = villager()
        val swarm = createNPC("mosquito_swarm_level_20", village.addX(1))
        val defence = swarm.levels.get(Skill.Defence)
        player.inventory.add("insect_repellent")

        player.itemOnNpc(swarm, 0)
        tick(2)

        assertEquals((defence + 1) / 2, swarm.levels.get(Skill.Defence))
        assertEquals(1, player.inventory.count("insect_repellent"))
    }

    @Test
    fun `Spars are cut into skewers for spiders`() {
        val player = villager()
        player.inventory.add("machete", "thatch_spar_light", "spider_carcass")

        player.itemOnItem("machete", "thatch_spar_light")
        tick(1)
        assertEquals(0, player.inventory.count("thatch_spar_light"))
        assertEquals(3, player.inventory.count("skewer_stick"))
        player.itemOnItem("skewer_stick", "spider_carcass")
        tick(4)

        assertEquals(1, player.inventory.count("spider_on_stick_raw"))
        assertEquals(2, player.inventory.count("skewer_stick"))
    }

    @Test
    fun `Eating a gout tuber restores all energy`() {
        val player = villager()
        player["energy"] = 0
        player.inventory.add("gout_tuber")

        player.itemOption("Eat", "gout_tuber")
        tick(1)

        assertEquals(10000, player["energy", 10000])
        assertEquals(0, player.inventory.count("gout_tuber"))
    }
}
