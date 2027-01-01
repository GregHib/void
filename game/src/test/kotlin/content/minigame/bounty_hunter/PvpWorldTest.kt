package content.minigame.bounty_hunter

import WorldTest
import content.bot.Bot
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.player.effect.skulled
import content.entity.player.kept.ItemsKeptOnDeath
import content.quest.clearInstance
import content.quest.smallInstance
import dialogueOption
import npcOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import skipDialogues
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.LoginRefusal
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PvpWorldTest : WorldTest() {

    private val varrock = Tile(3212, 3424)
    private val bank = Tile(3185, 3440)
    private val field = Tile(3170, 3300)
    private val wilderness = Tile(3100, 3600)

    @BeforeEach
    fun setup() {
        setRandom(Random)
        settings["world.pvp"] = "true"
        settings["world.bounty"] = "false"
    }

    private fun fighter(tile: Tile, name: String, level: Int = 60): Player {
        val player = createPlayer(tile, name)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.experience.set(skill, Level.experience(skill, level))
            player.levels.set(skill, level)
        }
        player.stop("pvp_protection")
        player.stop("pvp_protection_used")
        return player
    }

    private fun zone(tile: Tile): String? {
        val player = fighter(tile, "zone_${tile.id}")
        return player["pvp_zone"]
    }

    @Test
    fun `Banks, guilds and special maps are safe`() {
        assertNull(zone(bank))
        assertNull(zone(Tile(3222, 3218)))
        assertNull(zone(Tile(3165, 3490)))
        assertNull(zone(Tile(3190, 3355)))
        assertNull(zone(Tile(2835, 10210)))
        assertNull(zone(Tile(2440, 5170)))
        assertNull(zone(Tile(2380, 9488)))
        assertNull(zone(Tile(3363, 9640)))
        assertNull(zone(Tile(3052, 3490, 1)))
        assertEquals("normal", zone(Tile(3052, 3490)))
    }

    @Test
    fun `Leaving an instance is dangerous straight away`() {
        val player = fighter(field, "traveller")
        val instance = player.smallInstance(Region(12850))
        player.tele(instance.tile)
        assertNull(player["pvp_zone"])

        player.tele(field)

        assertEquals("normal", player["pvp_zone"])
        player.clearInstance()
    }

    @Test
    fun `Busy places are hot zones and everywhere else is dangerous`() {
        assertEquals("hot", zone(varrock))
        assertEquals("hot", zone(wilderness))
        assertEquals("hot", zone(Tile(2965, 3380)))
        assertEquals("hot", zone(Tile(2662, 3305)))
        assertEquals("normal", zone(field))
        assertEquals("normal", zone(Tile(3097, 9870)))
    }

    @Test
    fun `Every bank on the surface is safe`() {
        for (area in Areas.tagged("bank")) {
            assertNull(zone(area.area.random()), area.name)
        }
    }

    @Test
    fun `Players can attack each other outside of safe zones`() {
        val player = fighter(field, "attacker")
        val target = fighter(field.addX(1), "target")
        assertTrue(Target.attackable(player, target))
        assertEquals("Attack", player.options.get(1))

        target.tele(bank)
        tick()
        assertFalse(Target.attackable(player, target))
        assertFalse(target.options.get(1) == "Attack")
    }

    @Test
    fun `Combat levels need to be close, more so outside of the wilderness`() {
        val player = fighter(field, "attacker", 60)
        val close = fighter(field.addX(1), "close", 70)
        val far = fighter(field.addX(2), "far", 85)
        assertTrue(Target.attackable(player, close))
        assertFalse(Target.attackable(player, far))

        for (fighter in listOf(player, far)) {
            fighter.tele(Tile(3100, 3900))
        }
        tick()
        assertTrue(Target.attackable(player, far))
    }

    @Test
    fun `Bots can't be attacked`() {
        val player = fighter(field, "attacker")
        val bot = createPlayer(field.addX(1), "robot") { it["bot"] = Bot(it) }
        bot.tele(field.addX(2))
        tick()
        assertFalse(Target.attackable(player, bot))
        assertFalse(bot.skulled)
    }

    @Test
    fun `New arrivals are protected until they attack`() {
        val player = fighter(field, "attacker")
        val target = fighter(varrock, "arriving")
        player.tele(Tile(3222, 3235).addX(20))
        Teleport.teleport(target, player.tile.addX(21), "modern")
        tick(7)
        assertFalse(Target.attackable(player, target))
        tick(10)
        assertTrue(Target.attackable(player, target))
    }

    @Test
    fun `First login is in Lumbridge with a manual and others where they were`() {
        val player = fighter(varrock, "first")
        player.clear("pvp_world_introduction")
        player.inventory.clear()
        player.tile = varrock
        assertNull(Spawn.login(player))
        assertTrue(player.tile in Areas["lumbridge_teleport"])
        Spawn.player(player)
        assertTrue(player.inventory.contains("wilderness_manual_pvp_worlds"))

        player.tile = varrock
        assertNull(Spawn.login(player))
        assertEquals(varrock, player.tile)
    }

    @Test
    fun `Low levels and borrowed items are refused`() {
        assertEquals(LoginRefusal.COMBAT_LEVEL, Spawn.login(createPlayer(varrock, "low")))
        val player = fighter(varrock, "borrower")
        player["borrowed_item"] = "rune_scimitar_lent"
        player.start("borrow_timeout", 1000, epochSeconds())
        player.inventory.add("rune_scimitar_lent")
        assertEquals(LoginRefusal.LENT_ITEMS, Spawn.login(player))
    }

    @Test
    fun `Everyone is skulled and keeps nothing`() {
        val player = fighter(varrock, "skulled")
        player.inventory.add("rune_scimitar")
        assertTrue(player.skulled)
        assertTrue(ItemsKeptOnDeath.kept(player, ItemsKeptOnDeath.getAllOrdered(player)).isEmpty())
        assertTrue(player["bounty_world", false])
    }

    @Test
    fun `Killer gets everything and extra drops`() {
        val killer = fighter(varrock, "killer")
        val victim = fighter(varrock.addX(1), "victim")
        killer.inventory.add("coins", 75_000)
        killer.earningPotential = 100
        victim.inventory.clear()
        victim.inventory.add("rune_scimitar")
        victim.inventory.add("coins", 75_000)
        victim.damageDealers[killer] = 100
        victim.levels.set(Skill.Constitution, 0)
        tick(8)

        val dropped = FloorItems.at(varrock.addX(1))
        assertTrue(dropped.any { it.id == "rune_scimitar" && it.owner == killer.accountName })
        assertEquals(75_000, dropped.filter { it.id == "coins" }.sumOf { it.amount }.coerceAtMost(75_000))
        assertTrue(dropped.size > 2)
        assertTrue(killer.earningPotential < 100)
        assertTrue(victim.inventory.isEmpty())
        assertFalse(victim.contains("bounty_target"))
        assertEquals(0, killer["bounty_rogue_kills", 0])
    }

    @Test
    fun `Earning potential builds up faster and further in hot zones`() {
        val hot = fighter(varrock, "hot")
        val normal = fighter(field, "normal")
        val safe = fighter(bank, "safe")
        for (player in listOf(hot, normal, safe)) {
            player.inventory.add("coins", 75_000)
        }
        tick(30 * 100 + 10)
        assertEquals(25, hot.earningPotential)
        assertEquals(10, normal.earningPotential)
        assertEquals(0, safe.earningPotential)

        normal.earningPotential = 35
        normal["earning_potential_minutes"] = 29
        tick(100)
        assertEquals(40, normal.earningPotential)
        normal["earning_potential_minutes"] = 29
        tick(100)
        assertEquals(40, normal.earningPotential)
    }

    @Test
    fun `Reaching a safe zone mid-fight isn't safe for ten seconds`() {
        val player = fighter(varrock, "fleeing")
        val attacker = fighter(varrock.addX(1), "pursuer")
        val other = fighter(varrock.addX(2), "bystander")
        player.hitBy(attacker)
        player.tele(bank)
        tick()
        assertTrue(player.fleeing)
        assertTrue(Target.attackable(attacker, player))
        assertFalse(Target.attackable(other, player))

        tick(20)
        assertFalse(player.fleeing)
        assertFalse(Target.attackable(attacker, player))
    }

    @Test
    fun `Moving between hot and normal zones doesn't count as fleeing`() {
        val player = fighter(varrock, "moving")
        val attacker = fighter(varrock.addX(1), "pursuer")
        player.hitBy(attacker)
        player.tele(field)
        tick()
        assertFalse(player.fleeing)
        assertEquals("normal", player["pvp_zone", ""])
    }

    @Test
    fun `Sell artefacts to Nastroth`() {
        val player = fighter(Tile(3222, 3212), "seller")
        val nastroth = createNPC("nastroth_lumbridge", Tile(3223, 3212))
        player.inventory.clear()
        player.inventory.add("ancient_statuette")
        player.npcOption(nastroth, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()
        player.skipDialogues()
        assertFalse(player.inventory.contains("ancient_statuette"))
        assertNotEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Worlds can't be both a PvP and bounty world`() {
        settings["world.bounty"] = "true"
        assertThrows<IllegalArgumentException> { PlayerKillingWorld() }
    }

    @Test
    fun `Normal worlds have no zones`() {
        settings["world.pvp"] = "false"
        val player = fighter(varrock, "normal")
        player.tele(field)
        tick()
        assertFalse(player.contains("pvp_zone"))
        assertFalse(player.skulled)
        assertFalse(player.options.get(1) == "Attack")
    }

    private fun Player.hitBy(attacker: Player) {
        start("under_attack", 50)
        this.attacker = attacker
        attackers = mutableListOf(attacker)
    }
}
