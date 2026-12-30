package content.minigame.fight_pits

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.combat.target
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.CombatDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class FightPitsTest : WorldTest() {

    private val minute = 100

    @BeforeEach
    fun spawnMejKah() {
        createNPC("tzhaar_mej_kah", Tile(2401, 5173))
    }

    private fun startRound(): Pair<Player, Player> {
        val winner = createPlayer(Tile(2398, 5171), "winner")
        val loser = createPlayer(Tile(2400, 5171), "loser")
        loser.combatLevel = 90
        tick(minute + 2)
        return winner to loser
    }

    private fun Player.passArenaVent() {
        objectOption(GameObjects.find(Tile(2399, 5168), "hot_vent_door_fight_pits_arena"), "Pass")
        tick(4)
    }

    @Test
    fun `Entrance vent leads into the waiting room`() {
        val player = createPlayer(Tile(2399, 5177))

        player.objectOption(GameObjects.find(Tile(2399, 5176), "hot_vent_door_fight_pits_entrance"), "Pass")
        tick(4)

        assertEquals(Tile(2399, 5175), player.tile)
    }

    @Test
    fun `One player waiting doesn't start a round`() {
        val player = createPlayer(Tile(2398, 5171))

        tick(minute)

        assertTrue(player.tile in Areas["fight_pits_lobby"])
        player.passArenaVent()
        assertTrue(player.containsMessage("The heat prevents you passing through."))
    }

    @Test
    fun `Two players waiting are sent into the pit`() {
        val (winner, loser) = startRound()

        assertTrue(winner.tile in Areas["fight_pits_arena"])
        assertTrue(loser.tile in Areas["fight_pits_arena"])
        assertEquals(1, winner["fight_pits_foes_remaining", 0])
        assertTrue(winner.interfaces.contains("fight_pits"))
    }

    @Test
    fun `Can't attack before the signal`() {
        val (winner, loser) = startRound()

        winner.playerOption(loser, "Attack")
        tick(3)

        assertTrue(winner.containsMessage("You're not allowed to attack yet!"))
        assertEquals(loser.levels.getMax(Skill.Constitution), loser.levels.get(Skill.Constitution))
    }

    @Test
    fun `Last player standing becomes champion and collects tokkul in the waiting room`() {
        val (winner, loser) = startRound()
        loser.inventory.add("coins", 100)

        loser.directHit(loser.levels.get(Skill.Constitution))
        tick(8)

        assertTrue(loser.tile in Areas["fight_pits_lobby"])
        assertEquals(100, loser.inventory.count("coins"))
        assertFalse(loser.interfaces.contains("fight_pits"))
        assertEquals(1, winner.appearance.skull)
        assertEquals(0, winner["fight_pits_foes_remaining", 0])
        assertEquals(0, winner.inventory.count("tokkul"))

        winner.tele(2399, 5167)
        winner.passArenaVent()

        assertEquals(Tile(2399, 5169), winner.tile)
        assertEquals(90, winner.inventory.count("tokkul"))
        assertEquals(-1, winner.appearance.skull)
    }

    @Test
    fun `Champion is told they won after the last hits of the fight land`() {
        val (winner, loser) = startRound()

        loser.directHit(loser.levels.get(Skill.Constitution))
        tick()
        winner.directHit(1)
        tick(5)

        assertNotNull(winner.dialogue)
    }

    @Test
    fun `Two fighters dying together leaves no champion`() {
        val (winner, loser) = startRound()

        loser.directHit(loser.levels.get(Skill.Constitution))
        winner.directHit(winner.levels.get(Skill.Constitution))
        tick(8)

        assertTrue(winner.tile in Areas["fight_pits_lobby"])
        assertEquals(-1, winner.appearance.skull)
        assertEquals(0, winner.inventory.count("tokkul"))
        assertEquals(0, winner["fight_pits_reward", 0])
    }

    @Test
    fun `Reward is left in the waiting room when the inventory is full`() {
        val (winner, loser) = startRound()
        winner.inventory.add("bronze_dagger", 28)

        loser.directHit(loser.levels.get(Skill.Constitution))
        tick(8)
        winner.tele(2399, 5167)
        winner.passArenaVent()

        assertEquals(90, FloorItems.at(Tile(2399, 5171)).first { it.id == "tokkul" }.amount)
    }

    @Test
    fun `Anyone inside the pit can walk out`() {
        val player = createPlayer(Tile(2399, 5167))

        player.passArenaVent()

        assertEquals(Tile(2399, 5169), player.tile)
    }

    @Test
    fun `Tz-Kih arrive after five minutes and go for the fighters`() {
        val (winner, loser) = startRound()

        tick(minute * 5 + 10)

        val creatures = NPCs.at(Tile(2368, 5120).regionLevel).filter { it.id == "tz_kih_fight_pits" }
        assertEquals(10, creatures.size)
        assertTrue(creatures.any { it.target == winner || it.target == loser })
    }

    @Test
    fun `Pit creatures can attack`() {
        val combat: CombatDefinitions = get()
        for (id in listOf("tz_kih_fight_pits", "tz_kek_fight_pits", "tok_xil_fight_pits")) {
            val def = NPCDefinitions.get(id)
            assertTrue(combat.get(def["combat_def", id]).attacks.isNotEmpty(), id)
        }
    }

    @Test
    fun `Fire cape doubles the tokkul`() {
        val (winner, loser) = startRound()
        winner.equipment.set(EquipSlot.Cape.index, "fire_cape")

        loser.directHit(loser.levels.get(Skill.Constitution))
        tick(8)
        winner.tele(2399, 5167)
        winner.passArenaVent()

        assertEquals(180, winner.inventory.count("tokkul"))
    }

    @Test
    fun `Walking out forfeits without adding to the reward`() {
        val (winner, loser) = startRound()

        loser.tele(2399, 5167)
        loser.passArenaVent()
        winner.tele(2399, 5167)
        winner.passArenaVent()

        assertTrue(loser.tile in Areas["fight_pits_lobby"])
        assertEquals(0, winner.inventory.count("tokkul"))
    }
}
