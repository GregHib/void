package content.minigame.bounty_hunter

import FakeRandom
import WorldTest
import containsMessage
import content.activity.event.random.startInPlaceEvent
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.combat.target
import content.entity.player.effect.skulled
import content.entity.player.kept.ItemsKeptOnDeath
import content.quest.instance
import content.skill.construction.HouseGrid.START_ROOM
import content.skill.construction.HouseHotspots.addHouseFurniture
import content.skill.construction.HouseRooms.addHouseRoom
import content.skill.prayer.praying
import dialogueOption
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verifyOrder
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import playerOption
import set
import skipDialogues
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.LoginRefusal
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BountyWorldTest : WorldTest() {

    private val varrock = Tile(3212, 3424)
    private val wilderness = Tile(3100, 3600)
    private val edgeville
        get() = Areas["edgeville_teleport"]

    @BeforeEach
    fun setup() {
        settings["world.bounty"] = "true"
        settings["world.bounty.keepItem"] = "false"
    }

    private fun fighter(tile: Tile, name: String, level: Int = 60): Player {
        val player = createPlayer(tile, name)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.levels.set(skill, level)
            player.experience.set(skill, Level.experience(skill, level))
        }
        return player
    }

    private fun kill(victim: Player, killer: Player) {
        victim.damageDealers[killer] = 100
        victim.levels.set(Skill.Constitution, 0)
        tick(8)
    }

    private fun loot(tile: Tile) = FloorItems.at(tile).map { it.id }

    private fun artefacts() = get<DropTables>().getValue("bounty_artefacts").drops.map { (it as ItemDrop).id }

    @Test
    fun `Normal worlds aren't changed`() {
        settings["world.bounty"] = "false"
        val player = fighter(varrock, "normal")
        assertNull(Spawn.login(player))
        assertEquals(varrock, player.tile)
        assertFalse(player.hasOpen("bounty_hunter_target"))
        Teleport.teleport(player, Tile(3222, 3218), "modern")
        tick(8)
        assertEquals(Tile(3222, 3218), player.tile)
        player.tele(wilderness)
        tick()
        assertFalse(player.skulled)
        assertFalse(player.softTimers.contains("bounty_minute"))
        player.tele(varrock)
        tick()
        player.inventory.add("rune_scimitar")
        assertEquals(1, ItemsKeptOnDeath.kept(player, ItemsKeptOnDeath.getAllOrdered(player)).size)
    }

    @Test
    fun `Low levels are refused and others start in Edgeville`() {
        assertEquals(LoginRefusal.COMBAT_LEVEL, Spawn.login(createPlayer(edgeville.random(), "low")))
        val player = fighter(edgeville.random(), "login")
        player.tile = varrock
        assertNull(Spawn.login(player))
        assertTrue(player.tile in edgeville)
    }

    @Test
    fun `Teleports and walking can't leave the bounty world`() {
        val player = fighter(edgeville.random(), "bounds")
        Teleport.teleport(player, varrock, "modern")
        tick(8)
        assertTrue(player.tile in edgeville)
        Teleport.teleport(player, Tile(3164, 3480), "tablet")
        tick(8)
        assertEquals(Tile(3164, 3480), player.tile)
        player.tele(varrock)
        tick(3)
        assertEquals(Tile(3087, 3518), player.tile)
    }

    @Test
    fun `Nothing is kept and respawn in Edgeville`() {
        val player = fighter(wilderness, "standard")
        assertTrue(player.skulled)
        player.inventory.add("rune_scimitar")
        val killer = fighter(wilderness.addX(1), "standard_killer")
        kill(player, killer)
        assertTrue(player.tile in edgeville)
        assertFalse(player.inventory.contains("rune_scimitar"))
        assertTrue("rune_scimitar" in loot(wilderness))
        assertEquals(1, killer["bounty_rogue_kills", 0])
    }

    @Test
    fun `Only the most valuable item is kept in a plus one world`() {
        settings["world.bounty.keepItem"] = "true"
        val player = fighter(edgeville.random(), "plus_one")
        player.inventory.add("rune_scimitar")
        player.inventory.add("bronze_dagger")
        val kept = ItemsKeptOnDeath.kept(player, ItemsKeptOnDeath.getAllOrdered(player))
        assertEquals(listOf("rune_scimitar"), kept.map { it.id })
        player.tele(wilderness)
        tick()
        val inWilderness = ItemsKeptOnDeath.kept(player, ItemsKeptOnDeath.getAllOrdered(player))
        assertEquals(listOf("rune_scimitar"), inWilderness.map { it.id })
    }

    @Test
    fun `Earning potential needs risk and time in the wilderness`() {
        val player = fighter(wilderness, "earner")
        player["earning_potential_minutes"] = 29
        tick(101)
        assertEquals(0, player.earningPotential)
        player.inventory.add("coins", 75_000)
        tick(101)
        assertEquals(25, player.earningPotential)
        assertEquals("EP: <col=ff3333>25%", player["earning_potential_text", ""])
        player.earningPotential = 90
        player["earning_potential_minutes"] = 29
        tick(100)
        assertEquals(100, player.earningPotential)
        player.tele(edgeville.random())
        tick()
        assertFalse(player.softTimers.contains("bounty_minute"))
    }

    @Test
    fun `Teleporting from a fight loses a fifth of earning potential`() {
        val player = fighter(wilderness, "runner")
        val attacker = fighter(wilderness.addX(1), "chaser")
        player.earningPotential = 100
        player.start("under_attack", 20)
        player.attacker = attacker
        Teleport.teleport(player, varrock, "modern")
        tick(8)
        assertEquals(80, player.earningPotential)
    }

    @Test
    fun `Eligible players become each others targets`() {
        val one = fighter(wilderness, "hunter_one")
        val two = fighter(wilderness.addY(30), "hunter_two")
        val high = fighter(wilderness, "hunter_high", level = 99)
        for (player in listOf(one, two, high)) {
            player["bounty_bullseye"] = 29
        }
        tick(101)
        assertTrue(one.hunts(two))
        assertTrue(two.hunts(one))
        assertEquals(30, one["bounty_bullseye", 0])
        assertFalse(high.contains("bounty_target"))
        tick(100)
        assertTrue(one.hunts(two))
        assertEquals(31, one["bounty_bullseye", 0])
    }

    @Test
    fun `Killing a target drops artefacts and resets the wait`() {
        val killer = fighter(wilderness, "target_killer")
        val victim = fighter(wilderness.addX(1), "target_victim")
        killer["bounty_target"] = victim.accountName
        victim["bounty_target"] = killer.accountName
        val tile = victim.tile
        kill(victim, killer)
        assertTrue(loot(tile).any { it in artefacts() })
        assertEquals(1, killer["bounty_target_kills", 0])
        assertFalse(killer.contains("bounty_target"))
        assertFalse(victim.contains("bounty_target"))
        assertEquals(0, killer["bounty_bullseye", 0])
    }

    @Test
    fun `Killing without risk or potential doesn't drop artefacts`() {
        val killer = fighter(wilderness, "rogue_killer")
        killer.earningPotential = 100
        val victim = fighter(wilderness.addX(1), "rogue_victim")
        val tile = victim.tile
        kill(victim, killer)
        // The coins are what their untradeable manual is worth
        assertEquals(listOf("bones", "coins"), loot(tile))
        assertEquals(100, killer.earningPotential)
    }

    @Test
    fun `Killing with risk uses up earning potential`() {
        val killer = fighter(wilderness, "risk_killer")
        killer.earningPotential = 100
        killer.inventory.add("coins", 75_000)
        val victim = fighter(wilderness.addX(1), "risk_victim")
        victim.inventory.add("coins", 75_000)
        val tile = victim.tile
        kill(victim, killer)
        assertTrue(loot(tile).any { it in artefacts() })
        assertEquals(75, killer.earningPotential)
    }

    @Test
    fun `Target is lost ten minutes after logging out`() {
        val player = fighter(wilderness, "waiting")
        player["bounty_target"] = "somebody_offline"
        player.start("bounty_target_away", 150)
        tick(101)
        assertTrue(player.contains("bounty_target"))
        tick(100)
        assertFalse(player.contains("bounty_target"))
        assertEquals(60, player["bounty_bullseye", 0])
    }

    @Test
    fun `Dying in a safe area doesn't stop the time spent there from counting`() {
        val player = fighter(Tile(3093, 3493), "victim")
        val hunter = fighter(wilderness, "hunter")
        hunter["bounty_target"] = player.accountName
        player["bounty_target"] = hunter.accountName
        player.levels.set(Skill.Constitution, 0)
        tick(8)
        assertFalse(player.dead)
        assertTrue(player.contains("bounty_target"))
        tick(1005)
        assertFalse(player.contains("bounty_target"))
        assertFalse(hunter.contains("bounty_target"))
    }

    @Test
    fun `Logging out makes the target wait`() {
        val one = fighter(wilderness, "leaver")
        val two = fighter(wilderness, "stayer")
        one["bounty_target"] = two.accountName
        two["bounty_target"] = one.accountName
        Despawn.player(one)
        assertTrue(two.contains("bounty_target_away"))
        assertTrue(two.hunts(one))
        Spawn.player(one)
        assertFalse(two.contains("bounty_target_away"))
        assertTrue(one.hunts(two))
    }

    @Test
    fun `Leaving the wilderness mid-fight isn't safe for ten seconds`() {
        val border = Tile(3087, 3530)
        val player = fighter(border, "fleeing")
        val attacker = fighter(border.addX(1), "pursuer")
        val other = fighter(border.addX(2), "bystander")
        player.start("under_attack", 50)
        player.attacker = attacker
        player.attackers = mutableListOf(attacker)
        player.tele(Tile(3087, 3518))
        tick()
        assertTrue(Target.attackable(attacker, player, message = false))
        assertFalse(Target.attackable(other, player, message = false))
        tick(18)
        assertFalse(Target.attackable(attacker, player, message = false))
    }

    @Test
    fun `Dying while fleeing drops items for the killer`() {
        val player = fighter(Tile(3087, 3530), "flee_victim")
        val attacker = fighter(Tile(3088, 3530), "flee_killer")
        player.inventory.add("rune_scimitar")
        player.start("under_attack", 50)
        player.attackers = mutableListOf(attacker)
        val edge = Tile(3087, 3518)
        player.tele(edge)
        tick(15)
        kill(player, attacker)
        val item = FloorItems.at(edge).first { it.id == "rune_scimitar" }
        assertEquals(attacker.name, item.owner)
        assertFalse(player["bounty_countdown_active", false])
        assertFalse(player.fleeing)
    }

    @Test
    fun `Fleeing players can fight back at any level`() {
        val player = fighter(Tile(3087, 3530), "flee_low")
        val attacker = fighter(Tile(3088, 3530), "flee_high", level = 63)
        player.start("under_attack", 50)
        player.attacker = attacker
        player.attackers = mutableListOf(attacker)
        player.tele(Tile(3087, 3518))
        tick()
        assertTrue(Target.attackable(player, attacker, message = false))
    }

    @Test
    fun `Fleeing from an interrupted fight isn't safe from the hunter`() {
        val player = fighter(Tile(3087, 3530), "flee_target")
        val rogue = fighter(Tile(3088, 3530), "flee_rogue")
        val hunter = fighter(Tile(3089, 3530), "flee_hunter")
        player["bounty_target"] = hunter.accountName
        hunter["bounty_target"] = player.accountName
        player.start("under_attack", 50)
        player.attackers = mutableListOf(rogue)
        hunter["target"] = player
        player.tele(Tile(3087, 3518))
        assertTrue(Target.attackable(hunter, player, message = false))
    }

    @Test
    fun `Teleporting home doesn't leave the player in their house`() {
        val player = fighter(edgeville.random(), "home_owner")
        player["house_location"] = "rimmington"
        player.addHouseRoom("garden", START_ROOM)
        player.addHouseFurniture(START_ROOM, "garden_centrepiece_space", "exit_portal")
        player.inventory.add("teleport_to_house")
        player.itemOption("Break", "teleport_to_house")
        tick(12)
        assertTrue(player.tile in edgeville)
        assertNull(player.instance())
        assertFalse(player.contains("house_owner"))
        assertFalse(player.hasOpen("house_loading"))
    }

    @Test
    fun `Places entered from the wilderness are in bounds`() {
        val player = fighter(wilderness, "explorer")
        for (tile in listOf(Tile(2885, 4372, 2), Tile(3115, 5528), Tile(2275, 4847, 3), Tile(1675, 5599), Tile(991, 4585), Tile(1135, 4589), Tile(1312, 4590), Tile(1238, 4524))) {
            player.tele(tile)
            tick(3)
            assertEquals(tile, player.tile)
        }
    }

    @Test
    fun `Failing to teleport doesn't lose earning potential`() {
        val player = fighter(wilderness, "runeless")
        val attacker = fighter(wilderness.addX(1), "runeless_attacker")
        player.earningPotential = 100
        player.start("under_attack", 20)
        player.attacker = attacker
        Teleport.teleport(player, "varrock_teleport", "modern", spell = "varrock_teleport")
        tick(8)
        assertEquals(wilderness, player.tile)
        assertEquals(100, player.earningPotential)
    }

    @Test
    fun `Arrow is pointed again when a target returns`() {
        val one = createPlayer(wilderness, "arrow_leaver")
        val two = createPlayer(wilderness, "arrow_stayer")
        one["bounty_target"] = two.accountName
        two["bounty_target"] = one.accountName
        one.tele(wilderness.addX(1))
        tick()
        assertEquals(one.index, two.viewport!!.hints[7])
        Despawn.player(one)
        assertEquals(0, two.viewport!!.hints[7])
        Spawn.player(one)
        assertEquals(one.index, two.viewport!!.hints[7])
    }

    @Test
    fun `Targets can interrupt single combat fights`() {
        val tile = Tile(2960, 3560)
        val player = fighter(tile, "interrupted")
        val rogue = fighter(tile.addX(1), "rogue")
        val hunter = fighter(tile.addX(2), "hunter")
        player.start("under_attack", 50)
        player.attacker = rogue
        assertFalse(Target.attackable(hunter, player, message = false))
        hunter["bounty_target"] = player.accountName
        player["bounty_target"] = hunter.accountName
        assertTrue(Target.attackable(hunter, player, message = false))
    }

    @Test
    fun `Targets who interrupt a fight take it over`() {
        val tile = Tile(2960, 3560)
        for ((index, rogue) in listOf(createNPC("greater_demon_4", tile.addY(1)), fighter(tile.addY(1), "first_attacker")).withIndex()) {
            val player = fighter(tile, "taken_over_$index")
            val hunter = fighter(tile.addX(1), "taking_over_$index")
            hunter["bounty_target"] = player.accountName
            player["bounty_target"] = hunter.accountName
            player.start("under_attack", 50)
            player.attacker = rogue
            player.attackers = mutableListOf(rogue)
            hunter.interactPlayer(player, "Attack")
            tickIf(10) { player.attacker == rogue }
            assertEquals(hunter, player.attacker)
            assertEquals(listOf(hunter), player.attackers.toList())
            assertTrue(player.attackedByPlayer)
            assertFalse(Target.attackable(rogue, player, message = false))
        }
    }

    @Test
    fun `Target panel follows the player in and out of the wilderness`() {
        val player = fighter(edgeville.random(), "panel")
        assertTrue(player.hasOpen("bounty_hunter_target"))
        player.tele(wilderness)
        tick()
        assertTrue(player.hasOpen("wilderness_skull"))
        assertFalse(player.hasOpen("bounty_hunter_target"))
        player.tele(edgeville.random())
        tick()
        assertTrue(player.hasOpen("bounty_hunter_target"))
    }

    @Test
    fun `Sell artefacts to Mandrith`() {
        val player = fighter(Tile(3087, 3500), "seller")
        val mandrith = createNPC("mandrith", Tile(3088, 3500))
        player.inventory.add("broken_statue_headdress")
        player.inventory.add("ancient_statuette")
        player.inventory.add("seren_statuette_noted")
        player.npcOption(mandrith, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()
        player.skipDialogues()
        assertEquals(5_005_000, player.inventory.count("coins"))
        assertFalse(player.inventory.contains("ancient_statuette"))
        assertTrue(player.inventory.contains("seren_statuette_noted"))
    }

    @Test
    fun `Dying while pursuing drops items for the killer`() {
        val player = fighter(Tile(3087, 3530), "turned")
        val pursuer = fighter(Tile(3088, 3530), "chased_too_far")
        pursuer.inventory.add("rune_scimitar")
        player.start("under_attack", 50)
        player.attackers = mutableListOf(pursuer)
        val edge = Tile(3087, 3518)
        player.tele(edge)
        pursuer.tele(edge)
        tick()
        kill(pursuer, player)
        val item = FloorItems.at(edge).first { it.id == "rune_scimitar" }
        assertEquals(player.name, item.owner)
        assertEquals(1, player["bounty_rogue_kills", 0])
    }

    @Test
    fun `Unstackable supplies are dropped one at a time`() {
        val killer = fighter(wilderness, "supplied_killer")
        killer.earningPotential = 100
        killer.inventory.add("coins", 75_000)
        val victim = fighter(wilderness.addX(1), "supplied_victim")
        victim.inventory.add("coins", 75_000)
        val tile = victim.tile
        kill(victim, killer)
        assertEquals(listOf(1, 1, 1), FloorItems.at(tile).filter { it.id == "lobster" }.map { it.amount })
    }

    @Test
    fun `Killing without potential doesn't drop supplies`() {
        val killer = fighter(wilderness, "farming_killer")
        killer.inventory.add("coins", 75_000)
        val victim = fighter(wilderness.addX(1), "farming_victim")
        victim.inventory.add("coins", 75_000)
        val tile = victim.tile
        kill(victim, killer)
        assertFalse("lobster" in loot(tile))
    }

    @Test
    fun `Brawling gloves drop fully charged`() {
        setRandom(object : FakeRandom() {
            // First item after the armour and weapons
            override fun nextInt(from: Int, until: Int) = if (until == 1000) 19 else from
        })
        val killer = fighter(wilderness, "glove_killer")
        killer.earningPotential = 100
        killer.inventory.add("coins", 75_000)
        val victim = fighter(wilderness.addX(1), "glove_victim")
        victim.inventory.add("coins", 75_000)
        val tile = victim.tile
        kill(victim, killer)
        assertEquals(3188, FloorItems.at(tile).first { it.id == "brawling_gloves_melee" }.charges)
        for (drop in get<DropTables>().getValue("bounty_brawling_gloves").drops) {
            val gloves = (drop as ItemDrop).toItem()
            assertEquals(gloves.def["charges", 0], gloves.charges(), gloves.id)
        }
    }

    @Test
    fun `Nothing builds up where the wilderness has no level`() {
        for ((index, tile) in listOf(Tile(3087, 3524), Tile(2995, 10350)).withIndex()) {
            val player = fighter(tile, "border_$index")
            player.inventory.add("coins", 75_000)
            player["earning_potential_minutes"] = 29
            player["bounty_bullseye"] = 29
            tick(101)
            assertTrue(player.softTimers.contains("bounty_minute"))
            assertEquals(0, player.earningPotential)
            assertEquals(29, player["bounty_bullseye", 0])
        }
    }

    @Test
    fun `Kills count for players who logged back in`() {
        val before = fighter(wilderness, "relogged")
        Players.remove(before)
        val killer = fighter(wilderness, "relogged")
        val victim = fighter(wilderness.addX(1), "relogged_victim")
        killer["bounty_target"] = victim.accountName
        victim["bounty_target"] = killer.accountName
        kill(victim, before)
        assertEquals(1, killer["bounty_target_kills", 0])
        assertFalse(killer.contains("bounty_target"))
        assertFalse(victim.contains("bounty_target"))
    }

    @Test
    fun `Portals and the Mage of Zamorak don't lead out of a bounty world`() {
        val player = fighter(wilderness, "escapee")
        for (type in listOf("safe", "dangerous")) {
            player["warning_clan_wars_ffa_$type"] = 1
            val portal = createObject("clan_wars_portal_ffa_$type", wilderness.addY(1))
            player.objectOption(portal, "Enter")
            tick(3)
            assertEquals(wilderness, player.tile)
        }
        val mage = createNPC("mage_of_zamorak_wilderness_teleport", wilderness.addX(1))
        player.npcOption(mage, "Teleport")
        tick(8)
        assertEquals(wilderness, player.tile)
    }

    @Test
    fun `Target panel returns after the screen fades`() {
        val player = fighter(edgeville.random(), "faded")
        player.open("fade_out")
        assertFalse(player.hasOpen("bounty_hunter_target"))
        player.close("fade_out")
        assertTrue(player.hasOpen("bounty_hunter_target"))
        player.open("fade_out")
        player.open("fade_in")
        tick(4)
        assertTrue(player.hasOpen("bounty_hunter_target"))
    }

    @Test
    fun `Attack option stays until a fight left behind is over`() {
        val player = fighter(Tile(3087, 3530), "option_fleer")
        val pursuer = fighter(Tile(3088, 3530), "option_pursuer")
        val other = fighter(Tile(3089, 3530), "option_bystander")
        player.start("under_attack", 50)
        player.attackers = mutableListOf(pursuer)
        for (fighter in listOf(player, pursuer, other)) {
            fighter.tele(Tile(3087, 3518))
        }
        tick()
        assertEquals(1, player.options.indexOf("Attack"))
        assertEquals(1, pursuer.options.indexOf("Attack"))
        assertEquals(-1, other.options.indexOf("Attack"))
        tick(18)
        assertEquals(-1, player.options.indexOf("Attack"))
        assertEquals(-1, pursuer.options.indexOf("Attack"))
        player.tele(wilderness)
        tick()
        assertEquals(1, player.options.indexOf("Attack"))
    }

    @Test
    fun `Pursuers waiting outside can attack someone who flees to them`() {
        val player = fighter(Tile(3087, 3530), "late_fleer")
        val pursuer = fighter(Tile(3087, 3518), "waiting_pursuer")
        player.start("under_attack", 50)
        player.attackers = mutableListOf(pursuer)
        assertEquals(-1, pursuer.options.indexOf("Attack"))
        player.tele(Tile(3087, 3517))
        tick()
        assertEquals(1, pursuer.options.indexOf("Attack"))
        pursuer.playerOption(player, "Attack")
        tick(2)
        assertEquals(player, pursuer.target)
    }

    @Test
    fun `Manual can be read`() {
        val player = fighter(edgeville.random(), "reader")
        player.itemOption("Read", "wilderness_manual_bounty_worlds")
        tick()
        assertTrue(player.hasOpen("book_long"))
    }

    @Test
    fun `Supplies are never empty on either type of world`() {
        val player = fighter(edgeville.random(), "supplied")
        val table = get<DropTables>().getValue("bounty_supplies")
        for (members in listOf(true, false)) {
            Settings.load(mapOf("world.members" to members.toString()))
            for (roll in 0 until table.roll) {
                val drops = mutableListOf<ItemDrop>()
                table.collect(drops, player, roll)
                assertEquals(1, drops.size, "members=$members roll=$roll")
                assertTrue(members || !drops.first().toItem().def.members, drops.first().id)
            }
        }
    }

    @Test
    fun `Only random events held elsewhere can leave the bounty world`() {
        val player = fighter(edgeville.random(), "event")
        player["random_event"] = "drill_demon"
        player.tele(varrock)
        tick(3)
        assertEquals(varrock, player.tile)
        player.tele(edgeville.random())
        tick()
        player["random_event"] = "certer"
        player.startInPlaceEvent("giles", emptyList())
        player.tele(varrock)
        tick(3)
        assertEquals(Tile(3087, 3518), player.tile)
    }

    @Test
    fun `Target's name returns with them`() {
        val stayer = fighter(edgeville.random(), "name_stayer")
        val leaver = fighter(edgeville.random(), "name_leaver")
        stayer["bounty_target"] = leaver.accountName
        leaver["bounty_target"] = stayer.accountName
        val client: Client = mockk(relaxed = true)
        stayer.client = client
        val component = InterfaceDefinitions.getComponent("bounty_hunter_target", "name")!!.id
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            leaver["logged_out"] = true
            Despawn.player(leaver)
            leaver.clear("logged_out")
            Spawn.player(leaver)
            verifyOrder {
                client.interfaceText(component, "(Is Away)")
                client.interfaceText(component, leaver.name)
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Mandrith won't buy artefacts for more coins than can be carried`() {
        val player = fighter(Tile(3087, 3500), "rich_seller")
        val mandrith = createNPC("mandrith", Tile(3088, 3500))
        player.inventory.add("coins", Int.MAX_VALUE)
        player.inventory.add("ancient_statuette")
        player.npcOption(mandrith, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()
        player.skipDialogues()
        assertTrue(player.inventory.contains("ancient_statuette"))
        assertFalse(player.containsMessage("space"))
        assertFalse(player.containsMessage("room"))
    }

    @Test
    fun `Borrowed items can't be brought in`() {
        val player = fighter(edgeville.random(), "borrower")
        player["borrowed_item"] = "rune_scimitar_lent"
        player.start("borrow_timeout", 1000, epochSeconds())
        assertNull(Spawn.login(player))
        player.inventory.add("rune_scimitar_lent")
        assertEquals(LoginRefusal.LENT_ITEMS, Spawn.login(player))
        player.start("borrow_timeout", -1, epochSeconds())
        assertNull(Spawn.login(player))
    }

    @Test
    fun `Potential used up depends on how much the victim risked`() {
        val killer = fighter(wilderness, "potential_killer")
        killer.inventory.add("coins", 75_000)
        for ((index, risk) in listOf(75_000 to 75, 150_000 to 50, 10_000_000 to 20).withIndex()) {
            killer.earningPotential = 100
            val victim = fighter(wilderness.addX(1), "potential_victim_$index")
            victim.inventory.add("coins", risk.first)
            kill(victim, killer)
            assertEquals(risk.second, killer.earningPotential)
        }
    }

    @Test
    fun `Spending ten minutes in safe areas loses the target`() {
        val player = fighter(wilderness, "hiding")
        val target = fighter(wilderness, "hidden_from")
        for ((one, two) in listOf(player to target, target to player)) {
            one["bounty_target"] = two.accountName
            one["bounty_bullseye"] = 45
        }
        player.tele(edgeville.random())
        tick(500)
        player.tele(wilderness)
        tick(200)
        assertTrue(player.hunts(target))
        player.tele(edgeville.random())
        tick(480)
        assertTrue(player.hunts(target))
        tick(40)
        assertFalse(player.contains("bounty_target"))
        assertEquals(0, player["bounty_bullseye", 0])
        assertFalse(target.contains("bounty_target"))
        assertEquals(60, target["bounty_bullseye", 0])
    }

    @Test
    fun `Logging out again doesn't reset how long the target waits`() {
        val leaver = fighter(wilderness, "repeat_leaver")
        val stayer = fighter(wilderness, "patient")
        leaver["bounty_target"] = stayer.accountName
        stayer["bounty_target"] = leaver.accountName
        Despawn.player(leaver)
        tick(300)
        Spawn.player(leaver)
        tick(5)
        Despawn.player(leaver)
        assertEquals(700, stayer.remaining("bounty_target_away"))
    }

    @Test
    fun `Free worlds only drop equipment free players can use`() {
        val player = fighter(edgeville.random(), "free_equipment")
        val table = get<DropTables>().getValue("bounty_equipment")
        Settings.load(mapOf("world.members" to "false"))
        val drops = mutableListOf<ItemDrop>()
        for (roll in 0 until table.roll) {
            table.collect(drops, player, roll)
        }
        assertTrue(drops.any { it.id == "corrupt_dragon_battleaxe" })
        assertEquals(emptyList(), drops.map { it.toItem() }.filter { it.def.members }.map { it.id }.distinct())
    }

    @Test
    fun `Everyone stays skulled`() {
        settings["world.bounty.keepItem"] = "true"
        val player = fighter(edgeville.random(), "marked")
        assertTrue(player.skulled)
        tick(1100)
        assertTrue(player.skulled)
        player.tele(wilderness)
        tick()
        kill(player, fighter(wilderness, "marked_killer"))
        assertTrue(player.skulled)
    }

    @Test
    fun `Protect item can't be used`() {
        val player = fighter(edgeville.random(), "protected")
        player.levels.set(Skill.Prayer, 99)
        player.experience.set(Skill.Prayer, Level.experience(Skill.Prayer, 99))
        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = 10)
        tick()
        assertFalse(player.praying("protect_item"))
        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = 13)
        tick()
        assertTrue(player.praying("steel_skin"))
    }

    @Test
    fun `Targets can be attacked at any level`() {
        val player = fighter(wilderness, "hunting_low")
        val target = fighter(wilderness.addX(1), "hunted_high", level = 99)
        assertFalse(Target.attackable(player, target, message = false))
        player["bounty_target"] = target.accountName
        target["bounty_target"] = player.accountName
        assertTrue(Target.attackable(player, target, message = false))
        target.tele(edgeville.random())
        tick()
        assertFalse(Target.attackable(player, target, message = false))
    }

    @Test
    fun `Noted items don't count as risked`() {
        val player = fighter(edgeville.random(), "noted")
        player.inventory.add("rune_platebody_noted", 100)
        assertFalse(player.risksEnough())
        player.inventory.add("rune_platebody", 5)
        assertTrue(player.risksEnough())
    }

    @Test
    fun `Valuables can't be dropped while fighting`() {
        val player = fighter(wilderness, "dropper")
        val attacker = fighter(wilderness.addX(1), "dropper_attacker")
        player.inventory.add("rune_scimitar")
        player.inventory.add("bronze_dagger")
        player.start("under_attack", 10)
        player.attacker = attacker
        player.itemOption("Drop", "rune_scimitar")
        player.itemOption("Drop", "bronze_dagger")
        assertTrue(player.inventory.contains("rune_scimitar"))
        assertFalse(player.inventory.contains("bronze_dagger"))
        tick(11)
        player.itemOption("Drop", "rune_scimitar")
        assertFalse(player.inventory.contains("rune_scimitar"))
    }

    @Test
    fun `Brawling gloves boost experience until they run out`() {
        val player = fighter(edgeville.random(), "brawler")
        player.equipment.set(EquipSlot.Hands.index, "brawling_gloves_wc", 3)
        fun gained(skill: Skill): Double {
            val before = player.experience.get(skill)
            player.exp(skill, 100.0)
            return player.experience.get(skill) - before
        }
        assertEquals(150.0, gained(Skill.Woodcutting))
        assertEquals(100.0, gained(Skill.Mining))
        assertEquals(2, player.equipment[EquipSlot.Hands.index].charges())
        player.tele(wilderness)
        tick()
        assertEquals(400.0, gained(Skill.Woodcutting))
        settings["world.bounty"] = "false"
        tick()
        assertEquals(100.0, gained(Skill.Woodcutting))
        settings["world.bounty"] = "true"
        assertEquals(400.0, gained(Skill.Woodcutting))
        assertTrue(player.equipment[EquipSlot.Hands.index].isEmpty())
    }

    @Test
    fun `Dying with enough at risk adds to earning potential`() {
        val player = fighter(wilderness, "compensated")
        val killer = fighter(wilderness.addX(1), "compensated_killer")
        kill(player, killer)
        assertEquals(0, player.earningPotential)
        repeat(2) {
            player.tele(wilderness)
            tick()
            player.inventory.add("coins", 75_000)
            kill(player, killer)
            assertEquals(25, player.earningPotential)
        }
    }

    @Test
    fun `Levers lead to the deserted keep and back to Edgeville`() {
        val player = fighter(Tile(3153, 3924), "lever_puller")
        val lever = GameObjects.find(Tile(3153, 3923), "lever_deserted_keep")
        player.objectOption(lever, "Pull")
        tick(10)
        assertTrue(player.tile in Areas["edgeville_teleport"], player.tile.toString())
        player["wilderness_lever_warning"] = false
        player.tele(Tile(3090, 3475))
        tick()
        player.objectOption(GameObjects.find(Tile(3090, 3474), "lever_ardougne_edgeville"), "Pull")
        tick(10)
        assertEquals(Tile(3154, 3924), player.tile)
        settings["world.bounty"] = "false"
        player.objectOption(lever, "Pull")
        tick(10)
        assertEquals(Tile(2562, 3311), player.tile)
    }

    @Test
    fun `The target panels are next to the minimap in resizable mode`() {
        for (id in listOf("bounty_hunter_target", "wilderness_skull")) {
            val definition = InterfaceDefinitions.get(id)
            assertEquals(InterfaceDefinition.pack(746, 6), definition.parent(resizable = true))
            assertEquals(InterfaceDefinition.pack(548, 7), definition.parent(resizable = false))
        }
    }

    @Test
    fun `Fights in multi combat count for dropping and teleporting`() {
        val player = fighter(Tile(3040, 3650), "multi_victim")
        val attacker = fighter(Tile(3041, 3650), "multi_attacker")
        player.earningPotential = 100
        player.inventory.add("rune_platebody")
        attacker.playerOption(player, "Attack")
        tick(3)
        assertTrue(player.contains("in_multi_combat"))
        player.itemOption("Drop", "rune_platebody")
        assertTrue(player.inventory.contains("rune_platebody"))
        Teleport.teleport(player, varrock, "modern")
        tick(8)
        assertEquals(80, player.earningPotential)
    }
}
