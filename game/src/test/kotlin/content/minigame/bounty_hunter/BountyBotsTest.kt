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
import content.bot.behaviour.action.BotSpecAttack
import content.bot.behaviour.action.BotSwitchLoadout
import content.bot.behaviour.action.BotTravel
import content.bot.behaviour.action.ensureAutocast
import content.bot.behaviour.condition.BotLosing
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.bot
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.combat.hit.directHit
import content.entity.combat.target
import content.entity.effect.freeze
import content.entity.effect.frozen
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttack
import content.entity.player.combat.special.specialAttackEnergy
import content.entity.player.effect.skulled
import content.skill.magic.book.modern.teleBlock
import content.skill.magic.book.modern.teleBlockCounter
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.praying
import content.skill.summoning.follower
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.client.DummyClient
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

    private fun nearMageBank(player: Player) = Areas.tagged("bounty_spot_mage_bank").any { player.tile in it.area }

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
                val expected = LoadoutDefinitions.get(player.bot.loadout!!).inventory.sumOf { if (it.candidates.first() in setOf("lobster", "swordfish", "shark")) it.min!! else 0 }
                assertEquals(expected, food, role.id)
                for (slot in listOf(EquipSlot.Weapon, EquipSlot.Chest, EquipSlot.Legs, EquipSlot.Feet)) {
                    assertTrue(player.equipped(slot).isNotEmpty()) { "${role.id} has no $slot" }
                }
                for (item in player.inventory.items) {
                    if (item.isNotEmpty() && item.def.contains("special_energy")) {
                        assertTrue(player.hasRequirements(item)) { "${role.id} can't wield ${item.id}" }
                    }
                }
            }
        }
    }

    @Test
    fun `Bots of every ten combat levels are spawned before any repeat`() {
        val counts = allocation.roles.associate { it.id to 0 }.toMutableMap()
        val levels = mutableSetOf<String>()
        repeat(22) {
            val role = allocation.allocate(counts)!!
            counts[role.id] = counts.getValue(role.id) + 1
            levels.add(role.builds.single().first.id.substringAfterLast("_"))
        }
        assertEquals(12, levels.size)
    }

    @Test
    fun `Bots walk from Edgeville into the wilderness`() {
        val bot = bot("bounty_melee_20", Areas["edgeville_teleport"].random())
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
        val tile = Tile(3104, 3600)
        val first = bot("bounty_melee_80", tile)
        val second = bot("bounty_ranged_80", tile.addX(4))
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
        for (tag in listOf("bounty_spot_multi_mid", "bounty_spot_multi_high")) {
            val spots = Areas.tagged(tag)
            assertTrue(spots.size > 5)
            for (area in spots) {
                val player = createPlayer(area.area.random())
                assertTrue(player.inMultiCombat) { area.name }
                assertTrue(area.tags.any { it == "bounty_spot_mid" || it == "bounty_spot_high" || it == "bounty_spot_low" }) { "Nobody to fight in ${area.name}" }
            }
        }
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
    fun `Bots don't drop their items outside of bounty worlds either`() {
        val killer = fighter(low, "killer")
        val bot = bot("bounty_melee_90", low.addX(1), start = false)
        settings["world.bounty"] = "false"
        kill(bot, killer)
        assertTrue(FloorItems.at(low.addX(1)).isEmpty())
        assertTrue(bot.equipped(EquipSlot.Weapon).isNotEmpty())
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
    fun `Hybrids are half of the highest levels and none of the lowest`() {
        val counts = allocation.roles.associate { it.id to 0 }.toMutableMap()
        repeat(69) {
            val role = allocation.allocate(counts)!!
            counts[role.id] = counts.getValue(role.id) + 1
        }
        counts.keys.removeIf { "mage_bank" in it }
        fun share(levels: IntRange): Int {
            val bots = counts.filterKeys { Regex("\\d+").find(it)!!.value.toInt() in levels }
            return bots.filterKeys { "brid" in it }.values.sum() * 100 / bots.values.sum()
        }
        assertEquals(0, share(20..69))
        assertTrue(share(70..99) in 12..22) { "${share(70..99)}%" }
        assertTrue(share(100..119) in 28..38) { "${share(100..119)}%" }
        assertEquals(50, share(120..138))
        assertEquals(3, counts["bounty_melee_50_team"])
    }

    @Test
    fun `Bots finish weak targets with a special attack whatever weapon they wear`() {
        for (weapon in listOf("abyssal_whip", "rune_scimitar")) {
            val bot = bot("bounty_melee_90", low)
            bot.equipment.transaction { set(EquipSlot.Weapon.index, Item(weapon)) }
            val enemy = hunted(low.addX(1), "enemy_$weapon", bot)
            // Weak for their level but with enough left to survive any hit
            enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
            tickIf(80) {
                enemy.levels.set(Skill.Constitution, 420)
                bot.specialAttackEnergy == MAX_SPECIAL_ATTACK
            }
            assertTrue(bot.specialAttackEnergy < MAX_SPECIAL_ATTACK) { weapon }
            repeat(12) {
                enemy.levels.set(Skill.Constitution, 990)
                tick()
            }
            assertEquals(weapon, bot.equipped(EquipSlot.Weapon).id)
            manager.remove(bot.bot)
            Players.remove(bot)
            Players.remove(enemy)
        }
    }

    @Test
    fun `Bots without the level for a dragon dagger finish with a granite maul`() {
        for (role in listOf("bounty_melee_50", "bounty_melee_60", "bounty_pure_40")) {
            val bot = bot(role, low)
            assertTrue(bot.inventory.contains("granite_maul")) { role }
            val weapon = bot.equipped(EquipSlot.Weapon).id
            val shield = bot.equipped(EquipSlot.Shield).id
            val enemy = hunted(low.addX(1), "enemy_$role", bot)
            enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
            tickIf(80) {
                enemy.levels.set(Skill.Constitution, 420)
                bot.specialAttackEnergy == MAX_SPECIAL_ATTACK
            }
            assertTrue(bot.specialAttackEnergy < MAX_SPECIAL_ATTACK) { role }
            repeat(12) {
                enemy.levels.set(Skill.Constitution, 990)
                tick()
            }
            assertEquals(weapon, bot.equipped(EquipSlot.Weapon).id, role)
            assertEquals(shield, bot.equipped(EquipSlot.Shield).id, role)
            manager.remove(bot.bot)
            Players.remove(bot)
            Players.remove(enemy)
        }
    }

    @Test
    fun `Hybrids freeze a target and then attack with what they aren't praying against`() {
        val bot = bot("bounty_tribrid_120", low)
        val enemy = hunted(low.addX(5), "enemy", bot)
        val switch = BotSwitchLoadout(exploitTarget = true, cooldown = 0, swapsPerTick = 5)
        fun style(): String {
            // Changing weapon interrupts the fight for a moment
            bot.mode = CombatMovement(bot, enemy)
            bot.target = enemy
            switch.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
            bot["last_loadout_swap_tick"] = -100
            return bot["current_loadout", ""].substringAfter("bounty_tribrid").removePrefix("_").ifEmpty { "melee" }
        }
        assertEquals("magic", style())
        assertEquals("ancient_staff", bot.equipped(EquipSlot.Weapon).id)
        enemy.freeze(30)
        assertEquals("magic", style()) { "Would walk back up to a frozen melee fighter" }
        enemy["autocast_spell"] = "ice_barrage"
        assertEquals("melee", style())
        enemy.addVarbit(enemy.getActivePrayerVarKey(), "protect_from_melee")
        assertEquals("ranged", style())
        assertEquals("rune_crossbow", bot.equipped(EquipSlot.Weapon).id)
        assertEquals("runite_bolts", bot.equipped(EquipSlot.Ammo).id)
        enemy.addVarbit(enemy.getActivePrayerVarKey(), "protect_from_missiles")
        assertEquals("magic", style())
        enemy.removeVarbit(enemy.getActivePrayerVarKey(), "protect_from_melee")
        bot.freeze(30)
        assertEquals("magic", style()) { "Can't walk up to them while frozen" }
        bot.specialAttack = true
        enemy.addVarbit(enemy.getActivePrayerVarKey(), "protect_from_magic")
        assertEquals("magic", style()) { "Would waste the special attack" }
    }

    @Test
    fun `Frozen hybrids give up on a special attack which can't reach`() {
        val bot = bot("bounty_hybrid_120", low)
        val enemy = hunted(low.addX(5), "enemy", bot)
        enemy.equipment.set(EquipSlot.Weapon.index, "ancient_staff")
        enemy["autocast_spell"] = "ice_barrage"
        enemy.freeze(30)
        val switch = BotSwitchLoadout(exploitTarget = true, cooldown = 0, swapsPerTick = 5)
        fun switch(): String {
            bot.mode = CombatMovement(bot, enemy)
            bot.target = enemy
            switch.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
            return bot["current_loadout", ""]
        }
        bot.specialAttack = true
        assertEquals("bounty_hybrid", switch())
        assertTrue(bot.specialAttack)
        bot.freeze(30)
        assertEquals("bounty_hybrid_magic", switch())
        assertFalse(bot.specialAttack)
        assertEquals("ancient_staff", bot.equipped(EquipSlot.Weapon).id)
        assertEquals("ice_barrage", bot["autocast_spell", ""]) { "Would hit them with the staff" }
    }

    @Test
    fun `Hybrids only switch to a spell they can cast`() {
        val bot = bot("bounty_hybrid_120", low)
        val enemy = hunted(low.addX(5), "enemy", bot)
        val switch = BotSwitchLoadout(exploitTarget = true, cooldown = 0, swapsPerTick = 5)
        fun switch(magic: Int): String {
            bot.levels.set(Skill.Magic, magic)
            bot.mode = CombatMovement(bot, enemy)
            bot.target = enemy
            bot["last_loadout_swap_tick"] = -100
            bot["current_loadout"] = "bounty_hybrid"
            switch.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
            return bot["current_loadout", ""]
        }
        assertEquals("bounty_hybrid_magic", switch(94))
        assertEquals("ice_barrage", bot["autocast_spell", ""])
        // Saradomin brews lower magic
        assertEquals("bounty_hybrid_magic", switch(85))
        assertEquals("ice_blitz", bot["autocast_spell", ""])
        assertEquals("bounty_hybrid", switch(50))
        assertEquals("abyssal_whip", bot.equipped(EquipSlot.Weapon).id)
    }

    @Test
    fun `Hybrids attack robes with ranged and metal armour with magic`() {
        val bot = bot("bounty_tribrid_120", low)
        val enemy = hunted(low.addX(1), "enemy", bot)
        enemy.addVarbit(enemy.getActivePrayerVarKey(), "protect_from_melee")
        val switch = BotSwitchLoadout(exploitTarget = true, cooldown = 0, swapsPerTick = 5)
        fun style(): String {
            bot.mode = CombatMovement(bot, enemy)
            bot.target = enemy
            bot["last_loadout_swap_tick"] = -100
            switch.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
            return bot["current_loadout", ""]
        }
        assertEquals("bounty_tribrid_magic", style())
        enemy["autocast_spell"] = "ice_barrage"
        assertEquals("bounty_tribrid_ranged", style())
    }

    @Test
    fun `Melee bots switch to a bow against mages`() {
        val bot = bot("bounty_melee_90", low)
        val enemy = bot("bounty_magic_80", low.addX(4))
        bot["bounty_target"] = enemy.accountName
        enemy["bounty_target"] = bot.accountName
        tickIf(40) { bot["current_loadout", ""] != "bounty_melee_high_ranged" }
        assertEquals("bounty_melee_high_ranged", bot["current_loadout", ""])
        tick(3)
        assertEquals("rapid", bot["attack_type", ""])
    }

    @Test
    fun `Rangers step away from someone they froze`() {
        val bot = bot("bounty_ranged_100", low)
        val enemy = hunted(low.addX(1), "enemy", bot)
        bot.mode = CombatMovement(bot, enemy)
        bot.target = enemy
        enemy.freeze(30)
        tickIf(10) { bot.tile.distanceTo(enemy.tile) < 3 }
        assertTrue(bot.tile.distanceTo(enemy.tile) >= 3)
    }

    @Test
    fun `Finishing with melee waits while frozen out of reach`() {
        val bot = bot("bounty_ranged_100", low)
        val enemy = hunted(low.addX(5), "enemy", bot)
        enemy.levels.set(Skill.Constitution, 100)
        bot.mode = CombatMovement(bot, enemy)
        bot.target = enemy
        val special = BotSpecAttack(weapon = "dragon_claws")
        bot.freeze(30)
        special.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
        assertFalse(bot.specialAttack)
        bot.stop("frozen")
        special.update(bot.bot, BotGameWorld(), bot.bot.frames.first())
        assertTrue(bot.specialAttack)
        assertEquals("dragon_claws", bot.equipped(EquipSlot.Weapon).id)
    }

    @Test
    fun `Mages finish with claws and go back to casting`() {
        val bot = bot("bounty_magic_100", Tile(3104, 3600))
        bot.equipment.set(EquipSlot.Weapon.index, "ancient_staff")
        bot.equipment.set(EquipSlot.Shield.index, "mages_book")
        bot.inventory.remove("shark", 5)
        val enemy = hunted(Tile(3104, 3601), "enemy", bot)
        enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
        tickIf(80) {
            enemy.levels.set(Skill.Constitution, 440)
            bot.specialAttackEnergy > 0
        }
        assertEquals(0, bot.specialAttackEnergy)
        repeat(5) {
            enemy.levels.set(Skill.Constitution, 990)
            tick()
        }
        assertEquals("ancient_staff", bot.equipped(EquipSlot.Weapon).id)
        assertEquals("mages_book", bot.equipped(EquipSlot.Shield).id)
        assertTrue(bot["autocast", 0] != 0) { "Would hit them with the staff" }
    }

    @Test
    fun `Mages keep casting without room for a finishing weapon`() {
        val bot = bot("bounty_magic_100", Tile(3104, 3600))
        bot.equipment.set(EquipSlot.Weapon.index, "ancient_staff")
        bot.equipment.set(EquipSlot.Shield.index, "mages_book")
        while (bot.inventory.spaces > 0) {
            bot.inventory.add("shark")
        }
        val enemy = hunted(Tile(3104, 3601), "enemy", bot)
        enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
        repeat(15) {
            bot.levels.set(Skill.Constitution, 990)
            enemy.levels.set(Skill.Constitution, 440)
            tick()
        }
        assertEquals("ancient_staff", bot.equipped(EquipSlot.Weapon).id)
        assertFalse(bot.specialAttack)
        assertTrue(bot["autocast", 0] != 0) { "Would hit them with the staff" }
    }

    @Test
    fun `Bots pray against a target who interrupts a monster`() {
        val bot = bot("bounty_melee_110", low)
        val monster = createNPC("greater_demon_4", low.addY(1))
        bot.start("under_attack", 50)
        bot.attacker = monster
        bot.attackers = mutableListOf(monster)
        val enemy = hunted(low.addX(1), "interrupter", bot)
        enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
        enemy.interactPlayer(bot, "Attack")
        tickIf(20) {
            enemy.levels.set(Skill.Constitution, 990)
            !bot.praying("deflect_melee")
        }
        assertTrue(bot.praying("deflect_melee"))
    }

    @Test
    fun `Bots keep their boost on while they eat`() {
        val bot = bot("bounty_melee_127", low)
        val enemy = hunted(low.addX(1), "enemy", bot)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            enemy.levels.set(skill, 99)
            enemy.experience.set(skill, Level.experience(skill, 99))
        }
        tickIf(20) { !bot.praying("turmoil") }
        repeat(5) {
            bot.mode = EmptyMode
            enemy.levels.set(Skill.Constitution, 500)
            bot.levels.set(Skill.Constitution, 400)
            tick()
            assertTrue(bot.praying("turmoil"))
        }
    }

    @Test
    fun `The share of mage bank bots grows with the number of bots`() {
        val counts = allocation.roles.associate { it.id to 0 }.toMutableMap()
        val shares = (1..100).associateWith {
            val role = allocation.allocate(counts)!!
            counts[role.id] = counts.getValue(role.id) + 1
            counts.filterKeys { "mage_bank" in it }.values.sum()
        }
        assertEquals(3, shares[20])
        assertEquals(6, shares[60])
        assertEquals(12, shares[100])
    }

    @Test
    fun `Mage bank bots take the lever in Edgeville`() {
        val bot = bot("bounty_mage_bank_hybrid_120", Areas["edgeville_teleport"].random())
        val visited = mutableSetOf<Tile>()
        tickIf(250) {
            visited.add(bot.tile)
            !nearMageBank(bot)
        }
        assertTrue(Tile(3154, 3924) in visited)
        assertTrue(nearMageBank(bot)) { bot.tile.toString() }
    }

    @Test
    fun `Other bots walk to the deep wilderness`() {
        val bot = bot("bounty_hybrid_120", Tile(3093, 3476), start = false)
        val route = mutableListOf<Int>()
        val world = BotGameWorld()
        assertTrue(world.find(bot, route, Tile(3174, 3936)))
        assertFalse(route.any { world.graph.endTile(it) == Tile(3154, 3924) })
    }

    @Test
    fun `Bots cut through the webs on both sides of the mage bank lever`() {
        val world = BotGameWorld()
        for (role in listOf("bounty_mage_bank_hybrid_120", "bounty_mage_bank_magic_110")) {
            for ((from, to) in listOf(Tile(3104, 3962) to Areas["mage_bank"].first(), Tile(2539, 4712) to Tile(3098, 3960))) {
                val player = bot(role, from, start = false)
                val travel = BotTravel.to(player.bot, world, to)
                var ticks = 0
                val frame = BehaviourFrame(manager.activity("bounty_melee_high")!!)
                while (ticks++ < 100 && travel.update(player.bot, world, frame) == BehaviourState.Running) {
                    tick()
                }
                assertTrue(player.tile.distanceTo(to) in 0..1) { "Got to ${player.tile} instead of $to" }
                // For the next one to cut through as well
                tick(101)
            }
        }
    }

    @Test
    fun `Losing mage bank bots restock once they can't be attacked anymore`() {
        val bot = bot("bounty_mage_bank_hybrid_120", Tile(3090, 3956), start = false)
        val enemy = hunted(Tile(3091, 3957), "enemy", bot)
        enemy.playerOption(bot, "Attack")
        tick(3)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.beastOfBurden.clear()
        bot.levels.set(Skill.Constitution, 400)
        start(bot)
        tickIf(30) { bot.tile !in Areas["mage_bank"] }
        assertTrue(bot.tile in Areas["mage_bank"]) { bot.tile.toString() }
        assertTrue(bot.fleeing)
        assertEquals(0, bot.inventory.count("shark"))
        tickIf(20) { bot.inventory.count("shark") == 0 }
        assertFalse(bot.fleeing)
        assertEquals(10, bot.inventory.count("shark"))
        assertEquals(30, bot.beastOfBurden.count("shark"))
    }

    @Test
    fun `Mage bank bots run for Edgeville while levers are blocked`() {
        val bot = bot("bounty_mage_bank_hybrid_120", Tile(3121, 3953), start = false)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.beastOfBurden.clear()
        start(bot)
        tickIf(20) { bot.bot.travel == null }
        assertTrue(bot.bot.travel!!.destination in Areas["mage_bank"])
        fighter(Tile(3000, 3700), "blocker").teleBlock(bot, 200)
        tick(2)
        assertTrue(bot.bot.travel!!.destination in Areas["edgeville_bank"])
    }

    @Test
    fun `Mage bank bots only leave to hunt down players`() {
        val bot = bot("bounty_mage_bank_hybrid_120", Tile(3121, 3953))
        val other = bot("bounty_hybrid_120", low, start = false)
        bot["bounty_target"] = other.accountName
        tick(3)
        assertNull(bot.bot.quarry)
        bot["bounty_target"] = fighter(low.addY(2), "player").accountName
        tick(3)
        assertEquals("player", bot.bot.quarry?.accountName)
    }

    @Test
    fun `Bots take food from their pack yak once they run low`() {
        val bot = bot("bounty_mage_bank_tribrid_127", Tile(3121, 3953))
        tick(3)
        assertEquals("pack_yak_familiar", bot.follower?.id)
        assertEquals(30, bot.beastOfBurden.count("shark"))
        bot.inventory.remove("shark", 6)
        tick(5)
        assertEquals(9, bot.inventory.count("shark"))
        assertEquals(24, bot.beastOfBurden.count("shark"))
        assertTrue(bot.inWilderness)
    }

    @Test
    fun `Blocked mage bank bots log out for a while to get rid of other bots`() {
        val bot = blocked()
        bot.client = DummyClient()
        val chaser = bot("bounty_hybrid_120", bot.tile.addX(12), start = false)
        chaser["bounty_target"] = bot.accountName
        bot["bounty_target"] = chaser.accountName
        start(bot)
        tickIf(20) { Players.findByAccount(bot.accountName) != null }
        assertFalse(chaser.contains("bounty_target"))
        tick(70)
        assertNull(Players.findByAccount(bot.accountName))
        tickIf(100) { Players.findByAccount(bot.accountName)?.bot?.frames.isNullOrEmpty() }
        val returned = Players.findByAccount(bot.accountName)!!
        assertEquals(bot.tile, returned.tile)
        assertEquals(bot.teleBlockCounter, returned.teleBlockCounter)
        assertEquals(bot.levels.get(Skill.Constitution), returned.levels.get(Skill.Constitution))
        assertEquals(bot.equipment.items.toList(), returned.equipment.items.toList())
        assertEquals(bot.inventory.items.toList(), returned.inventory.items.toList())
        assertEquals("bounty_mage_bank_hybrid_120", returned.bot.role)
        tick(5)
        assertEquals("pack_yak_familiar", returned.follower?.id)
        assertTrue(returned.bot.travel!!.destination in Areas["edgeville_bank"])
        returned["bounty_bullseye"] = 60
        chaser["bounty_bullseye"] = 60
        tick(101)
        assertFalse(chaser.contains("bounty_target"))
    }

    @Test
    fun `Blocked mage bank bots don't log out on players`() {
        val bot = blocked()
        val player = fighter(bot.tile.addX(12), "chaser")
        player["bounty_target"] = bot.accountName
        val chaser = bot("bounty_hybrid_120", bot.tile.addX(13), start = false)
        chaser["bounty_target"] = bot.accountName
        start(bot)
        tick(10)
        assertTrue(bot in Players)
        player.clear("bounty_target")
        chaser.tele(bot.tile.addX(5))
        tickIf(10) { bot in Players }
    }

    @Test
    fun `Hybrids keep changing into robes which have been worn in a fight`() {
        val bot = bot("bounty_mage_bank_tribrid_127", low, start = false)
        val frame = BehaviourFrame(manager.activity("bounty_mage_bank_tribrid")!!.copy(boundLoadout = "bounty_mage_bank_tribrid"))
        fun switch(loadout: String) = BotSwitchLoadout(to = loadout, cooldown = -1, swapsPerTick = 4).update(bot.bot, BotGameWorld(), frame)
        repeat(2) {
            for ((loadout, chest) in listOf("bounty_tribrid_magic" to "ahrims_robe_top", "bounty_tribrid_ranged" to "karils_top", "bounty_mage_bank_tribrid" to "bandos_chestplate")) {
                switch(loadout)
                assertTrue(bot.equipped(EquipSlot.Chest).id.startsWith(chest)) { "Wearing ${bot.equipped(EquipSlot.Chest).id} for $loadout" }
                bot.start("under_attack", 10)
                tick(3)
            }
        }
        assertEquals("ahrims_robe_top_100", bot.inventory.items.first { it.id.startsWith("ahrims_robe_top") }.id)
    }

    @Test
    fun `Hybrids stand on frozen opponents between attacks`() {
        val bot = bot("bounty_hybrid_120", low, start = false)
        val enemy = hunted(low.addX(1), "enemy", bot)
        enemy.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 990))
        // Otherwise they'd rather stay away and cast
        enemy.experience.set(Skill.Prayer, Level.experience(Skill.Prayer, 99))
        enemy.levels.set(Skill.Prayer, 99)
        enemy.addVarbit(enemy.getActivePrayerVarKey(), "protect_from_magic")
        start(bot)
        tickIf(20) { bot.combatTarget() == null }
        enemy.freeze(60)
        tick(6)
        enemy["auto_retaliate"] = true
        bot.levels.clear(Skill.Constitution)
        var under = 0
        var hits = 0
        var last = bot["action_delay", 0]
        repeat(24) {
            enemy.levels.set(Skill.Constitution, 900)
            tick()
            if (bot.tile == enemy.tile) under++
            if (bot["action_delay", 0] != last) hits++
            last = bot["action_delay", 0]
        }
        assertEquals(bot.levels.getMax(Skill.Constitution), bot.levels.get(Skill.Constitution)) { "They shouldn't be able to hit back" }
        assertTrue(under >= 14) { "Only underneath for $under ticks" }
        assertTrue(hits >= 5) { "Only attacked $hits times" }
    }

    @Test
    fun `Frozen bots plant seeds to get away from whoever stands on them`() {
        val tile = (0..20).map { low.addX(it) }.first { GameObjects.getLayer(it, ObjectLayer.GROUND_DECORATION) == null && GameObjects.getLayer(it, ObjectLayer.GROUND) == null }
        val bot = bot("bounty_hybrid_120", tile, start = false)
        val enemy = hunted(tile.addX(1), "enemy", bot)
        bot.freeze(60)
        start(bot)
        tickIf(20) { bot.combatTarget() == null }
        assertEquals(tile, bot.tile)
        enemy.tele(tile)
        tickIf(20) { bot.tile == tile }
        assertEquals(19, bot.inventory.count("mithril_seeds"))
        tickIf(10) { bot.combatTarget() != enemy }
        assertTrue(bot.frozen)
    }

    private fun blocked(): Player {
        val bot = bot("bounty_mage_bank_hybrid_120", Tile(3121, 3953), start = false)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.beastOfBurden.clear()
        fighter(Tile(3000, 3700), "blocker").teleBlock(bot, 400)
        return bot
    }

    private fun hunted(tile: Tile, name: String, bot: Player): Player {
        val enemy = fighter(tile, name)
        enemy["bounty_target"] = bot.accountName
        bot["bounty_target"] = enemy.accountName
        return enemy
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
    fun `Losing bots teleport with a glory from deeper in the wilderness`() {
        val bot = bot("bounty_hybrid_120", Tile(3104, 3700))
        assertEquals("amulet_of_glory_4", bot.equipped(EquipSlot.Amulet).id)
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        tickIf(20) { !bot.delayed }
        while (bot.inWilderness && bot.delayed) {
            assertNull(bot.bot.travel) { "The way from the wilderness is useless after teleporting" }
            tick()
        }
        assertFalse(bot.inWilderness)
        tickIf(100) { bot.inventory.count("shark") == 0 }
        assertTrue(bot.inventory.count("shark") > 0)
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
    fun `Fleeing ice casters don't stop for bystanders`() {
        val bot = bot("bounty_magic_100", Tile(3104, 3560))
        val enemy = fighter(Tile(3104, 3556), "bystander", level = 99)
        enemy.teleBlock(bot, 500)
        ensureAutocast(bot, "ice_rush")
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.levels.set(Skill.Constitution, 300)
        tickIf(40) { bot.inWilderness }
        assertFalse(bot.inWilderness) { "Only got to ${bot.tile}" }
        assertEquals(500, enemy.levels.get(Skill.Constitution))
    }

    @Test
    fun `Fleeing ice casters freeze whoever is chasing them`() {
        val bot = bot("bounty_magic_100", Tile(3104, 3560))
        val enemy = fighter(Tile(3104, 3564), "pursuer", level = 99)
        enemy.teleBlock(bot, 500)
        ensureAutocast(bot, "ice_rush")
        bot.inventory.remove("shark", bot.inventory.count("shark"))
        bot.levels.set(Skill.Constitution, 300)
        enemy.playerOption(bot, "Attack")
        tickIf(20) { bot.combatTarget() == null }
        assertEquals(enemy, bot.combatTarget())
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
        enemy.playerOption(bot, "Attack")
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
            start(player)
        }
        return player
    }

    private fun start(player: Player) {
        val bot = player.bot
        val activity = allocation.role(bot.role!!)!!.activity
        manager.add(bot)
        bot.pinned = activity
        bot.available.clear()
        bot.available.add(activity)
        manager.assign(bot, activity)
    }
}
