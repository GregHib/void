package content.minigame.bounty_hunter

import WorldTest
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.player.effect.skulled
import content.entity.player.kept.ItemsKeptOnDeath
import content.quest.instance
import content.skill.construction.HouseGrid.START_ROOM
import content.skill.construction.HouseHotspots.addHouseFurniture
import content.skill.construction.HouseRooms.addHouseRoom
import dialogueOption
import itemOption
import npcOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.LoginRefusal
import world.gregs.voidps.type.Tile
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
        assertEquals("EP: 25%", player["earning_potential_text", ""])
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
        assertEquals(0, one["bounty_bullseye", 0])
        assertFalse(high.contains("bounty_target"))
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
        assertEquals(50, killer.earningPotential)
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
}
