package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import content.skill.summoning.pet.pet
import content.skill.summoning.pet.petRowForItem
import content.skill.summoning.pet.summonPet
import dialogueContinue
import dialogueOption
import itemOption
import npcOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClockworkToysTest : WorldTest() {

    private fun toy(id: String): NPC? = NPCs.firstOrNull { it.id == id && it.index != -1 }

    private fun Player.release(toy: String): NPC {
        inventory.add("${toy}_wound")
        itemOption("Release", "${toy}_wound")
        tick()
        return assertNotNull(toy(toy))
    }

    @ParameterizedTest
    @ValueSource(strings = ["toy_soldier", "toy_doll", "toy_mouse"])
    fun `Wind and release a toy which moves until it runs down`(id: String) {
        val player = createPlayer(emptyTile)
        player.face(Direction.NORTH)
        player.inventory.add(id)

        player.itemOption("Wind", id)
        assertEquals(1, player.inventory.count("${id}_wound"))
        player.itemOption("Release", "${id}_wound")
        tick(5)
        val toy = assertNotNull(toy(id))
        assertTrue(toy.tile != emptyTile)
        assertTrue(player.inventory.isEmpty())

        tick(60)
        assertNull(toy(id))
        assertNotNull(FloorItems.firstOrNull(toy.tile, id))
    }

    @Test
    fun `Catch a toy mouse`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        val toy = player.release("toy_mouse")

        player.npcOption(toy, "Pick-up")
        tickIf { player.inventory.isEmpty() }
        tick()

        assertEquals(1, player.inventory.count("toy_mouse"))
        assertEquals(3.0, player.experience.get(Skill.Agility))
        assertNull(toy("toy_mouse"))
    }

    @Test
    fun `Can't catch another players toy`() {
        val owner = createPlayer(emptyTile, "owner")
        val thief = createPlayer(emptyTile.addY(1), "thief")
        val toy = owner.release("toy_doll")

        thief.npcOption(toy, "Pick-up")
        tickIf { !thief.containsMessage("isn't your toy") }

        assertTrue(thief.inventory.isEmpty())
        assertNotNull(toy("toy_doll"))
    }

    private fun Player.follower(item: String): NPC {
        inventory.add(item)
        assertTrue(summonPet(assertNotNull(petRowForItem(item)), item))
        tick(3)
        return assertNotNull(pet)
    }

    private fun chances(roll: Double) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = 1
        override fun nextDouble() = roll
    })

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `Tell a cat to chase a toy mouse`(caught: Boolean) {
        chances(if (caught) 0.0 else 0.9)
        val player = createPlayer(emptyTile)
        val cat = player.follower("pet_cat")
        player.release("toy_mouse")

        player.npcOption(cat, "Interact-with")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        repeat(3) { player.dialogueContinue() }
        tick(25)

        assertEquals(caught, toy("toy_mouse") == null)
        assertEquals(0, player["pet_rats_caught", 0])
        assertEquals(player, (cat.mode as Follow).target)
    }

    @Test
    fun `Rats caught by a cat are counted`() {
        chances(0.0)
        val player = createPlayer(emptyTile)
        val cat = player.follower("pet_cat")
        val rat = createNPC("rat", emptyTile.addX(5))
        rat["respawn_delay"] = 30

        player.npcOption(cat, "Interact-with")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")
        repeat(3) { player.dialogueContinue() }
        tick(25)

        assertEquals(1, player["pet_rats_caught", 0])
        assertTrue(rat.hide)
        assertEquals(player, (cat.mode as Follow).target)

        tick(30)
        assertFalse(rat.hide)
        assertEquals(rat, NPCs.indexed(rat.index))
    }

    @ParameterizedTest
    @ValueSource(strings = ["pet_cat", "clockwork_cat"])
    fun `Cats leave other players toy mice alone`(pet: String) {
        chances(0.0)
        val player = createPlayer(emptyTile, "player")
        val other = createPlayer(emptyTile.addY(1), "other")
        val cat = player.follower(pet)
        other.release("toy_mouse")

        if (pet == "pet_cat") {
            player.npcOption(cat, "Interact-with")
            tickIf { player.dialogue == null }
            player.dialogueOption("line2")
            repeat(3) { player.dialogueContinue() }
            assertTrue(player.containsMessage("There aren't any vermin around."))
        }
        tick(25)

        assertNotNull(toy("toy_mouse"))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `Clockwork cats chase a toy mouse by themselves once`(caught: Boolean) {
        chances(if (caught) 0.0 else 0.9)
        val player = createPlayer(emptyTile)
        val cat = player.follower("clockwork_cat")

        player.release("toy_mouse")
        tick(25)

        assertEquals(caught, toy("toy_mouse") == null)
        assertEquals(player, (cat.mode as Follow).target)
    }
}
