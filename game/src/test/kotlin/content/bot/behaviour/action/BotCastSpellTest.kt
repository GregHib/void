package content.bot.behaviour.action

import FakeRandom
import WorldTest
import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotGameWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.activity.BotActivity
import content.bot.behaviour.condition.BotHasClock
import content.entity.effect.frozen
import content.skill.magic.book.modern.teleBlocked
import content.skill.magic.spell.spellBook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class BotCastSpellTest : WorldTest() {

    // Deep wilderness, wide combat level range
    private val spot = Tile(3100, 3950)
    private var count = 0
    private val world by lazy { BotGameWorld() }

    @BeforeEach
    fun maxHits() {
        // Always hit for the most damage, spell effects like freezing need damage to land
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int) = until - 1
        })
    }

    private fun mage(magic: Int, runes: Map<String, Int>, staff: String = "staff"): Bot {
        val player = createPlayer(spot, "mage_${count++}")
        player.experience.set(Skill.Magic, Level.experience(Skill.Magic, magic))
        player.levels.set(Skill.Magic, magic)
        player.equipment.set(EquipSlot.Weapon.index, staff)
        for ((rune, amount) in runes) {
            player.inventory.add(rune, amount)
        }
        // Wilderness targets have to be at least combat level 20
        player.combatLevel = 60
        val bot = Bot(player)
        player["bot"] = bot
        return bot
    }

    private fun victim(at: Tile): Player {
        val player = createPlayer(at, "victim_${count++}")
        player["auto_retaliate"] = false
        // Survives the whole fight
        player.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 99))
        player.levels.set(Skill.Constitution, 990)
        player.combatLevel = 60
        return player
    }

    private fun engagedWith(bot: Bot): Player? = when (val mode = bot.player.mode) {
        is PlayerOnPlayerInteract -> mode.target
        is CombatMovement -> mode.target as? Player
        else -> null
    }

    /**
     * Updates [action] and ticks until [until] holds, true if it did within [ticks]
     */
    private fun run(bot: Bot, action: BotCastSpell, ticks: Int = 1, until: () -> Boolean = { false }): Boolean {
        val frame = BehaviourFrame(BotActivity("test"))
        repeat(ticks) {
            action.update(bot, world, frame)
            tick()
            if (until()) {
                return true
            }
        }
        return false
    }

    private fun priority(radius: Int = 8) = BotCastSpell(radius = radius, kite = false, priority = BotHasClock("priority"))

    private fun modernRunes() = mapOf("air_rune" to 1000, "water_rune" to 1000, "earth_rune" to 1000, "fire_rune" to 1000, "mind_rune" to 1000, "chaos_rune" to 1000, "nature_rune" to 1000)

    private fun ancientRunes() = modernRunes() + mapOf("death_rune" to 1000, "blood_rune" to 1000)

    @Test
    fun `Bots damage their target with the spells they autocast`() {
        for ((magic, runes) in listOf(15 to modernRunes(), 40 to modernRunes(), 75 to ancientRunes())) {
            val bot = mage(magic, runes)
            val target = victim(spot.add(3, 0))
            val before = target.levels.get(Skill.Constitution)

            run(bot, BotCastSpell(radius = 8, kite = false), ticks = 30) { target.levels.get(Skill.Constitution) < before }

            assertTrue(target.levels.get(Skill.Constitution) < before, "Magic $magic bot didn't hurt its target")
            bot.player.tele(Tile(3100, 3900))
            target.tele(Tile(3100, 3890))
        }
    }

    @Test
    fun `Low magic bots autocast the best modern strike they can`() {
        val bot = mage(15, modernRunes())
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("fire_strike", bot.player["autocast_spell", ""])
        assertEquals("modern_spellbook", bot.player.spellBook)
        assertNotNull(engagedWith(bot))
    }

    @Test
    fun `Mid magic bots autocast a modern bolt`() {
        val bot = mage(40, modernRunes())
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("fire_bolt", bot.player["autocast_spell", ""])
        assertEquals("modern_spellbook", bot.player.spellBook)
    }

    @Test
    fun `High magic bots without ice runes stay on the modern spellbook`() {
        // No death runes so no blasts or ice spells
        val bot = mage(80, modernRunes())
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("fire_bolt", bot.player["autocast_spell", ""])
        assertEquals("modern_spellbook", bot.player.spellBook)
    }

    @Test
    fun `High magic bots with death runes but not enough for ice rush still use modern blasts`() {
        val bot = mage(80, modernRunes() + mapOf("death_rune" to 1))
        victim(spot.add(2, 0))

        // The only death rune is used up by the first cast
        run(bot, BotCastSpell(radius = 8), ticks = 1)

        assertEquals("modern_spellbook", bot.player.spellBook)
        assertEquals("fire_blast", bot.player["autocast_spell", ""])
    }

    @Test
    fun `Elemental staves stand in for their rune`() {
        val bot = mage(15, mapOf("fire_rune" to 100, "mind_rune" to 100), staff = "staff_of_air")
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("fire_strike", bot.player["autocast_spell", ""])
    }

    @Test
    fun `Bots without the runes for any modern spell don't pick one`() {
        val bot = mage(15, mapOf("mind_rune" to 100))
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("", bot.player["autocast_spell", ""])
    }

    @Test
    fun `Ancient bots with ice runes autocast ice spells`() {
        val bot = mage(70, ancientRunes())
        victim(spot.add(2, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals("ancient_spellbook", bot.player.spellBook)
        assertTrue(bot.player["autocast_spell", ""].startsWith("ice_"), bot.player["autocast_spell", ""])
    }

    @Test
    fun `Modern bots cast bind on a priority target which isn't frozen`() {
        val bot = mage(20, modernRunes())
        val target = victim(spot.add(3, 0))
        target.start("priority", 1000)

        val frozen = run(bot, priority(), ticks = 60) { target.frozen }

        assertTrue(frozen, "Target wasn't frozen by bind")
        assertEquals("modern_spellbook", bot.player.spellBook)
    }

    @Test
    fun `Splashed bind spells don't freeze the target`() {
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.999
        })
        val bot = mage(20, modernRunes())
        val target = victim(spot.add(3, 0))
        target.start("priority", 1000)

        val frozen = run(bot, priority(), ticks = 20) { target.frozen }

        assertFalse(frozen)
        assertTrue(bot.player.inventory.count("nature_rune") < 1000, "Never cast bind")
    }

    @Test
    fun `Modern bots with the levels freeze priority targets with entangle`() {
        val bot = mage(80, modernRunes())
        val target = victim(spot.add(3, 0))
        target.start("priority", 1000)

        val frozen = run(bot, priority(), ticks = 60) { target.frozen }

        assertTrue(frozen, "Target wasn't frozen by entangle")
        assertEquals("modern_spellbook", bot.player.spellBook)
    }

    @Test
    fun `Controlling bots freeze targets who are running away`() {
        val bot = mage(20, modernRunes())
        val target = victim(spot.add(3, 0))

        val frozen = run(bot, BotCastSpell(radius = 8, kite = false, control = true), ticks = 90) {
            // Back and forth to stay in range
            if (target.steps.isEmpty()) {
                target.walkTo(if (target.tile.x > spot.x + 4) spot.add(2, 0) else spot.add(7, 0))
            }
            target.frozen
        }

        assertTrue(frozen, "Target wasn't frozen by bind")
    }

    @Test
    fun `Controlling bots don't waste time freezing somebody who stays`() {
        val bot = mage(20, modernRunes())
        val target = victim(spot.add(3, 0))

        val frozen = run(bot, BotCastSpell(radius = 8, kite = false, control = true), ticks = 60) { target.frozen }

        assertFalse(frozen)
        assertTrue(target.levels.get(Skill.Constitution) < 990)
    }

    @Test
    fun `Controlling bots teleblock and then attack with modern spells`() {
        val bot = mage(99, ancientRunes() + mapOf("law_rune" to 100))
        val target = victim(spot.add(3, 0))
        val action = BotCastSpell(radius = 8, kite = false, family = "modern", control = true)

        assertTrue(run(bot, action, ticks = 90) { target.teleBlocked }, "Target wasn't teleblocked")
        assertTrue(run(bot, action, ticks = 40) { bot.player["autocast_spell", ""] == "fire_surge" }, "Never went back to attacking")
        assertEquals("modern_spellbook", bot.player.spellBook)
    }

    @Test
    fun `Modern bots don't freeze targets which don't match the priority`() {
        val bot = mage(20, modernRunes())
        val target = victim(spot.add(3, 0))

        run(bot, priority(), ticks = 30)

        assertFalse(target.frozen)
        assertEquals(target, engagedWith(bot))
    }

    @Test
    fun `Ancient bots freeze priority targets with ice spells`() {
        val bot = mage(70, ancientRunes())
        val target = victim(spot.add(3, 0))
        target.start("priority", 1000)

        val frozen = run(bot, priority(), ticks = 80) { target.frozen }

        assertTrue(frozen, "Target wasn't frozen by an ice spell")
        assertEquals("ancient_spellbook", bot.player.spellBook)
        assertTrue(bot.player["autocast_spell", ""].startsWith("ice_"), bot.player["autocast_spell", ""])
    }

    @Test
    fun `Priority targets are attacked before a nearer enemy`() {
        val bot = mage(20, modernRunes())
        val decoy = victim(spot.add(1, 0))
        val target = victim(spot.add(5, 0))
        target.start("priority", 1000)

        val frozen = run(bot, priority(), ticks = 20) { target.frozen }

        assertTrue(frozen, "Priority target wasn't frozen")
        assertFalse(decoy.frozen)
    }

    @Test
    fun `Bots switch to a priority target mid fight`() {
        val bot = mage(20, modernRunes())
        val decoy = victim(spot.add(1, 0))
        val target = victim(spot.add(5, 0))
        val action = priority()

        run(bot, action, ticks = 3)
        assertEquals(decoy, engagedWith(bot))

        target.start("priority", 1000)
        val frozen = run(bot, action, ticks = 20) { target.frozen }

        assertTrue(frozen, "Priority target wasn't frozen")
        assertFalse(decoy.frozen)
    }

    @Test
    fun `Bots without a priority attack the nearest enemy`() {
        val bot = mage(20, modernRunes())
        val near = victim(spot.add(1, 0))
        victim(spot.add(5, 0))

        run(bot, BotCastSpell(radius = 8), ticks = 2)

        assertEquals(near, engagedWith(bot))
    }

    @Test
    fun `Fails without a target when there is no success condition`() {
        val bot = mage(20, modernRunes())

        val state = BotCastSpell(radius = 8).update(bot, world, BehaviourFrame(BotActivity("test")))

        assertEquals(BehaviourState.Failed(Reason.NoTarget), state)
    }
}
