package content.minigame.bounty_hunter

import WorldTest
import content.area.wilderness.inMultiCombat
import content.area.wilderness.inWilderness
import content.bot.Bot
import content.bot.BotCommands
import content.bot.BotManager
import content.bot.BotTeam
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.allocation.BotWeightedSpawn
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotGameWorld
import content.bot.behaviour.action.BotTravel
import content.bot.behaviour.condition.BotLosing
import content.bot.bot
import content.entity.combat.Target
import content.entity.combat.damageDealers
import content.entity.combat.hit.directHit
import content.entity.combat.target
import content.entity.effect.freeze
import content.entity.player.effect.skulled
import content.skill.magic.book.modern.teleBlock
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class BountyBotsTest : WorldTest() {

    private lateinit var manager: BotManager
    private lateinit var provisioner: BotProvisioner
    private var count = 0

    private val allocation: BotWeightedSpawn
        get() = BotSpawns.get("bounty_world") as BotWeightedSpawn

    // Single combat, level 2
    private val low = Tile(3090, 3531)

    @BeforeEach
    fun setup() {
        settings["world.bounty"] = "true"
        setRandom(Random(42))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
        provisioner = BotProvisioner(manager::activity)
    }

    @AfterEach
    fun teardown() {
        settings["world.bounty"] = "false"
    }

    @Test
    fun `Every role stays within its combat levels and carries all of its equipment`() {
        for (role in allocation.roles) {
            val lowest = role.builds.single().first.id.substringAfterLast("_").toInt()
            val highest = when (lowest) {
                110 -> 119
                120 -> 126
                127 -> 138
                else -> lowest + 9
            }
            val player = bot(role.id, Areas["edgeville_bank"].random(), start = false)
            repeat(5) {
                provisioner.provision(player.bot, role, allocation.config.starterItems)
                assertTrue(player.combatLevel in lowest..highest) { "${role.id} is level ${player.combatLevel}" }
                val food = player.inventory.items.count { it.isNotEmpty() && it.def.options.contains("Eat") }
                val expected = manager.activity(role.activity)!!.loadout!!.options.single().first.inventory.sumOf { if (it.candidates.first() in setOf("lobster", "swordfish", "shark")) it.min!! else 0 }
                assertEquals(expected, food, role.id)
                for (slot in listOf(EquipSlot.Weapon, EquipSlot.Chest, EquipSlot.Legs, EquipSlot.Feet)) {
                    assertTrue(player.equipped(slot).isNotEmpty()) { "${role.id} has no $slot" }
                }
            }
        }
    }

    @Test
    fun `Bots of every ten combat levels are spawned before any repeat`() {
        val counts = allocation.roles.associate { it.id to 0 }.toMutableMap()
        val levels = mutableSetOf<String>()
        repeat(15) {
            val role = allocation.allocate(counts)!!
            counts[role.id] = counts.getValue(role.id) + 1
            levels.add(role.builds.single().first.id.substringAfterLast("_"))
        }
        assertEquals(12, levels.size)
    }

    @Test
    fun `Bots walk from the bank into the wilderness`() {
        val bot = bot("bounty_melee_20", Areas["edgeville_bank"].random())
        tickIf(300) { !bot.inWilderness }
        assertTrue(bot.inWilderness)
    }

    @Test
    fun `Bots get through the gates and web of the deep wilderness`() {
        val world = BotGameWorld()
        for ((from, to) in listOf(Tile(3224, 3900) to Tile(3224, 3907), Tile(3201, 3852) to Tile(3201, 3860), Tile(3154, 3924) to Tile(3158, 3956), Tile(3096, 3518) to Tile(3096, 3526), Tile(3096, 3526) to Tile(3096, 3516))) {
            val player = bot("bounty_melee_90", from, start = false)
            val travel = BotTravel.to(player.bot, world, to)
            var ticks = 0
            val frame = BehaviourFrame(manager.activity("bounty_melee_high")!!)
            while (ticks++ < 100 && travel.update(player.bot, world, frame) == BehaviourState.Running) {
                tick()
            }
            assertTrue(player.tile.distanceTo(to) in 0..1) { "Got to ${player.tile} instead of $to" }
        }
    }

    @Test
    fun `Bots of a similar level fight each other`() {
        val first = bot("bounty_melee_80", low)
        val second = bot("bounty_ranged_80", low.addX(4))
        tick(10)
        assertTrue(first.levels.get(Skill.Constitution) < first.levels.getMax(Skill.Constitution) || second.levels.get(Skill.Constitution) < second.levels.getMax(Skill.Constitution) || first.mode is CombatMovement)
    }

    @Test
    fun `Bots walk away from players they can't reach`() {
        // Behind the fence by the graveyard, being shot at from here would be free otherwise
        val enemy = fighter(Tile(3237, 3722), "enemy", level = 80)
        val bot = bot("bounty_melee_90", Tile(3237, 3723))
        bot["bounty_target"] = enemy.accountName
        tick(40)
        assertTrue(bot.tile.distanceTo(enemy.tile) > 10) { bot.tile.toString() }
        assertFalse(bot.mode is CombatMovement)
    }

    @Test
    fun `Team areas are all multi combat`() {
        for (area in Areas.tagged("bounty_spot_multi")) {
            val player = createPlayer(area.area.random())
            assertTrue(player.inMultiCombat) { area.name }
        }
        assertTrue(Areas.tagged("bounty_spot_multi").size > 2)
    }

    @Test
    fun `Players are given other players as targets before bots`() {
        val player = fighter(low, "hunter")
        val other = fighter(low.addY(40), "other_hunter")
        val bot = bot("bounty_melee_50", low.addX(2), start = false)
        for (hunter in listOf(player, other, bot)) {
            hunter["bounty_bullseye"] = 60
        }
        tick(101)
        assertTrue(player.hunts(other))
        assertTrue(other.hunts(player))
        assertFalse(bot.contains("bounty_target"))
    }

    @Test
    fun `Bots hunting each other are given up for a player without a target`() {
        val first = bot("bounty_melee_50", low, start = false)
        val second = bot("bounty_ranged_50", low.addX(2), start = false)
        first["bounty_target"] = second.accountName
        second["bounty_target"] = first.accountName
        val player = fighter(low.addY(30), "hunter")
        player["bounty_bullseye"] = 60
        tick(101)
        val target = if (player.hunts(first)) first else second
        assertTrue(player.hunts(target))
        assertTrue(target.hunts(player))
        assertFalse((if (target == first) second else first).contains("bounty_target"))
    }

    @Test
    fun `A player's target is never taken away for another player`() {
        val bot = bot("bounty_melee_50", low, start = false)
        val player = fighter(low.addY(30), "hunter")
        bot["bounty_target"] = player.accountName
        player["bounty_target"] = bot.accountName
        val other = fighter(low.addY(40), "other_hunter")
        other["bounty_bullseye"] = 60
        tick(101)
        assertTrue(player.hunts(bot))
        assertTrue(bot.hunts(player))
        assertFalse(other.contains("bounty_target"))
    }

    @Test
    fun `Bots of other activities aren't hunted`() {
        val bot = bot("bounty_melee_50", low, start = false)
        bot.bot.allocation = "world"
        val player = fighter(low.addY(30), "hunter")
        bot["bounty_bullseye"] = 60
        player["bounty_bullseye"] = 60
        tick(101)
        assertFalse(player.contains("bounty_target"))
    }

    @Test
    fun `Killing a bot gives generated loot and none of its own items`() {
        val killer = fighter(low, "killer")
        killer.inventory.add("coins", 80_000)
        killer.earningPotential = 100
        val bot = bot("bounty_melee_90", low.addX(1), start = false)
        // Nothing generated is a rune, so any found would have been carried
        bot.inventory.add("cosmic_rune", 5)
        val worn = bot.equipment.items.filter { it.isNotEmpty() }.map { it.id }
        kill(bot, killer)
        val loot = FloorItems.at(low.addX(1)).map { it.id }
        assertTrue(loot.contains("bones"))
        assertTrue(loot.size >= 6) { loot.toString() }
        assertFalse(loot.contains("cosmic_rune"))
        assertFalse(loot.contains("coins"))
        assertFalse(loot.contains("abyssal_whip"))
        assertEquals(worn, bot.equipment.items.filter { it.isNotEmpty() }.map { it.id })
        assertTrue(killer.earningPotential < 100)
    }

    @Test
    fun `Killing a bot without risking anything only gives bones and food`() {
        val killer = fighter(low, "killer")
        killer.earningPotential = 100
        val bot = bot("bounty_melee_90", low.addX(1), start = false)
        kill(bot, killer)
        assertTrue(FloorItems.at(low.addX(1)).size <= 9)
        assertTrue(FloorItems.at(low.addX(1)).map { it.id }.distinct().size <= 2)
        assertEquals(100, killer.earningPotential)
    }

    @Test
    fun `Bots killed by bots only leave bones`() {
        val killer = bot("bounty_melee_90", low, start = false)
        val victim = bot("bounty_ranged_90", low.addX(1), start = false)
        kill(victim, killer)
        assertEquals(listOf("bones"), FloorItems.at(low.addX(1)).map { it.id })
    }

    @Test
    fun `Players killed by bots drop their items`() {
        val killer = bot("bounty_melee_50", low, start = false)
        val victim = fighter(low.addX(1), "victim")
        victim.inventory.add("rune_platebody")
        kill(victim, killer)
        assertTrue(FloorItems.at(low.addX(1)).any { it.id == "rune_platebody" })
    }

    @Test
    fun `Bots are losing once they're low on food and health`() {
        val losing = BotLosing()
        val bot = bot("bounty_melee_90", low, start = false)
        val enemy = fighter(low.addX(1), "enemy", level = 80)
        assertFalse(losing.check(bot))
        bot.mode = CombatMovement(bot, enemy)
        bot.target = enemy
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        assertFalse(losing.check(bot))
        bot.levels.set(Skill.Constitution, bot.levels.getMax(Skill.Constitution) / 3)
        assertTrue(losing.check(bot))
        enemy.levels.set(Skill.Constitution, enemy.levels.getMax(Skill.Constitution) / 5)
        assertFalse(losing.check(bot)) { "Should finish off a dying player" }
    }

    @Test
    fun `Losing bots teleport away`() {
        val bot = bot("bounty_melee_20", Tile(3104, 3600))
        bot.inventory.remove("lobster", 16)
        tickIf(20) { bot.inWilderness }
        assertFalse(bot.inWilderness)
        assertEquals(4, bot.inventory.count("varrock_teleport"))
        // Restocked in the bank
        tickIf(100) { bot.inventory.count("lobster") == 0 }
        assertEquals(16, bot.inventory.count("lobster"))
    }

    @Test
    fun `Teleblocked bots run back to Edgeville while being attacked`() {
        val bot = bot("bounty_melee_90", Tile(3104, 3560))
        val enemy = fighter(Tile(3104, 3561), "enemy", level = 80)
        enemy.teleBlock(bot, 500)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.levels.set(Skill.Constitution, 300)
        tick(5)
        bot.directHit(enemy, 1)
        val start = bot.tile.y
        tick(5)
        bot.directHit(enemy, 1)
        tick(5)
        assertTrue(bot.tile.y < start - 5) { "Only got to ${bot.tile} from $start" }
        tickIf(150) { bot.inventory.count("shark") == 0 }
        assertTrue(bot.inventory.count("shark") > 0)
    }

    @Test
    fun `Frozen bots fight back`() {
        val bot = bot("bounty_melee_90", Tile(3104, 3560))
        val enemy = fighter(Tile(3104, 3561), "enemy", level = 90)
        enemy.teleBlock(bot, 500)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.levels.set(Skill.Constitution, 300)
        bot.freeze(20)
        val tile = bot.tile
        tick(8)
        assertEquals(tile, bot.tile)
        assertTrue(enemy.levels.get(Skill.Constitution) < enemy.levels.getMax(Skill.Constitution) || (bot.mode as? CombatMovement)?.target == enemy)
    }

    @Test
    fun `Teammates can't attack each other and follow their leader`() {
        val tile = Tile(3237, 3608)
        val leader = bot("bounty_melee_50_team", tile)
        val member = bot("bounty_melee_50_team", tile.addX(8))
        assertTrue(Target.attackable(leader, member, message = false))
        val team = BotTeam(3)
        for (player in listOf(leader, member)) {
            team.members.add(player.bot)
            player.bot.team = team
        }
        assertEquals(leader.bot, team.leader)
        assertFalse(Target.attackable(leader, member, message = false))
        manager.remove(member.bot)
        assertEquals(listOf(leader.bot), team.members)
    }

    @Test
    fun `Bots are skulled and teleport to Edgeville`() {
        val bot = bot("bounty_melee_50", low, start = false)
        assertTrue(bot.skulled)
        Teleport.teleport(bot, Tile(3222, 3218), "modern")
        tick(8)
        assertTrue(bot.tile in Areas["edgeville_teleport"]) { bot.tile.toString() }
    }

    private fun fighter(tile: Tile, name: String, level: Int = 48): Player {
        val player = createPlayer(tile, name)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.experience.set(skill, Level.experience(skill, level))
            player.levels.set(skill, level)
        }
        player.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 500))
        player.levels.set(Skill.Constitution, 500)
        return player
    }

    private fun kill(victim: Player, killer: Player) {
        victim.damageDealers[killer] = 100
        victim.levels.set(Skill.Constitution, 0)
        tick(8)
    }

    private fun bot(roleId: String, tile: Tile, start: Boolean = true): Player {
        val role = allocation.role(roleId)!!
        val player = createPlayer(tile, name = "bounty_bot_${count++}")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        provisioner.provision(bot, role, allocation.config.starterItems)
        if (start) {
            manager.add(bot)
            bot.pinned = role.activity
            bot.available.clear()
            bot.available.add(role.activity)
            manager.assign(bot, role.activity)
        }
        return player
    }
}
