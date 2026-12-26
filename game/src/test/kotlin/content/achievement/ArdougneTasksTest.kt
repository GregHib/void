package content.achievement

import WorldTest
import dialogueOption
import interfaceOption
import itemOnNpc
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArdougneTasksTest : WorldTest() {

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

    @Test
    fun `Haggle the silk merchant up to 60 coins`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("silk", 2)
        val merchant = createNPC("silk_merchant_ardougne", emptyTile.addX(1))

        player.npcOption(merchant, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals(120, player.inventory.count("coins"))
        assertEquals(0, player.inventory.count("silk"))
        assertTrue(player["silky_smooth_task", false])
    }

    @Test
    fun `Quick selling silk doesn't count as haggling`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("silk", 2)
        val merchant = createNPC("silk_merchant_ardougne", emptyTile.addX(1))

        player.npcOption(merchant, "Sell-silk-for-20gp")
        tick(2)

        assertEquals(40, player.inventory.count("coins"))
        assertFalse(player["silky_smooth_task", false])
    }

    @Test
    fun `Sell a cat to a civilian`() {
        for ((claimed, runes) in listOf(false to 100, true to 200)) {
            val player = createPlayer(emptyTile)
            if (claimed) {
                player.addVarbit("task_rewards_claimed", "ardougne_easy")
            }
            player.inventory.add("pet_cat")
            val civilian = createNPC("civilian_underground_pass", emptyTile.addX(1))

            player.npcOption(civilian, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()

            assertEquals(runes, player.inventory.count("death_rune"))
            assertEquals(0, player.inventory.count("pet_cat"))
            assertTrue(player["a_cat_is_for_life_task", false])
        }
    }

    @Test
    fun `Kittens can't be sold`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pet_kitten")
        val civilian = createNPC("civilian_underground_pass", emptyTile.addX(1))

        player.itemOnNpc(civilian, 0)
        tick(2)

        assertEquals(1, player.inventory.count("pet_kitten"))
        assertFalse(player["a_cat_is_for_life_task", false])
    }

    @Test
    fun `Burst one of Brother Omad's balloons`() {
        val player = createPlayer(Tile(2604, 3210))
        val omad = createNPC("brother_omad_monastery", Tile(2605, 3210))
        skipMissing(true)
        player["monks_friend"] = "completed"

        player.npcOption(omad, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        val balloon = (2600..2612).flatMap { x -> (3206..3216).flatMap { y -> GameObjects.at(Tile(x, y)) } }.first { it.id.startsWith("party_balloon") }
        player.objectOption(balloon, "Burst")
        tickIf { !player["party_pooper_task", false] }

        assertTrue(GameObjects.at(balloon.tile).none { it.id == balloon.id })
    }

    @Test
    fun `Monkeys get put back in the cage`() {
        val player = createPlayer(Tile(2608, 3277))
        player.equipment.set(EquipSlot.Weapon.index, "monkey_greegree")
        val minder = createNPC("monkey_minder_ardougne", Tile(2608, 3278))

        player.npcOption(minder, "Talk-to")
        tick(2)
        player.skipDialogues()
        tick(2)

        assertEquals(Tile(2603, 3279), player.tile)
        assertTrue(player["get_your_stinking_hands_off_me_task", false])
    }

    @Test
    fun `Monkey minder lets people out of the cage`() {
        val player = createPlayer(Tile(2604, 3276))
        val minder = createNPC("monkey_minder_ardougne_2", Tile(2602, 3274))

        player.npcOption(minder, "Talk-to")
        tick(2)
        player.skipDialogues()
        tick(2)
        player.walkTo(Tile(2608, 3271))
        tick(12)

        assertEquals(Tile(2608, 3271), player.tile)
    }

    @Test
    fun `Ask Tindel about swords`() {
        val player = createPlayer(emptyTile)
        val tindel = createNPC("tindel_marchant_port_khazard", emptyTile.addX(1))

        player.npcOption(tindel, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertTrue(player["theyre_long_and_pointy_task", false])
    }

    @Test
    fun `Buy a kebab from Marion`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("coins", 25)
        val marion = createNPC("marion", emptyTile.addX(1))

        player.npcOption(marion, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("skewered_kebab"))
        assertTrue(player["dont_eat_the_pointy_bit_task", false])
    }

    @Test
    fun `Read the star noticeboard`() {
        val player = createPlayer(Tile(2442, 3190))
        val board = GameObjects.find(Tile(2442, 3191), "shooting_star_noticeboard_observatory")

        player.objectOption(board, "Read")
        tick(4)

        assertTrue(player["star_seeker_task", false])
    }

    @Test
    fun `Zooknock makes a greegree from a talisman and remains`() {
        skipMissing(true)
        val player = createPlayer(emptyTile)
        player.inventory.add("monkey_bones")
        val zooknock = createNPC("zooknock", emptyTile.addX(1))
        player.itemOnNpc(zooknock, 0)
        tick(2)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("monkey_bones"))

        player.inventory.add("monkey_talisman")
        player.itemOnNpc(zooknock, 0)
        tick(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("monkey_greegree"))
        assertEquals(0, player.inventory.count("monkey_bones"))
        assertEquals(0, player.inventory.count("monkey_talisman"))
    }

    @Test
    fun `Watchtower teleport only counts once it's cast`() {
        val player = createPlayer(emptyTile)
        player.interfaceOption("modern_spellbook", "watchtower_teleport", "Cast")
        tick(9)
        assertEquals(emptyTile, player.tile)
        assertFalse(player["who_wants_to_watch_the_watchtower_task", false])

        player.experience.set(Skill.Magic, Level.experience(Skill.Magic, 58))
        player.levels.set(Skill.Magic, 58)
        player.inventory.add("law_rune", 2)
        player.inventory.add("earth_rune", 2)
        player.interfaceOption("modern_spellbook", "watchtower_teleport", "Cast")
        tick(9)

        assertTrue(player["who_wants_to_watch_the_watchtower_task", false])
    }

    @Test
    fun `The silk merchant's offer of 25 coins can be refused`() {
        for ((option, coins) in listOf(2 to 0, 1 to 50)) {
            val player = createPlayer(emptyTile)
            player.inventory.add("silk", 2)
            val merchant = createNPC("silk_merchant_ardougne", emptyTile.addX(1))

            player.npcOption(merchant, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()
            player.dialogueOption(2)
            player.skipDialogues()
            assertEquals(2, player.inventory.count("silk"))
            player.dialogueOption(option)
            player.skipDialogues()

            assertEquals(coins, player.inventory.count("coins"))
        }
    }
}
