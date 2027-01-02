package content.minigame.barbarian_assault

import WorldTest
import containsMessage
import content.area.wilderness.inMultiCombat
import content.entity.combat.Target
import content.entity.combat.attacking
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.combat.underAttack
import content.entity.effect.stunned
import content.entity.effect.toxin.antiPoison
import content.entity.effect.toxin.poison
import content.entity.effect.toxin.poisonDamage
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.quest.instance
import content.skill.magic.spell.hasSpellItems
import content.skill.prayer.prayersBlocked
import content.social.trade.offer
import floorItemOption
import interfaceOption
import itemOnItem
import itemOnNpc
import itemOnObject
import itemOption
import kotlinx.coroutines.test.runTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.DefaultMode
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.Items
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.swap
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Area
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class BarbarianAssaultTest : WorldTest() {

    private val roles = listOf("attacker", "defender", "collector", "healer", "attacker")

    private fun team(room: Int = 1, size: Int = 5): List<Player> {
        setRandom(Random(42))
        val start = Tables.tile("barbarian_assault_rooms.room_$room.inside")
        val players = (0 until size).map { index ->
            createPlayer(start, "ba_$index").also {
                // Nobody is left in a room on logging in
                it.tele(start)
                it["barbarian_assault_tutorial"] = 11
                it["barbarian_assault_wave"] = room
                it.experience.set(Skill.Constitution, 14_000_000.0)
                it.levels.set(Skill.Constitution, 990)
            }
        }
        val team = AssaultTeam(players.first(), room)
        for ((index, player) in players.withIndex()) {
            if (index > 0) {
                team.members.add(player)
            }
            team.roles[player] = roles[index]
            player["barbarian_assault_team"] = team
        }
        tick()
        return players
    }

    private fun start(room: Int = 1): List<Player> {
        val players = team(room)
        BarbarianAssault.start(players.first().assaultTeam!!)
        tick(3)
        return players
    }

    private val List<Player>.wave: PenanceWave
        get() = first().penanceWave!!
    private val List<Player>.attacker get() = this[0]
    private val List<Player>.defender get() = this[1]
    private val List<Player>.collector get() = this[2]
    private val List<Player>.healer get() = this[3]

    /**
     * Keeps everyone healthy and out of the way
     */
    private fun List<Player>.wait(ticks: Int) {
        repeat(ticks) {
            for (player in this) {
                player.levels.clear(Skill.Constitution)
            }
            tick()
        }
    }

    private fun PenanceWave.kill(npc: NPC) = npc.directHit(players.first(), npc.levels.get(Skill.Constitution), "instant_kill")

    private fun PenanceWave.obj(x: Int, y: Int, layer: Int): GameObject = GameObjects.getLayer(tile(Tile(x, y)), layer)!!

    /**
     * A runner about to take a turn in which it looks for bait
     */
    private fun PenanceWave.hunter(tile: Tile): NPC = spawnOf("runner", tile).also { it["penance_age"] = 9 }

    private fun PenanceWave.spawnOf(kind: String, tile: Tile): NPC {
        val npc = createNPC(row.npc(kind), tile)
        npc["penance_wave"] = this
        npc["penance_age"] = 0
        penance.add(npc)
        return npc
    }

    @Test
    fun `Starting a wave takes the team into their own arena with what their role needs`() {
        val players = team()
        players.attacker.equipment.set(EquipSlot.Cape.index, "obsidian_cape")
        BarbarianAssault.start(players.first().assaultTeam!!)
        tick(3)

        val wave = players.wave
        for (player in players) {
            assertEquals(wave.instance, Instances.owner(player.tile))
            assertTrue(player.hasOpen("barbarian_assault_${player.assaultRole}"))
            assertTrue(player.prayersBlocked())
            assertTrue(player.containsMessage("---- Wave: 1 ----"))
        }
        assertEquals("attacker_lvl_1", players.attacker.equipped(EquipSlot.Cape).id)
        assertTrue(players.attacker.inventory.contains("obsidian_cape"))
        assertTrue(players.attacker.inventory.contains("attacker_horn"))
        assertTrue(players.collector.inventory.contains("collection_bag"))
        assertEquals(wave.tile(Tile(31, 18)), players.first().tile)
    }

    @Test
    fun `Every wave sends its full numbers without going over the limit`() {
        for (number in 1..9) {
            val players = start(number)
            val wave = players.wave
            var most = 0
            var ticks = 0
            while (players.first().penanceWave != null && ticks++ < 1000) {
                players.wait(1)
                for (kind in PenanceWave.KINDS) {
                    val alive = wave.alive(kind)
                    most = maxOf(most, alive.size)
                    assertTrue(alive.size <= wave.row.int("${kind}_limit")) { "wave $number $kind" }
                    if (ticks % 25 == 0) {
                        alive.firstOrNull()?.let { wave.kill(it) }
                    }
                }
            }
            for (kind in PenanceWave.KINDS) {
                assertEquals(wave.row.int("${kind}s"), wave.killed(kind)) { "wave $number $kind" }
            }
            assertTrue(most > 1)
            assertTrue(players.first().containsMessage("All of the Penance Runners have been killed!"))
            assertEquals(number + 1, players.first().get("barbarian_assault_wave", 1))
            assertTrue(players.all { it.tile in Areas["barbarian_assault_room_${number + 1}"] })
            assertTrue(players.first().hasOpen("barbarian_assault_results"))
            afterEach()
            beforeEach()
        }
    }

    @Test
    fun `Calls change for everybody and never repeat`() {
        val players = start()
        val wave = players.wave
        val before = wave.calls.toMap()
        wave.heard["attacker"] = before.getValue("attacker")
        players.wait(50)
        for ((role, call) in wave.calls) {
            assertFalse(call == before[role]) { role }
        }
        assertTrue(wave.heard.isEmpty())
    }

    @Test
    fun `Horns tell the partner what was called out`() {
        val players = start()
        val wave = players.wave
        players.attacker.itemOption("Tell-blue", "attacker_horn")
        tick()
        assertEquals("blue_egg", wave.heard["collector"])
        players.collector.itemOption("Tell-style4", "collector_horn")
        tick()
        assertEquals("defensive", wave.heard["attacker"])
        players.healer.itemOption("Medic", "healer_horn")
        tick()
        assertTrue(players.healer in wave.medics)
    }

    @Test
    fun `Horn of glory calls to any role`() {
        val players = start()
        val wave = players.wave
        val defender = players.defender
        defender.tele(wave.tile(Tile(49, 19)))
        tick()
        defender.objectOption(wave.obj(49, 20, ObjectLayer.GROUND), "Call")
        tick(12)
        assertTrue(defender.hasOpen("horn_of_glory"))
        defender.interfaceOption("horn_of_glory", "poisoned_meat", "Call")
        tick()
        assertEquals("poisoned_meat", wave.heard["healer"])
        defender.interfaceOption("horn_of_glory", "controlled", "Call")
        tick()
        assertEquals("controlled", wave.heard["attacker"])
    }

    @Test
    fun `The wrong style hurts the attacker and the right one adds their level`() {
        val players = start()
        val wave = players.wave
        val attacker = players.attacker
        val fighter = wave.spawnOf("fighter", attacker.tile.addY(3))
        fighter.start("action_delay", 100)
        wave.calls["attacker"] = "aggressive"
        attacker["attack_style"] = "accurate"
        assertEquals(0, attacker.hit(fighter, offensiveType = "slash", damage = 100))
        tick(2)
        assertEquals(1, wave.score("wrong_attacks"))
        assertEquals(970, attacker.levels.get(Skill.Constitution))

        attacker["attack_style"] = "aggressive"
        assertEquals(110, attacker.hit(fighter, offensiveType = "slash", damage = 100))
        assertEquals(10, attacker.hit(fighter, offensiveType = "slash", damage = -1))
        attacker["barbarian_assault_attacker_level"] = 5
        assertEquals(60, attacker.hit(fighter, offensiveType = "slash", damage = 10))
        assertEquals(1, wave.score("wrong_attacks"))
    }

    @Test
    fun `Spells and arrows have to match the call`() {
        val players = start()
        val wave = players.wave
        val attacker = players.attacker
        val fighter = wave.spawnOf("ranger", attacker.tile.addY(3))
        wave.calls["attacker"] = "defensive"
        assertEquals(60, attacker.hit(fighter, offensiveType = "magic", spell = "fire_blast", damage = 50))
        assertEquals(0, attacker.hit(fighter, offensiveType = "magic", spell = "ice_rush", damage = 50))
        attacker.equipment.set(EquipSlot.Ammo.index, "iron_arrow", 10)
        assertEquals(0, attacker.hit(fighter, offensiveType = "range", damage = 50))
        attacker.equipment.set(EquipSlot.Ammo.index, "mithril_arrow", 10)
        assertEquals(60, attacker.hit(fighter, offensiveType = "range", damage = 50))
    }

    @Test
    fun `Only attackers can fight and nobody can hurt runners or healers`() {
        val players = start()
        val wave = players.wave
        val tile = players.attacker.tile.addY(3)
        val fighter = wave.spawnOf("fighter", tile)
        assertTrue(Target.attackable(players.attacker, fighter))
        assertFalse(Target.attackable(players.healer, fighter))
        assertTrue(players.healer.containsMessage("These Penance are immune to your attacks."))
        assertFalse(Target.attackable(players.attacker, wave.spawnOf("runner", tile.addX(1))))
        fighter.start("stunned", 10)
        assertFalse(Target.attackable(players.attacker, fighter))
    }

    @Test
    fun `Bait keeps its quality after the call changes and kills beside a trap`() {
        val players = start()
        val wave = players.wave
        val defender = players.defender
        val trap = wave.tile(Tile(45, 34))
        wave.calls["defender"] = "tofu"
        defender.inventory.add("tofu")
        defender.tele(trap.addY(1))
        tick()
        defender.itemOption("Drop", "tofu", optionIndex = 0)
        tick()
        assertTrue(wave.bait.single().good)
        wave.calls["defender"] = "worms"
        defender.tele(trap.add(-5, -5))
        val runners = List(3) { wave.hunter(trap.add(-2, 1)) }
        tickIf(20) { runners.any { !it.dead } }
        // All three share it and the trap is left broken
        assertEquals(0, wave.traps[trap])
        assertEquals(3, wave.killed("runner"))
        assertTrue(wave.bait.isEmpty())
        tick(4)
        assertEquals("runner_trap_broken", GameObjects.getLayer(trap, ObjectLayer.GROUND_DECORATION)!!.id)
        assertTrue(defender.containsMessage("A Penance Runner broke the trap to the east!"))
    }

    @Test
    fun `Bad bait sends a runner back north`() {
        val players = start()
        val wave = players.wave
        val tile = wave.tile(Tile(35, 25))
        val runner = wave.hunter(tile)
        wave.bait.add(PenanceWave.Bait(FloorItems.add(tile.addX(1), "worms"), good = false))
        tickIf(20) { wave.bait.isNotEmpty() }
        tick(8)
        assertFalse(runner.dead)
        // Further than the five steps of a turn
        assertTrue(runner.tile.y > tile.y + 5)
    }

    @Test
    fun `Runners pick the newest bait of the first zone in order rather than the closest`() {
        val players = start()
        val wave = players.wave
        val tile = wave.tile(Tile(28, 28))
        val near = PenanceWave.Bait(FloorItems.add(tile.addY(-1), "worms"), good = true)
        val far = PenanceWave.Bait(FloorItems.add(tile.add(5, 5), "tofu"), good = true)
        wave.bait.add(far)
        wave.bait.add(near)
        val runner = wave.hunter(tile)
        tickIf(6) { runner.get<PenanceWave.Bait>("penance_bait") == null }
        assertEquals(far, runner.get<PenanceWave.Bait>("penance_bait"))
    }

    @Test
    fun `Runners who reach the cave escape and are sent again`() {
        val players = start()
        val wave = players.wave
        val runner = wave.spawnOf("runner", wave.tile(Tile(31, 14)))
        tickIf(20) { wave.escaped == 0 }
        assertEquals(1, wave.escaped)
        // Long enough to be heard
        assertTrue(runner in wave.penance)
        tick(4)
        assertEquals(1, wave.escaped)
        assertEquals(0, wave.killed("runner"))
        assertFalse(runner in wave.penance)
    }

    @Test
    fun `Healers only notice runners close by and never give up on a player`() {
        val players = start()
        val wave = players.wave
        for (player in players) {
            player.tele(wave.tile(Tile(49, 19)))
        }
        val healer = wave.spawnOf("healer", wave.tile(Tile(30, 28)))
        healer["penance_tagged"] = wave.ticks
        val runner = wave.spawnOf("runner", healer.tile.addX(7))
        for (npc in listOf(healer, runner)) {
            npc.start("movement_delay", 100)
        }
        players.wait(20)
        assertNull(healer.get<Character>("penance_target"))
        runner.tele(healer.tile.addX(4))
        players.wait(5)
        assertEquals(runner, healer.get<Character>("penance_target"))
        // Out of sight and out of reach
        healer["penance_target"] = players.healer
        players.wait(20)
        assertEquals(players.healer, healer.get<Character>("penance_target"))
    }

    @Test
    fun `Left alone runners find their own way out`() {
        val players = start()
        val wave = players.wave
        for (player in players) {
            player.tele(wave.tile(Tile(49, 19)))
        }
        repeat(600) {
            if (wave.escaped == 0) {
                players.wait(1)
            }
        }
        assertTrue(wave.escaped > 0)
    }

    @Test
    fun `Traps are mended with a hammer and logs`() {
        val players = start()
        val wave = players.wave
        val defender = players.defender
        val trap = wave.tile(Tile(45, 34))
        wave.traps[trap] = 1
        RunnerTraps.spring(wave, trap, 1)
        tick(4)
        defender.tele(trap.addY(1))
        tick()
        defender.objectOption(wave.obj(45, 34, ObjectLayer.GROUND_DECORATION), "Fix")
        tick(3)
        assertTrue(defender.containsMessage("You need a hammer to fix traps."))
        defender.inventory.add("hammer")
        defender.inventory.add("logs")
        defender.objectOption(wave.obj(45, 34, ObjectLayer.GROUND_DECORATION), "Fix")
        tick(9)
        assertEquals(2, wave.traps[trap])
        assertFalse(defender.inventory.contains("logs"))
        assertTrue(defender.inventory.contains("hammer"))
        assertEquals("runner_trap", wave.obj(45, 34, ObjectLayer.GROUND_DECORATION).id)
    }

    @Test
    fun `Nothing comes out of a barricaded cave until it gives way`() {
        val players = start()
        val wave = players.wave
        val defender = players.defender
        defender.inventory.add("hammer")
        defender.inventory.add("logs")
        defender.tele(wave.tile(Tile(36, 47)))
        tick()
        defender.objectOption(wave.obj(35, 48, ObjectLayer.GROUND), "Block")
        tick(8)
        assertTrue("runner" in wave.blocked)
        assertEquals("penance_cave_blocked", wave.obj(35, 48, ObjectLayer.GROUND).id)
        players.wait(8)
        assertEquals(0, wave.alive("runner").size)
        players.wait(40)
        assertFalse("runner" in wave.blocked)
        assertTrue(wave.alive("runner").isNotEmpty())
    }

    @Test
    fun `Eggs of the wrong colour explode and others fill the bag first`() {
        val players = start()
        val wave = players.wave
        val collector = players.collector
        wave.calls["collector"] = "red_egg"
        val tile = collector.tile
        repeat(3) {
            collector.floorItemOption(FloorItems.add(tile, "red_egg"), "Take")
            tick(2)
        }
        assertEquals(2, collector["collection_bag_red_egg", 0])
        assertEquals(1, collector.inventory.count("red_egg"))
        assertEquals(3, wave.score("eggs_collected"))
        collector.floorItemOption(FloorItems.add(tile, "blue_egg"), "Take")
        tick(2)
        assertEquals(940, collector.levels.get(Skill.Constitution))
        assertEquals(1, wave.score("eggs_exploded"))
        val healer = players.healer
        healer.floorItemOption(FloorItems.add(healer.tile, "red_egg"), "Take")
        tick(2)
        assertFalse(healer.inventory.contains("red_egg"))
        assertTrue(healer.containsMessage("Only the Collector can pick up penance eggs."))
        // There's nowhere for the right colour to go either
        while (collector.inventory.spaces > 0) {
            collector.inventory.add("blue_egg")
        }
        collector.levels.clear()
        collector.floorItemOption(FloorItems.add(tile, "red_egg"), "Take")
        tick(2)
        assertEquals(940, collector.levels.get(Skill.Constitution))
        assertEquals(3, wave.score("eggs_collected"))
        assertEquals(2, wave.score("eggs_exploded"))
    }

    @Test
    fun `Splash damage never goes up further from an explosive egg`() {
        val players = start()
        val wave = players.wave
        val target = wave.spawnOf("healer", wave.tile(Tile(25, 38)))
        val near = wave.spawnOf("healer", wave.tile(Tile(26, 38)))
        val far = wave.spawnOf("healer", wave.tile(Tile(28, 38)))
        for (npc in listOf(target, near, far)) {
            // Never gets to the end of its rest
            npc["penance_tagged"] = Int.MAX_VALUE
            npc.start("movement_delay", 100)
        }
        wave.eggs["red_egg"] = 5
        val defender = players.defender
        defender.tele(wave.tile(Tile(21, 33)))
        tick()
        val full = near.levels.get(Skill.Constitution)
        repeat(5) {
            val before = listOf(near, far).map { npc -> npc.levels.get(Skill.Constitution) }
            defender.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
            tick(3)
            defender.interfaceOption("egg_launcher", "healer_explosive", "Select")
            tick(9)
            val (closest, furthest) = listOf(near, far).mapIndexed { index, npc -> before[index] - npc.levels.get(Skill.Constitution) }
            assertTrue(closest in 0..15)
            assertTrue(furthest in 0..closest)
        }
        assertTrue(near.levels.get(Skill.Constitution) < full)
    }

    @Test
    fun `Penance killed by an explosive egg are gone even if another comes out of the cave beside them`() {
        val players = start()
        val wave = players.wave
        val tile = wave.tile(Tile(25, 38))
        val target = wave.spawnOf("healer", tile)
        target["penance_tagged"] = Int.MAX_VALUE
        target.start("movement_delay", 100)
        wave.eggs["red_egg"] = 1
        val defender = players.defender
        defender.tele(wave.tile(Tile(21, 33)))
        tick()
        target.levels.set(Skill.Constitution, 10)
        defender.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
        tick(3)
        // One is always on its way out as the egg lands
        for (ticks in 1..10) {
            target.queue("spawn_$ticks", ticks) {
                wave.penance.add(NPCs.add(target.id, tile))
            }
        }
        defender.interfaceOption("egg_launcher", "healer_explosive", "Select")
        tick(20)
        assertEquals(1, wave.killed("healer"))
        assertFalse(target in wave.penance)
        assertEquals(-1, target.index)
    }

    @Test
    fun `Whoever fires a launcher turns to it rather than to the target`() {
        val players = start()
        val wave = players.wave
        val healer = wave.spawnOf("healer", wave.tile(Tile(15, 38)))
        healer.start("movement_delay", 100)
        wave.eggs["blue_egg"] = 1
        val defender = players.defender
        defender.tele(wave.tile(Tile(21, 33)))
        tick()
        defender.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
        tick(3)
        defender.face(Direction.WEST)
        tick()
        defender.interfaceOption("egg_launcher", "healer_stun", "Select")
        tick()
        assertEquals(0, wave.eggs["blue_egg"])
        assertEquals(wave.tile(Tile(21, 34)), Tile(defender.visuals.face.targetX, defender.visuals.face.targetY))
    }

    @Test
    fun `The launcher closes when its user is healed but not when the calls change`() {
        val players = start()
        val wave = players.wave
        val attacker = players.attacker
        val healer = players.healer
        wave.eggs["red_egg"] = 1
        healer.inventory.add("healing_vial_4")
        healer.tele(attacker.tile.addX(1))
        attacker.levels.set(Skill.Constitution, 900)
        tick()
        attacker.open("egg_launcher")
        PenanceCalls.change(wave)
        assertTrue(attacker.hasOpen("egg_launcher"))
        healer.interfaceOnPlayerItem(attacker, "healing_vial_4")
        tick(4)
        assertFalse(attacker.hasOpen("egg_launcher"))
    }

    @Test
    fun `Drinking from the spring restores more with each level`() {
        val players = start()
        val healer = players.healer
        val spring = players.wave.obj(27, 15, ObjectLayer.GROUND)
        healer.tele(players.wave.tile(Tile(27, 16)))
        tick()
        for ((level, life, energy) in listOf(Triple(1, 109, 20), Triple(5, 545, 40))) {
            healer["barbarian_assault_healer_level"] = level
            healer.levels.set(Skill.Constitution, 100)
            healer.runEnergy = 0
            healer.objectOption(spring, "Drink-from")
            tick(3)
            assertEquals(100 + life, healer.levels.get(Skill.Constitution))
            assertEquals(energy.toDouble(), healer.runEnergy * 100.0 / MAX_RUN_ENERGY, 1.5)
        }
    }

    @Test
    fun `The converter needs a second level and only goes one way`() {
        val players = start()
        val wave = players.wave
        val collector = players.collector
        collector.inventory.add("blue_egg")
        collector.inventory.add("green_egg")
        collector.inventory.add("red_egg")
        collector.tele(wave.tile(Tile(36, 15)))
        tick()
        collector.objectOption(wave.obj(36, 14, ObjectLayer.GROUND), "Convert")
        tick(3)
        assertTrue(collector.inventory.contains("blue_egg"))
        collector["barbarian_assault_collector_level"] = 5
        collector.objectOption(wave.obj(36, 14, ObjectLayer.GROUND), "Convert")
        tick(3)
        assertEquals(0, collector.inventory.count("blue_egg"))
        assertEquals(1, collector.inventory.count("green_egg"))
        assertEquals(2, collector.inventory.count("red_egg"))
    }

    @Test
    fun `Launchers fire what the collector loads at the chosen Penance`() {
        val players = start()
        val wave = players.wave
        val collector = players.collector
        repeat(6) { collector.inventory.add("red_egg") }
        collector["collection_bag_green_egg"] = 2
        collector.tele(wave.tile(Tile(23, 34)))
        tick()
        collector.objectOption(wave.obj(22, 34, ObjectLayer.GROUND), "Load")
        tick(4)
        assertEquals(5, wave.eggs["red_egg"])
        assertEquals(2, wave.eggs["green_egg"])
        assertEquals(1, collector.inventory.count("red_egg"))
        assertEquals(0, collector["collection_bag_green_egg", 0])

        val healer = wave.spawnOf("healer", wave.tile(Tile(25, 38)))
        val runner = wave.spawnOf("runner", wave.tile(Tile(26, 38)))
        healer["penance_tagged"] = Int.MAX_VALUE
        healer.start("movement_delay", 100)
        val defender = players.defender
        defender.tele(wave.tile(Tile(21, 33)))
        tick()
        defender.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
        tick(3)
        assertTrue(defender.hasOpen("egg_launcher"))
        defender.interfaceOption("egg_launcher", "runner_explosive", "Select")
        tick(9)
        assertEquals(4, wave.eggs["red_egg"])
        assertEquals(15, runner.levels.get(Skill.Constitution))
        defender.interfaceOption("egg_launcher", "runner_explosive", "Select")
        tick(9)
        assertTrue(runner.dead || runner.index == -1)
        assertEquals(1, wave.killed("runner"))
    }

    @Test
    fun `Stun eggs only do their damage once the stun is over`() {
        val players = start()
        val wave = players.wave
        val healer = wave.spawnOf("healer", wave.tile(Tile(25, 38)))
        // Never gets to the end of its rest
        healer["penance_tagged"] = Int.MAX_VALUE
        healer.start("movement_delay", 100)
        wave.eggs["blue_egg"] = 1
        val defender = players.defender
        defender.tele(wave.tile(Tile(21, 33)))
        tick()
        val full = healer.levels.get(Skill.Constitution)
        defender.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
        tick(3)
        defender.interfaceOption("egg_launcher", "healer_stun", "Select")
        tickIf(20) { !healer.stunned }
        assertTrue(healer.stunned)
        tick(8)
        assertTrue(healer.stunned)
        assertEquals(full, healer.levels.get(Skill.Constitution))
        tick(4)
        assertFalse(healer.stunned)
        assertEquals(full - 15, healer.levels.get(Skill.Constitution))
    }

    @Test
    fun `Healers are poisoned by the called food and one pack kills up to wave six`() {
        val players = start(6)
        val wave = players.wave
        val healer = players.healer
        val target = wave.spawnOf("healer", healer.tile.addY(2))
        wave.calls["healer"] = "poisoned_meat"
        healer.inventory.add("poisoned_tofu")
        healer.inventory.add("poisoned_meat")
        healer.itemOnNpc(target, healer.inventory.indexOf("poisoned_tofu"))
        tickIf(20) { healer.inventory.contains("poisoned_tofu") }
        assertEquals(1, wave.score("wrong_poison"))
        assertEquals(550, target.levels.get(Skill.Constitution))
        assertTrue(healer.containsMessage("That's the wrong type of poisoned food to use! Penalty!"))
        healer.itemOnNpc(target, healer.inventory.indexOf("poisoned_meat"))
        tickIf(20) { healer.inventory.contains("poisoned_meat") }
        assertEquals(502, target.levels.get(Skill.Constitution))
        players.wait(130)
        assertTrue(target.dead || target.index == -1)
    }

    @Test
    fun `One pack isn't enough on wave seven`() {
        val players = start(7)
        val wave = players.wave
        val target = wave.spawnOf("healer", wave.tile(Tile(30, 30)))
        PenanceHealers.poison(target, players.healer, 48)
        players.wait(150)
        assertFalse(target.dead)
    }

    @Test
    fun `Penance healers poison players then heal runners`() {
        val players = start()
        val wave = players.wave
        val runner = wave.spawnOf("runner", players.healer.tile.add(0, 6))
        runner.start("stunned", 200)
        runner.levels.set(Skill.Constitution, 10)
        wave.spawnOf("healer", players.healer.tile.add(1, 4))
        tickIf(20) { players.none { it.poisonDamage > 0 } }
        runner.levels.set(Skill.Constitution, 10)
        repeat(60) {
            if (runner.levels.get(Skill.Constitution) < 50) {
                players.wait(1)
            }
        }
        assertEquals(50, runner.levels.get(Skill.Constitution))
    }

    @Test
    fun `Healing gives points for what was restored and cures poison`() {
        val players = start()
        val wave = players.wave
        val healer = players.healer
        healer.tele(wave.tile(Tile(27, 16)))
        tick()
        healer.objectOption(wave.obj(27, 15, ObjectLayer.GROUND), "Take-from")
        tick(3)
        assertTrue(healer.containsMessage("There was nothing to fill."))
        healer.inventory.add("healing_vial")
        healer.objectOption(wave.obj(27, 15, ObjectLayer.GROUND), "Take-from")
        tick(3)
        assertTrue(healer.inventory.contains("healing_vial_4"))
        assertTrue(healer.containsMessage("Your vial has been filled."))
        val target = players.attacker
        target.tele(healer.tile.addX(1))
        tick()
        target.levels.set(Skill.Constitution, 930)
        wave.medics.add(target)
        healer.poison(target, 28)
        healer.interfaceOnPlayerItem(target, "healing_vial_4")
        tick(4)
        assertEquals(60 + 0, wave.score("life_points_healed") / 10 * 10)
        assertTrue(target.containsMessage("and your poison is cured."))
        assertFalse(target in wave.medics)
        assertTrue(healer.inventory.contains("healing_vial_3"))
    }

    private fun Player.interfaceOnPlayerItem(target: Player, item: String) {
        val slot = inventory.indexOf(item)
        mode = ItemOnPlayerInteract(target, "inventory:inventory", inventory[slot], slot, this)
    }

    @Test
    fun `Machines only supply the role they're for`() {
        val players = start()
        val wave = players.wave
        fun use(player: Player, x: Int, option: String) {
            player.tele(wave.tile(Tile(x, 15)))
            tick()
            player.objectOption(wave.obj(x, 14, ObjectLayer.GROUND), option)
            tick(3)
        }
        use(players.attacker, 33, "Take-runes")
        assertEquals(50, players.attacker.inventory.count("elemental_rune"))
        assertEquals(50, players.attacker.inventory.count("catalytic_rune"))
        use(players.attacker, 33, "Take-arrows")
        use(players.attacker, 33, "Take-arrows")
        assertEquals(50, players.attacker.inventory.count("mithril_arrow"))
        use(players.defender, 33, "Take-runes")
        assertFalse(players.defender.inventory.contains("elemental_rune"))
        use(players.defender, 34, "Stock-up")
        assertTrue(players.defender.inventory.isFull())
        assertEquals(9, players.defender.inventory.count("tofu"))
        use(players.healer, 35, "Stock-up")
        assertEquals(1, players.healer.inventory.count("healing_vial"))
        assertTrue(players.healer.inventory.isFull())
    }

    @Test
    fun `Everyone is returned with nothing from the arena when someone dies`() {
        val players = start()
        val wave = players.wave
        val attacker = players.attacker
        attacker.inventory.add("rune_scimitar")
        attacker.inventory.add("mithril_arrow", 50)
        attacker.inventory.add("elemental_rune", 50)
        players.defender.inventory.add("logs")
        players.defender.inventory.add("hammer")
        players.wait(12)
        // Large hits are partly absorbed
        while (!attacker.dead) {
            attacker.directHit(1000)
        }
        tick(12)
        assertTrue(wave.over)
        for (player in players) {
            assertNull(player.penanceWave)
            assertNull(player.instance())
            assertTrue(player.tile in Areas["barbarian_assault_room_1"]) { "${player.accountName} ${player.tile}" }
            assertEquals(5, player.assaultTeam?.members?.size)
            assertEquals(player.levels.getMax(Skill.Constitution), player.levels.get(Skill.Constitution))
            assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
            assertFalse(player.prayersBlocked())
        }
        assertEquals(listOf("rune_scimitar"), attacker.inventory.items.filter { it.isNotEmpty() }.map { it.id })
        assertTrue(players.defender.inventory.isEmpty())
        assertTrue(FloorItems.at(attacker.tile).isEmpty())
        tick(110)
        assertFalse(Instances.isInstance(wave.instance))
        assertTrue(NPCs.none { it.id.startsWith("penance_") && it.penanceWave != null })
    }

    @Test
    fun `A hammer brought from home is kept`() {
        val players = team()
        players.defender.inventory.add("hammer")
        BarbarianAssault.start(players.first().assaultTeam!!)
        tick(3)
        players.defender.inventory.add("hammer")
        val wave = players.wave
        players.healer.tele(wave.tile(Tile(22, 16)))
        tick()
        players.healer.objectOption(wave.obj(21, 16, ObjectLayer.GROUND), "Climb-up")
        tick(5)
        assertTrue(wave.over)
        assertEquals(1, players.defender.inventory.count("hammer"))
        // Whoever left is out of the team, the rest carry on
        assertNull(players.healer.assaultTeam)
        assertEquals(4, players.defender.assaultTeam?.members?.size)
        assertFalse(players.healer.tile in Areas["barbarian_assault_room_1"])
    }

    @Test
    fun `Logging out ends the wave for the others`() {
        val players = start()
        val wave = players.wave
        Despawn.player(players.collector)
        tick(2)
        assertTrue(wave.over)
        assertFalse(players.collector.inventory.contains("collection_bag"))
        assertFalse(Instances.owner(players.collector.tile) == wave.instance)
        assertTrue(players.healer.tile in Areas["barbarian_assault_room_1"])
    }

    @Test
    fun `Supplies are taken off anyone who logs in with them`() {
        val player = createPlayer(Tile(3200, 3200), "stowaway") {
            it.inventory.add("omega_egg")
            it.inventory.add("collection_bag_3")
            it.inventory.add("hammer")
            it.equipment.set(EquipSlot.Cape.index, "healer_lvl_5")
        }
        assertEquals(listOf("hammer"), player.inventory.items.filter { it.isNotEmpty() }.map { it.id })
        assertTrue(player.equipment.isEmpty())
    }

    @Test
    fun `The Queen is only beaten with omega eggs handed around the team`() {
        val players = start(10)
        val wave = players.wave
        for (kind in PenanceWave.KINDS) {
            wave.killed[kind] = wave.row.int("${kind}s")
        }
        for (npc in wave.penance.toList()) {
            NPCs.remove(npc)
        }
        wave.penance.clear()
        repeat(60) { if (wave.queen == null) players.wait(1) }
        val queen = wave.queen!!
        assertTrue(wave.ticks < 100)
        assertFalse(Target.attackable(players.attacker, queen))
        assertEquals("horn_of_glory_rubble", wave.obj(49, 20, ObjectLayer.GROUND).id)
        players.wait(30)
        val area = queen.tile.add(-1, -1).toCuboid(7, 7)
        assertTrue(area.toZonesFloor().any { it.id == "yellow_egg" } || wave.instance.tile.toCuboid(64, 64).toZonesFloor().any { it.id == "yellow_egg" })
        assertTrue(PenanceQueen.spawn(wave).size in 1..4)

        val (attacker, defender, collector, healer) = players
        val spot = wave.tile(Tile(18, 20))
        for ((index, player) in players.withIndex()) {
            player.tele(spot.addX(index))
        }
        players.wait(1)
        collector.inventory.add("yellow_egg")
        collector.interfaceOnPlayerItem(defender, "yellow_egg")
        players.wait(3)
        assertTrue(collector.containsMessage("You only need to pass yellow eggs to a Healer."))
        collector.interfaceOnPlayerItem(healer, "yellow_egg")
        players.wait(4)
        assertTrue(healer.inventory.contains("yellow_egg"))

        healer.tele(wave.tile(Tile(18, 19)))
        players.wait(1)
        healer.itemOnObject(wave.obj(18, 18, ObjectLayer.GROUND), healer.inventory.indexOf("yellow_egg"))
        players.wait(3)
        assertTrue(healer.inventory.contains("poisoned_egg"))
        healer.inventory.replaceAll("poisoned_egg", attacker)
        attacker.inventory.add("spikes_barbarian_assault")
        attacker.itemOnItem("spikes_barbarian_assault", "poisoned_egg")
        players.wait(1)
        assertTrue(attacker.inventory.contains("spiked_and_poisoned_egg"))
        attacker.inventory.replaceAll("spiked_and_poisoned_egg", defender)
        defender.tele(wave.tile(Tile(16, 20)))
        players.wait(1)
        defender.itemOnObject(wave.obj(16, 19, ObjectLayer.GROUND), defender.inventory.indexOf("spiked_and_poisoned_egg"))
        players.wait(3)
        assertTrue(defender.inventory.contains("omega_egg"))

        wave.eggs["omega_egg"] = 9
        healer.tele(wave.tile(Tile(21, 33)))
        players.wait(1)
        healer.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
        players.wait(2)
        repeat(300) {
            if (players.first().penanceWave != null && !queen.dead) {
                if (healer.hasOpen("egg_launcher")) {
                    healer.interfaceOption("egg_launcher", "queen_omega", "Select")
                } else {
                    healer.objectOption(wave.obj(21, 34, ObjectLayer.GROUND_DECORATION), "Shoot")
                }
                players.wait(1)
            }
        }
        assertTrue(queen.dead)
        repeat(40) { if (players.first().penanceWave != null) players.wait(1) }
        assertNull(players.first().penanceWave)
        assertEquals(80, healer["barbarian_assault_healer_points", 0])
        assertEquals(5, healer["barbarian_assault_attacker_points", 0])
        assertEquals(1, healer["barbarian_assault_wave", 1])
        assertTrue(healer["penance_queen_killed", false])
        assertTrue(healer.tile in Areas["barbarian_assault_room_1"])
    }

    private fun Inventory.replaceAll(item: String, target: Player) {
        remove(item)
        target.inventory.add(item)
    }

    private fun Area.toZonesFloor() = toZones().flatMap { zone -> FloorItems.at(zone).flatten() }

    @Test
    fun `The next wave starts by itself unless somebody leaves`() {
        val players = team(2)
        val team = players.first().assaultTeam!!
        AssaultRooms.countdown(team)
        tick(2)
        assertTrue(players.last().hasOpen("barbarian_assault_countdown"))
        tick(52)
        assertNotNull(team.wave)
    }

    @Test
    fun `A smaller team is only for testing`() {
        assertEquals(5, AssaultTeam.size)
        Settings.load(
            mapOf("barbarianAssault.teamSize" to "1").let {
                java.util.Properties().apply {
                    putAll(settings)
                    putAll(it)
                }
            },
        )
        assertEquals(1, AssaultTeam.size)
    }

    @Test
    fun `The dead don't stay in the arena`() {
        val players = start()
        val wave = players.wave
        val fighter = wave.spawnOf("fighter", players.attacker.tile.addY(6))
        wave.kill(fighter)
        players.wait(12)
        assertNull(NPCs.findOrNull(fighter.tile, fighter.id))
        assertFalse(fighter in wave.penance)
    }

    @Test
    fun `Disconnecting while dead doesn't leave anyone in the arena`() {
        val players = start()
        val attacker = players.attacker
        while (!attacker.dead) {
            attacker.directHit(1000)
        }
        tick()
        assertNull(attacker.penanceWave)
        Despawn.player(attacker)
        assertEquals(Tables.tile("barbarian_assault_rooms.room_1.outside"), attacker.tile)
    }

    @Test
    fun `Coming back to life lets go of the arena`() {
        val players = start()
        val attacker = players.attacker
        while (!attacker.dead) {
            attacker.directHit(1000)
        }
        tick(12)
        assertFalse(attacker.dead)
        assertFalse(attacker.contains("instance"))
        assertEquals(attacker.assaultTeam, players.defender.assaultTeam)
    }

    @Test
    fun `Hits still on their way are gone once the wave is over`() {
        val players = start()
        val wave = players.wave
        val ranger = wave.spawnOf("ranger", players.attacker.tile.addY(6))
        players.defender.levels.set(Skill.Constitution, 10)
        ranger.hit(players.defender, offensiveType = "range", delay = 120, damage = 100)
        while (!players.attacker.dead) {
            players.attacker.directHit(1000)
        }
        tick(8)
        assertFalse(players.defender.dead)
        assertEquals(players.defender.levels.getMax(Skill.Constitution), players.defender.levels.get(Skill.Constitution))
    }

    @Test
    fun `Eggs can't be grabbed from afar and cannons do nothing`() {
        val players = start()
        val wave = players.wave
        val egg = FloorItems.add(players.collector.tile.addY(3), wave.calls.getValue("collector"))
        runTest {
            assertNull(Items.takeable(players.collector, egg, telegrab = true))
        }
        assertEquals(0, wave.score("eggs_collected"))
        assertEquals(0, PenanceAttackers.damage(players.attacker, 300, "cannon", ""))
    }

    @Test
    fun `Supplies in the price checker don't leave the arena`() {
        val players = start()
        val attacker = players.attacker
        attacker.inventory.add("mithril_arrow", 50)
        attacker.inventory.add("rune_scimitar")
        attacker.open("price_checker")
        attacker.inventory.transaction {
            moveToLimit("mithril_arrow", 50, attacker.offer)
            moveToLimit("rune_scimitar", 1, attacker.offer)
        }
        assertFalse(attacker.inventory.contains("mithril_arrow"))
        Despawn.player(players.defender)
        assertEquals(listOf("rune_scimitar"), attacker.inventory.items.filter { it.isNotEmpty() }.map { it.id })
        assertTrue(attacker.offer.isEmpty())
    }

    @Test
    fun `Getting out of the arena any other way ends the wave`() {
        val players = start()
        val wave = players.wave
        val healer = players.healer
        healer.inventory.add("healing_vial")
        healer.tele(3200, 3200)
        tick(2)
        assertTrue(wave.over)
        assertNull(healer.penanceWave)
        assertNull(healer.assaultTeam)
        assertTrue(healer.inventory.isEmpty())
        assertEquals(Tile(3200, 3200), healer.tile)
        assertTrue(players.attacker.tile in Areas["barbarian_assault_room_1"])
    }

    @Test
    fun `The arena's runes are only for fighting with`() {
        val players = start()
        val attacker = players.attacker
        attacker.experience.set(Skill.Magic, 14_000_000.0)
        attacker.inventory.add("elemental_rune", 50)
        attacker.inventory.add("catalytic_rune", 50)
        for (spell in listOf("fire_blast", "wind_wave", "entangle")) {
            assertTrue(attacker.hasSpellItems(spell)) { spell }
        }
        for (spell in listOf("high_level_alchemy", "superheat_item", "enchant_level_5", "bones_to_bananas")) {
            assertFalse(attacker.hasSpellItems(spell)) { spell }
        }
    }

    @Test
    fun `Rings of life aren't used up`() {
        val players = start()
        val attacker = players.attacker
        attacker.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        attacker.levels.set(Skill.Constitution, 50)
        tick(2)
        assertEquals("ring_of_life", attacker.equipped(EquipSlot.Ring).id)
        assertEquals(players.wave.instance, Instances.owner(attacker.tile))
    }

    @Test
    fun `Players can be attacked by several Penance and fight any of them`() {
        val players = team()
        BarbarianAssault.start(players.first().assaultTeam!!)
        tick(3)
        val wave = players.wave
        val attacker = players.attacker
        val first = wave.spawnOf("fighter", attacker.tile.addX(1))
        val second = wave.spawnOf("fighter", attacker.tile.addX(-1))
        assertTrue(players.all { it.inMultiCombat })
        players.wait(15)
        assertTrue(players.any { it.underAttack })
        assertTrue(Target.attackable(first, attacker))
        assertTrue(Target.attackable(second, attacker))
        assertTrue(Target.attackable(attacker, first))
        assertTrue(Target.attackable(attacker, second))
        Despawn.player(players.defender)
        tick(2)
        assertFalse(attacker.inMultiCombat)
    }

    @Test
    fun `Fighters look for somebody every six seconds or turn on whoever attacks them`() {
        val players = start()
        val wave = players.wave
        val attacker = players.attacker
        val healer = players.healer
        for (player in players) {
            player.tele(wave.tile(Tile(31, 9)))
        }
        while (wave.ticks % 10 != 0) {
            tick()
        }
        val fighter = wave.spawnOf("fighter", wave.tile(Tile(30, 40)))
        attacker.tele(fighter.tile.addX(2))
        tick(5)
        assertFalse(fighter.attacking)
        tick(5)
        assertEquals(attacker, fighter.target)
        healer.tele(fighter.tile.addX(-1))
        fighter.directHit(healer, 0, "cannon")
        assertEquals(attacker, fighter.target)
        fighter.directHit(healer, 0, "slash")
        assertEquals(healer, fighter.target)
    }

    @Test
    fun `Eggs don't turn Penance on whoever fired them`() {
        val players = start(10)
        val wave = players.wave
        val penance = listOf("runner", "healer").map { wave.spawnOf(it, wave.tile(Tile(30, 30))) } + createNPC("penance_queen", wave.tile(Tile(27, 32)))
        tick()
        for (npc in penance) {
            npc.directHit(players.attacker, 35, "cannon")
            assertFalse(npc.mode is CombatMovement) { npc.id }
        }
    }

    @Test
    fun `Penance never wander about by themselves`() {
        val wave = start(10).wave
        for (kind in PenanceWave.KINDS) {
            assertEquals(EmptyMode, DefaultMode.get(wave.spawnOf(kind, wave.tile(Tile(30, 30))))) { kind }
        }
        assertEquals(EmptyMode, DefaultMode.get(createNPC("penance_queen", wave.tile(Tile(29, 30)))))
    }

    @Test
    fun `Only vials are filled at the spring`() {
        val players = start()
        val healer = players.healer
        healer.inventory.add("healing_vial")
        healer.inventory.add("rune_platebody")
        healer.tele(players.wave.tile(Tile(27, 22)))
        tick()
        val slot = healer.inventory.indexOf("healing_vial")
        healer.itemOnObject(players.wave.obj(27, 15, ObjectLayer.GROUND), slot)
        tick()
        healer.inventory.swap(slot, healer.inventory.indexOf("rune_platebody"))
        tick(10)
        assertTrue(healer.inventory.contains("rune_platebody"))
        assertEquals(1, healer.inventory.items.count { it.id.startsWith("healing_vial") })
    }

    @Test
    fun `Healing and leaving don't take away protection from poison`() {
        val players = start()
        val healer = players.healer
        val target = players.attacker
        target.antiPoison(5)
        target.levels.set(Skill.Constitution, 900)
        target.tele(healer.tile.addX(1))
        tick()
        healer.inventory.add("healing_vial_4")
        healer.interfaceOnPlayerItem(target, "healing_vial_4")
        tick(4)
        assertTrue(healer.inventory.contains("healing_vial_3"))
        assertTrue(target.antiPoison)
        Despawn.player(players.defender)
        tick()
        assertNull(target.penanceWave)
        assertTrue(target.antiPoison)
    }
}
