package content.quest.free.unstable_foundations

import WorldTest
import content.area.misthalin.tutorial_island.inTutorial
import content.entity.combat.damageDealers
import content.quest.instance
import content.quest.instanceOffset
import content.quest.quest
import content.quest.questStage
import dialogueOption
import floorItemOption
import interfaceOption
import itemOnItem
import itemOnNpc
import itemOnObject
import itemOption
import kotlinx.coroutines.test.runTest
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.network.client.instruction.CameraMoved
import world.gregs.voidps.network.client.instruction.FinishRegionLoad
import world.gregs.voidps.network.login.protocol.encode.arrowHint
import world.gregs.voidps.network.login.protocol.encode.interfaceItem
import world.gregs.voidps.network.login.protocol.encode.playSpeech
import world.gregs.voidps.network.login.protocol.encode.sendScript
import world.gregs.voidps.network.login.protocol.encode.stopSpeech
import world.gregs.voidps.type.Tile

class UnstableFoundationsTest : WorldTest() {
    private val quest = UnstableFoundations.QUEST

    @Test
    fun `Tutorial modes route only new accounts`() {
        val accounts = get<AccountManager>()
        settings.setProperty("world.start.tutorial", "true")
        settings.setProperty("world.start.tutorial.mode", "unstable_foundations")
        val first = accounts.create("new_cellar", "")
        assertTrue(first.inUnstableFoundations)
        assertFalse(first.inTutorial)
        assertEquals(UnstableFoundations.START, first.tile)
        assertEquals("design", first.quest(quest))
        settings.setProperty("world.start.tutorial.mode", "island")
        val island = accounts.create("new_island", "")
        assertFalse(island.inUnstableFoundations)
        assertTrue(island.inTutorial)
        settings.setProperty("world.start.tutorial", "false")
        val mainland = accounts.create("new_mainland", "")
        assertFalse(mainland.inTutorial)
        assertFalse(mainland.inUnstableFoundations)
        assertEquals(1000, mainland.questStage(quest))
        assertTrue(first.inUnstableFoundations)
        val old = createPlayer(Tile(3222, 3218), "old")
        assertFalse(old.inUnstableFoundations)
        assertEquals(Tile(3222, 3218), old.tile)
    }

    @Test
    fun `Active tutorial spawn and task tab preserve quest phase and native pinned task`() {
        for ((stage, task) in listOf("camera" to 3522, "supplies" to 3511, "ladder" to 3519)) {
            val player = tutorial(stage, "relogin_$stage")
            assertTrue(player.inUnstableFoundations)
            assertEquals(stage, player.quest(quest))
            assertEquals("unstable_foundations", player.get("task_area", ""))
            assertEquals(task, player.get("task_pinned", -1))
            player.open("task_system")
            tick()
            assertEquals(stage, player.quest(quest))
            assertEquals(task, player.get("task_pinned", -1))
            assertEquals(task, player.get("task_slot_1", -1))
            assertEquals(1, player.get("task_slot_selected", -1))
        }
    }

    @Test
    fun `Cellar is private and uses the stock quest terrain`() {
        val first = tutorial("camera", "first")
        val second = tutorial("camera", "second")
        assertNotNull(first.instance())
        assertNotNull(second.instance())
        assertNotEquals(first.instance(), second.instance())
        assertEquals(UnstableFoundations.START, first.tile.minus(first.instanceOffset()))
        assertNotNull(GameObjects.findOrNull(first.at(3683, 4941), "unstable_bag"))
        assertNotNull(NPCs.findOrNull(first.tile.regionLevel, "unstable_sir_vant_door"))
        assertFalse(UnstableFoundations.unlockedTab(first, "inventory"))
        get<InstructionHandlers>().handle(first, CameraMoved(100, 200))
        assertEquals("meet", first.quest(quest))
        assertEquals("camera", second.quest(quest))
    }

    @Test
    fun `Sir Vant starts the scene and exposes the squire equipment`() {
        val player = tutorial("meet")
        val vant = NPCs.findOrNull(player.tile.regionLevel, "unstable_sir_vant_door")!!
        val dragon = NPCs.findOrNull(player.tile.regionLevel, "unstable_dragon")!!
        val squire = NPCs.findOrNull(player.tile.regionLevel, "unstable_squire")!!
        val dragonTile = dragon.tile
        assertEquals(world.gregs.voidps.engine.entity.character.mode.EmptyMode, world.gregs.voidps.engine.entity.character.mode.DefaultMode.get(dragon))
        // Reproduce the dragon looking in precisely the wrong direction before the dialogue.
        dragon.face(world.gregs.voidps.type.Direction.NORTH)
        player.npcOption(vant, "Talk-to")
        tick(10)
        vant.watch(player)
        player.skipDialogues()
        assertEquals("dragon", player.quest(quest))
        assertFalse(vant.watching(player))
        assertEquals(world.gregs.voidps.type.Direction.NORTH, vant.direction)
        assertTrue(dragon.watching(squire), "The dragon must track the squire before launching its breath.")
        tick(2)
        assertTrue(dragon.watching(squire), "The dragon must still face the squire when the projectile launches.")
        assertEquals(dragonTile, dragon.tile)
        // A stale watch or incorrect heading must not redirect the sword swing toward the squire.
        vant.watch(player)
        // Observe the impact while the cutscene is active; queued ticks may begin on the next engine update.
        tickIf(12) { player.quest(quest) == "dragon" && vant.watching(player) }
        assertEquals("dragon", player.quest(quest))
        assertFalse(vant.watching(player))
        assertEquals(world.gregs.voidps.type.Direction.NORTH, vant.direction, "Sir Vant must face north at the breath impact.")
        tickIf { player.quest(quest) == "dragon" }
        assertFalse(dragon.watching(squire))
        assertEquals("assist", player.quest(quest))
        assertEquals("sir_vant_falador_2", vant.transformId)
        tick()
        assertNull(NPCs.findOrNull(player.tile.regionLevel, "unstable_squire"))
        val goblin = NPCs.findOrNull(player.tile.regionLevel, "goblin_level_2_23")!!
        assertEquals(player.at(3682, 4941), goblin.tile)
        assertEquals(player.at(3683, 4941).x, goblin.visuals.face.targetX)
        assertEquals(player.at(3683, 4941).y, goblin.visuals.face.targetY)
        assertTrue(goblin.get("unstable_goblin_rummaging", false))
        player.npcOption(vant, "Talk-to")
        tick(10)
        player.skipDialogues()
        tick(5)
        assertEquals("gear", player.quest(quest))
        assertTrue(FloorItems.at(player.at(3681, 4943)).any { it.id == "bronze_sword" })
        for (id in listOf("bronze_sword", "bronze_sq_shield", "bronze_platebody")) player.inventory.add(id)
        assertEquals("equip", player.quest(quest))
        assertEquals("WornEquipment", player["tab_flash", "None"])
        player.itemOption("Equip", "bronze_sword")
        player.itemOption("Equip", "bronze_sq_shield")
        player.itemOption("Equip", "bronze_platebody")
        tick(3)
        assertEquals("fight", player.quest(quest))
    }

    @Test
    fun `Borrowed tutorial kit and staged supplies cannot leave the cellar`() {
        val player = tutorial("sabotage")
        player.inventory.add("cloth_unstable_foundations")
        player.inventory.add("sir_vants_oil_can")
        player.inventory.add("tinderbox", 2)
        player.itemOnItem("sir_vants_oil_can", "cloth_unstable_foundations")
        tick(3)
        assertTrue(player.inventory.contains("oily_cloth"))
        player.itemOption("Rip", "oily_cloth")
        tick(3)
        assertEquals(2, player.inventory.count("oily_rag"))
        val left = GameObjects.find(player.at(3672, 4959), "unstable_pillar_left")
        val right = GameObjects.find(player.at(3672, 4967), "unstable_pillar_right")
        player.tele(left.tile.addX(1))
        player.itemOnObject(left, player.inventory.indexOf("oily_rag"))
        tick(5)
        assertEquals(1, player["unstable_foundations_pillar_left", 0])
        player.tele(right.tile.addX(1))
        player.itemOnObject(right, player.inventory.indexOf("oily_rag"))
        tick(5)
        assertEquals(1, player["unstable_foundations_pillar_right", 0])
        assertEquals("fuses", player.quest(quest))
    }

    @Test
    fun `Both chosen skills advance through the native exit`() {
        for (wood in listOf(false, true)) {
            val player = tutorial("blockage", if (wood) "wood" else "mine") {
                it["unstable_foundations_route"] = if (wood) 2 else 0
            }
            val skill = if (wood) Skill.Woodcutting else Skill.Mining
            fun observeSwing() {
                val frames = mutableListOf<Int>()
                repeat(8) {
                    tick()
                    frames.add(player.visuals.animation.force)
                }
                assertTrue(frames.contains(if (wood) 879 else 625), "Both practice and blockage must use native animation: $frames, phase=${player.quest(quest)}, wood=$wood, xp=${player.experience.get(skill)}.")
            }
            player.inventory.add(if (wood) "bronze_hatchet" else "bronze_pickaxe")
            val blockage = GameObjects.find(player.at(3662, if (wood) 4966 else 4963), if (wood) "unstable_blockage_roots" else "unstable_blockage_rock")
            player.tele(blockage.tile.addX(1))
            player.objectOption(blockage, if (wood) "Chop" else "Mine")
            observeSwing()
            assertEquals("practice", player.quest(quest))
            val resource = if (wood) GameObjects.find(player.at(3677, 4973), "unstable_root_1") else GameObjects.find(player.at(3665, 4966), "unstable_rock_1")
            player.tele(resource.tile.addX(1))
            repeat(2) {
                player.objectOption(resource, if (wood) "Chop" else "Mine")
                observeSwing()
            }
            assertEquals(2, player.levels.getMax(skill))
            assertEquals("clear_exit", player.quest(quest))
            player.tele(blockage.tile.addX(1))
            player.objectOption(blockage, if (wood) "Chop" else "Mine")
            observeSwing()
            assertEquals("passage", player.quest(quest))
            val opening = GameObjects.find(blockage.tile, if (wood) "unstable_blockage_roots_open" else "unstable_blockage_rock_open")
            player.objectOption(opening, "Climb-through")
            tick(5)
            assertEquals("advisor", player.quest(quest))
            // The advisor and ladder are tested again from the restored end-game checkpoint.
        }
    }

    @Test
    fun `Completion awards exactly one quest point and releases the client gate`() {
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            for (wood in listOf(false, true)) {
                val player = tutorial("ladder", "finish_$wood") { it["unstable_foundations_route"] = if (wood) 3 else 1 }
                val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
                player.client = client
                val points = player["quest_points", 0]
                val ladder = GameObjects.find(player.at(3654, 4973), "unstable_ladder")
                player.tele(ladder.tile.addX(1))
                get<InstructionHandlers>().handle(player, FinishRegionLoad)
                tick()
                player.objectOption(ladder, "Climb")
                tick(5)
                assertFalse(player.inUnstableFoundations)
                assertEquals(1000, player.questStage(quest))
                assertEquals(points + 1, player["quest_points", 0])
                assertEquals(4, player.levels.getMax(if (wood) Skill.Woodcutting else Skill.Mining))
                assertEquals(UnstableFoundations.EXIT, player.tile)
                assertNull(player.instance())
                io.mockk.verify(exactly = 1) { client.interfaceItem((277 shl 16) or 5, if (wood) 1351 else 1265, 1) }
            }
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Restoring a collapsed scene creates the correct private phase`() {
        val player = tutorial("collapse")
        assertEquals("return_kit", player.quest(quest))
        assertEquals(5, player["unstable_foundations_pillar_left", 0])
        assertEquals(5, player["unstable_foundations_pillar_right", 0])
        assertNotNull(NPCs.findOrNull(player.tile.regionLevel, "unstable_roddeck"))
        val originalRegion = player.instance()
        runTest { get<AccountManager>().logout(player, false) }
        tick(3)
        val again = tutorial("return_kit", "relogged")
        assertNotEquals(originalRegion, again.instance())
        assertEquals("return_kit", again.quest(quest))
    }

    @Test
    fun `Tutorial progresses from Sir Vant through both pillar fires and escape`() {
        val player = tutorial("meet")
        val vant = NPCs.findOrNull(player.tile.regionLevel, "unstable_sir_vant_door")!!
        player.npcOption(vant, "Talk-to")
        tick(6)
        player.skipDialogues()
        tick(12)
        assertEquals("assist", player.quest(quest))
        assertEquals("sir_vant_falador_2", vant.transformId)
        tick()
        assertNull(NPCs.findOrNull(player.tile.regionLevel, "unstable_squire"))
        player.npcOption(vant, "Talk-to")
        tick(10)
        player.skipDialogues()
        tick(5)
        assertEquals("gear", player.quest(quest))
        val gear = listOf("bronze_sword", "bronze_sq_shield", "bronze_platebody")
        gear.forEach { player.inventory.add(it) }
        gear.forEach {
            player.inventory.remove(it)
            player.equipment.add(it)
        }
        assertEquals("fight", player.quest(quest))
        val goblin = NPCs.findOrNull(player.tile.regionLevel, "goblin_level_2_23")!!
        goblin.damageDealers[player] = 50
        goblin.levels.set(Skill.Constitution, 0)
        tick(12)
        assertEquals("plan", player.quest(quest))
        player.npcOption(vant, "Talk-to")
        tick(10)
        player.skipDialogues()
        tick(5)
        assertEquals("journal", player.quest(quest))
        player.interfaceOption(player.interfaces.gameFrame, "quest_journals", "Quest Journals")
        tick()
        assertEquals("journal_list", player.quest(quest))
        // Stock 634 client CS2 2160 creates row 147 from enum 2252 / struct 510.
        player.interfaceOption("quest_journals", "journals", "View", slot = 147)
        tick()
        assertEquals("map", player.quest(quest))
        assertTrue(player.interfaces.contains("quest_scroll"))
        player.close("quest_scroll")
        player.interfaceOption(player.interfaces.gameFrame, "world_map", optionIndex = 0)
        tick()
        assertEquals("compass", player.quest(quest))
        player.interfaceOption("world_map", "close", optionIndex = 0)
        tick()
        assertFalse(player.interfaces.contains("world_map"))
        get<InstructionHandlers>().handle(player, CameraMoved(300, 0))
        assertEquals("wall", player.quest(quest))
        player.open(player.interfaces.gameFrame)
        val bag = GameObjects.find(player.at(3683, 4941), "unstable_bag")
        player.tele(bag.tile.addX(-1))
        player.objectOption(bag, "Search")
        tick(5)
        assertTrue(player.inventory.contains("drugged_meat"))
        assertFalse(player.inventory.contains("plank_unstable_foundations"), "Only the floor supplies the plank.")
        val plank = FloorItems.first(player.at(3683, 4943), "plank_unstable_foundations")
        player.tele(plank.tile)
        player.floorItemOption(plank, "Take")
        tick(5)
        assertEquals(1, player.inventory.count("plank_unstable_foundations"))
        player.tele(bag.tile.addX(-1))
        player.objectOption(bag, "Search")
        tick(5)
        assertEquals(1, player.inventory.count("plank_unstable_foundations"), "Searching the bag again must not duplicate the plank.")
        val wall = GameObjects.find(player.at(3683, 4944), "unstable_wall")
        player.tele(wall.tile.addY(-1))
        player.itemOnObject(wall, player.inventory.indexOf("plank_unstable_foundations"))
        tick(5)
        assertEquals("climb", player.quest(quest))
        val low = GameObjects.find(player.at(3683, 4944), "unstable_wall")
        player.objectOption(low, "Climb-over")
        tick(5)
        assertEquals("bait", player.quest(quest))
        val bowl = GameObjects.find(player.at(3665, 4963), "unstable_bowl")
        val dragon = NPCs.findOrNull(player.tile.regionLevel, "unstable_dragon")!!
        val dragonStart = dragon.tile
        val dragonIndex = dragon.index
        player.tele(bowl.tile.addX(1))
        player.itemOnObject(bowl, player.inventory.indexOf("drugged_meat"))
        tick(5)
        assertEquals("bait", player.quest(quest))
        assertEquals(1, player["unstable_foundations_bowl", 0])
        assertEquals(dragonStart, dragon.tile, "Dragon must wait until the bait is placed and Sir Vant is told.")
        player.tele(low.tile.addY(2))
        player.objectOption(low, "Climb-over")
        tick(5)
        player.tele(vant.tile.addY(-1))
        player.npcOption(vant, "Talk-to")
        tick(5)
        player.skipDialogues()
        // Use a client so GameTick runs the actual native NPC update encoder,
        // not just the actor's server-side movement.
        player.client = io.mockk.mockk(relaxed = true)
        player.dialogueOption(1)
        tick()
        assertEquals("sleep", player.quest(quest))
        assertEquals(player.at(3676, 4954), player.tile)
        var previous = dragon.tile
        var feedingTicks = 0
        repeat(100) {
            if (player.quest(quest) == "sleep") {
                tick()
                assertEquals(dragonIndex, dragon.index)
                assertTrue(dragon.tile.within(player.tile, player.viewport!!.radius), "The dragon must remain within the native NPC update radius.")
                assertTrue(player.viewport!!.npcs.contains(dragonIndex), "The dragon must remain in the actual encoded local NPC set during feeding and sleeping.")
                assertTrue(kotlin.math.abs(dragon.tile.x - previous.x) <= 1 && kotlin.math.abs(dragon.tile.y - previous.y) <= 1, "The dragon must walk, not teleport.")
                previous = dragon.tile
                if (dragon.tile == player.at(3666, 4961) && player["unstable_foundations_bowl", 0] == 1) {
                    assertFalse(dragon.transformed, "The dragon must keep its standing pose before the bait disappears.")
                    if (dragon.visuals.face.targetX == bowl.tile.x && dragon.visuals.face.targetY == bowl.tile.y) feedingTicks++
                }
            }
        }
        assertTrue(feedingTicks >= 4, "The standing dragon must hold its bowl-facing pose before the bait disappears.")
        assertEquals("supplies", player.quest(quest))
        assertEquals(dragonIndex, dragon.index)
        assertEquals("unstable_dragon_sleeping", dragon.transformId)
        assertEquals(bowl.tile.x, dragon.visuals.face.targetX)
        assertEquals(bowl.tile.y, dragon.visuals.face.targetY)
        assertEquals(player.at(3666, 4961), dragon.tile)
        assertEquals(0, player["unstable_foundations_bowl", 0])
        assertEquals(0, player.delay)
        val relocatedKnight = NPCs.findOrNull(player.tile.regionLevel, "sir_vant_falador_2")!!
        assertTrue(player.viewport!!.npcs.contains(relocatedKnight.index), "The relocated knight must be visible to the client.")
        assertTrue(player.viewport!!.hints.contains(relocatedKnight.index), "The hint must target the registered relocated knight, not his despawned predecessor.")
        get<InstructionHandlers>().handle(player, FinishRegionLoad)
        assertTrue(player.viewport!!.loaded)
        tick(2)
        assertTrue(player.viewport!!.hints.contains(relocatedKnight.index))
        player.tele(relocatedKnight.tile.addX(1))
        player.npcOption(relocatedKnight, "Talk-to")
        tick(5)
        player.skipDialogues()
        tick(5)
        assertEquals("sabotage", player.quest(quest))
        val movedBag = GameObjects.find(player.at(3675, 4957), "unstable_bag")
        player.tele(movedBag.tile.addY(1))
        player.objectOption(movedBag, "Search")
        tick(5)
        assertEquals("sabotage", player.quest(quest))
        player.itemOnItem("sir_vants_oil_can", "cloth_unstable_foundations")
        tick(4)
        player.itemOption("Rip", "oily_cloth")
        tick(4)
        val left = GameObjects.find(player.at(3672, 4959), "unstable_pillar_left")
        val right = GameObjects.find(player.at(3672, 4967), "unstable_pillar_right")
        player.tele(left.tile.addX(1))
        player.itemOnObject(left, player.inventory.indexOf("oily_rag"))
        tick(5)
        player.tele(right.tile.addX(1))
        player.itemOnObject(right, player.inventory.indexOf("oily_rag"))
        tick(5)
        player.itemOnObject(right, player.inventory.indexOf("fuse_2"))
        tick(5)
        player.tele(left.tile.addX(1))
        player.itemOnObject(left, player.inventory.indexOf("fuse"))
        tick(5)
        assertEquals("tinder", player.quest(quest))
        val knight = NPCs.findOrNull(player.tile.regionLevel, "sir_vant_falador_2")!!
        player.tele(knight.tile.addX(1))
        player.itemOnNpc(knight, player.inventory.indexOf("tinderbox"))
        tick(5)
        player.skipDialogues()
        tick(5)
        assertEquals("light", player.quest(quest))
        player.tele(right.tile.addX(1))
        player.itemOnObject(right, player.inventory.indexOf("tinderbox"))
        tickIf { player.quest(quest) == "light" }
        assertEquals("collapse", player.quest(quest))
        assertEquals(dragonIndex, dragon.index, "The roof must not fall before the player retreats.")
        var reachedSafety = false
        var burningTicks = 0
        repeat(100) {
            if (player.quest(quest) == "collapse") {
                tick()
                if (player.tile.within(player.at(3678, 4954), 1)) reachedSafety = true
                if (player["unstable_foundations_pillar_left", 0] == 4 && player["unstable_foundations_pillar_right", 0] == 4) {
                    assertTrue(reachedSafety, "Full flames begin after the player retreats.")
                    assertEquals(dragonIndex, dragon.index, "Both pillars burn before the dragon is crushed.")
                    burningTicks++
                }
                if (dragon.index == -1) assertTrue(reachedSafety, "The dragon was crushed before the player reached safety.")
            }
        }
        assertTrue(reachedSafety, "Player failed to retreat: tile=${player.tile.minus(player.instanceOffset())}, target=${player.at(3678, 4954)}, delay=${player.delay}, mode=${player.mode}")
        assertTrue(burningTicks >= 10, "Both original burning models must remain visible before the roof collapses.")
        assertEquals("return_kit", player.quest(quest))
        assertEquals(-1, dragon.index, "The same sleeping dragon is removed when the roof collapses.")
        assertEquals(5, player["unstable_foundations_pillar_left", 0])
        get<InstructionHandlers>().handle(player, FinishRegionLoad)
        gear.forEach {
            player.equipment.remove(it)
            player.inventory.add(it)
        }
        player.tele(knight.tile.addX(1))
        for (id in gear + listOf("sir_vants_oil_can", "tinderbox")) {
            player.itemOnNpc(knight, player.inventory.indexOf(id))
            tick(5)
        }
        assertEquals("choose", player.quest(quest))
        val roddeck = NPCs.findOrNull(player.tile.regionLevel, "unstable_roddeck")!!
        player.tele(roddeck.tile.addX(1))
        player.npcOption(roddeck, "Talk-to")
        tick(5)
        player.skipDialogues()
        player.dialogueOption(1)
        tick(5)
        assertEquals("blockage", player.quest(quest))
        val rock = GameObjects.find(player.at(3662, 4963), "unstable_blockage_rock")
        player.tele(rock.tile.addX(1))
        player.objectOption(rock, "Mine")
        tick(5)
        val practice = GameObjects.find(player.at(3665, 4966), "unstable_rock_1")
        player.tele(practice.tile.addX(1))
        repeat(2) {
            player.objectOption(practice, "Mine")
            tick(5)
        }
        player.tele(rock.tile.addX(1))
        player.objectOption(rock, "Mine")
        tick(5)
        val passage = GameObjects.find(rock.tile, "unstable_blockage_rock_open")
        player.objectOption(passage, "Climb-through")
        tick(5)
        assertEquals("advisor", player.quest(quest))
        val advisor = NPCs.findOrNull(player.tile.regionLevel, "unstable_roddeck")!!
        get<InstructionHandlers>().handle(player, FinishRegionLoad)
        tick(2)
        assertTrue(player.viewport!!.hints.contains(advisor.index), "Roddeck's arrow must target the new NPC in the exit room.")
        player.tele(advisor.tile.addX(1))
        player.npcOption(advisor, "Talk-to")
        tick(5)
        player.skipDialogues()
        tick(5)
        assertEquals("ladder", player.quest(quest))
        val ladder = GameObjects.find(player.at(3654, 4973), "unstable_ladder")
        player.tele(ladder.tile.addX(1))
        player.objectOption(ladder, "Climb")
        tick(5)
        assertFalse(player.inUnstableFoundations)
        assertEquals(1000, player.questStage(quest))
        assertEquals(4, player.levels.getMax(Skill.Mining))
    }

    @Test
    fun `The optional skip completes the client gate without granting quest rewards twice`() {
        val player = tutorial("meet")
        settings.setProperty("world.start.tutorial.skippable", "true")
        val points = player["quest_points", 0]
        val vant = NPCs.findOrNull(player.tile.regionLevel, "unstable_sir_vant_door")!!
        player.npcOption(vant, "Talk-to")
        tick(10)
        player.dialogueOption(2)
        tick(5)
        assertFalse(player.inUnstableFoundations)
        assertEquals(1000, player.questStage(quest))
        assertEquals(points, player["quest_points", 0])
        assertEquals(UnstableFoundations.EXIT, player.tile)
    }

    @Test
    fun `Equipment stats and combat tabs acknowledge the actual interface interactions`() {
        val player = tutorial("equip")
        val gear = listOf("bronze_sword", "bronze_platebody", "bronze_sq_shield")
        gear.forEach { player.inventory.add(it) }
        player.interfaceOption(player.interfaces.gameFrame, "worn_equipment", "Worn Equipment")
        tick()
        assertEquals("equip_items", player.quest(quest))
        player.interfaceOption("worn_equipment", "bonuses", "Show Equipment Stats", optionIndex = 0)
        tick()
        assertTrue(player.interfaces.contains("equipment_bonuses"))
        for (id in gear) {
            player.interfaceOption("equipment_side", "inventory", "Equip", item = player.inventory[player.inventory.indexOf(id)], slot = player.inventory.indexOf(id))
            tick()
        }
        assertEquals("close_equipment", player.quest(quest))
        assertTrue(gear.all { player.equipment.contains(it) })
        player.close("equipment_bonuses")
        tick()
        assertEquals("fight", player.quest(quest))
        player.interfaceOption(player.interfaces.gameFrame, "combat_styles", "Combat Styles")
        tick()
        assertEquals("fight_ready", player.quest(quest))
        assertEquals("None", player["tab_flash", "None"])
        val goblin = NPCs.findOrNull(player.tile.regionLevel, "goblin_level_2_23")!!
        assertNotEquals(player.at(3683, 4941), goblin.tile)
    }

    @Test
    fun `Tutorial XP is capped before any level event and releases on exit`() {
        settings.setProperty("world.experienceRate", "25.0")
        val player = tutorial("ladder", "xp_cap")
        val skill = Skill.Strength
        repeat(5) {
            player.experience.add(skill, 100.0)
            assertEquals(3, player.levels.getMax(skill))
            assertEquals(3, player.levels.get(skill))
            assertEquals(Level.experience(skill, 3), player.experience.get(skill), 0.1)
            player.experience.add(Skill.Constitution, 100.0)
            assertEquals(100, player.levels.getMax(Skill.Constitution))
            assertEquals(100, player.levels.get(Skill.Constitution))
        }
        val ladder = GameObjects.find(player.at(3654, 4973), "unstable_ladder")
        player.tele(ladder.tile.addX(1))
        player.objectOption(ladder, "Climb")
        tick(5)
        assertFalse(player.inUnstableFoundations)
        player.experience.add(skill, 100.0)
        assertTrue(player.levels.getMax(skill) > 3)
    }

    @Test
    fun `Actual goblin combat advances without tutorial XP overshoot`() {
        settings.setProperty("world.experienceRate", "25.0")
        world.gregs.voidps.type.setRandom(kotlin.random.Random(634))
        val player = tutorial("fight", "goblin_fight")
        for (item in listOf("bronze_sword", "bronze_platebody", "bronze_sq_shield")) {
            player.inventory.add(item)
            player.itemOption("Equip", item)
            tick()
        }
        assertTrue(player.equipment.contains("bronze_sword"))
        val goblin = NPCs.findOrNull(player.tile.regionLevel, "goblin_level_2_23")!!
        player.tele(goblin.tile.addX(-1))
        player.npcOption(goblin, "Attack")
        repeat(500) { if (player.quest(quest) == "fight") tick() }
        assertEquals("plan", player.quest(quest), "HP=${goblin.levels.get(Skill.Constitution)}, player=${player.tile}, goblin=${goblin.tile}, mode=${player.mode}")
        assertEquals("plan", player.quest(quest))
        assertTrue(player.levels.getMax(Skill.Strength) <= 3)
        assertEquals(100, player.levels.getMax(Skill.Constitution))
    }

    @Test
    fun `Camera rotation immediately refreshes the open native task description`() {
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        try {
            val player = tutorial("camera", "task_description")
            val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
            player.client = client
            player.interfaceOption(player.interfaces.gameFrame, "task_system", "Task System")
            tick()
            assertEquals(3522, player.get("task_pinned", -1))
            assertTrue(player.interfaces.contains("task_system"))
            get<InstructionHandlers>().handle(player, CameraMoved(100, 200))
            assertEquals("meet", player.quest(quest))
            assertEquals(3500, player.get("task_pinned", -1))
            assertEquals(3500, player.get("task_slot_1", -1))
            io.mockk.verify(exactly = 1) { client.sendScript(3977, listOf(3500)) }
            get<InstructionHandlers>().handle(player, CameraMoved(100, 300))
            io.mockk.verify(exactly = 1) { client.sendScript(3977, listOf(3500)) }
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        }
    }

    @Test
    fun `The opening task tab receives the native yellow arrow until acknowledged`() {
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        try {
            for (mode in 1..3) {
                val player = tutorial("camera", "task_hint_$mode")
                if (player.interfaces.displayMode != mode) assertTrue(player.interfaces.setDisplayMode(mode))
                val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
                player.client = client
                get<InstructionHandlers>().handle(player, CameraMoved(100, 200))
                assertEquals("meet", player.quest(quest))
                io.mockk.verify { client.sendScript(736, listOf((746 shl 16) or 36, -1, (548 shl 16) or 129, -1)) }
                player.interfaceOption(player.interfaces.gameFrame, "task_system", "Task System")
                tick()
                assertTrue(player.get("unstable_foundations_task_hint_seen", false))
                assertEquals("meet", player.quest(quest))
                io.mockk.verify { client.sendScript(736, listOf(-1, -1, -1, -1)) }
            }
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        }
    }

    @Test
    fun `Actual native quest row and frame arrows work in all display modes`() {
        val rows = world.gregs.voidps.engine.data.definition.EnumDefinitions.get("quest_list_structs")
        assertEquals(510, rows.int(147))
        assertEquals("Unstable Foundations", world.gregs.voidps.engine.data.definition.StructDefinitions.get(510)[845, ""])
        assertEquals("Wolf Whistle", world.gregs.voidps.engine.data.definition.StructDefinitions.get(rows.int(131))[845, ""])
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        try {
            for (mode in 1..3) {
                val player = tutorial("journal", "journal_mode_$mode")
                if (player.interfaces.displayMode != mode) assertTrue(player.interfaces.setDisplayMode(mode))
                val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
                player.client = client
                player.interfaceOption(player.interfaces.gameFrame, "quest_journals", "Quest Journals")
                tick()
                assertEquals("journal_list", player.quest(quest))
                player.interfaceOption("quest_journals", "journals", "View", slot = 131)
                tick()
                assertEquals("journal_list", player.quest(quest))
                player.interfaceOption("quest_journals", "journals", "View", slot = 147)
                tick()
                assertEquals("map", player.quest(quest))
                assertTrue(player.interfaces.contains("quest_scroll"))
                player.close("quest_scroll")
                io.mockk.verify { client.sendScript(736, listOf((746 shl 16) or 178, -1, (548 shl 16) or 179, -1)) }
                player.interfaceOption(player.interfaces.gameFrame, "world_map", optionIndex = 0)
                tick()
                assertEquals("compass", player.quest(quest))
                player.interfaceOption("world_map", "close", optionIndex = 0)
                tick()
                assertFalse(player.interfaces.contains("world_map"))
                io.mockk.verify { client.sendScript(736, listOf((746 shl 16) or 170, -1, (548 shl 16) or 177, -1)) }
            }
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        }
    }

    @Test
    fun `Collect the bait before crossing and recover if an older account crossed without it`() {
        for (stage in listOf("climb", "bait")) {
            val player = tutorial(stage, "missing_meat_$stage")
            val wall = GameObjects.find(player.at(3683, 4944), "unstable_wall")
            val bag = GameObjects.find(player.at(3683, 4941), "unstable_bag")
            if (stage == "bait") {
                player.tele(wall.tile.addY(2))
                player.objectOption(wall, "Climb-over")
                tick(5)
                assertTrue(player.tile.minus(player.instanceOffset()).y < 4944)
            } else {
                player.tele(wall.tile.addY(-1))
            }
            assertFalse(player.inventory.contains("drugged_meat"))
            player.objectOption(wall, "Climb-over")
            tick(5)
            assertEquals(stage, player.quest(quest))
            assertTrue(player.tile.minus(player.instanceOffset()).y < 4944)
            player.tele(bag.tile.addX(-1))
            player.objectOption(bag, "Search")
            tick(5)
            assertEquals(1, player.inventory.count("drugged_meat"))
            player.tele(wall.tile.addY(-1))
            player.objectOption(wall, "Climb-over")
            tick(5)
            assertEquals("bait", player.quest(quest))
            assertTrue(player.tile.minus(player.instanceOffset()).y > 4944)
        }
    }

    @Test
    fun `Both bags have raised hints and dry cloth route explains each next action`() {
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.HintEncoderKt")
        try {
            fun verifyHint(player: Player, client: world.gregs.voidps.network.client.Client, x: Int, y: Int, height: Int) {
                val target = player.at(x, y)
                io.mockk.verify { client.arrowHint(2, any(), sprite = any(), x = target.x, y = target.y, level = target.level, z = height, radius = 2) }
            }
            fun instructed(player: Player, expected: String) {
                assertTrue(player["messages", emptyList<String>()].any { it.contains(expected) }, "Missing instruction: $expected; messages=${player["messages", emptyList<String>()]}; inventory=${player.inventory.items.toList()}; phase=${player.quest(quest)}")
            }
            val initial = tutorial("compass", "initial_bag_hint")
            val firstClient: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
            initial.client = firstClient
            get<InstructionHandlers>().handle(initial, CameraMoved(300, 0))
            assertEquals("wall", initial.quest(quest))
            verifyHint(initial, firstClient, 3683, 4941, 125)
            instructed(initial, "Search Sir Vant's bag for the drugged meat")

            val player = tutorial("supplies", "relocated_bag_hint")
            val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
            player.client = client
            val knight = NPCs.findOrNull(player.tile.regionLevel, "sir_vant_falador_2")!!
            player.tele(knight.tile.addX(1))
            player.npcOption(knight, "Talk-to")
            tick(5)
            player.skipDialogues()
            tick(5)
            assertEquals("sabotage", player.quest(quest))
            verifyHint(player, client, 3675, 4957, 125)
            instructed(player, "Search Sir Vant's bag for the cloth")
            val bag = GameObjects.find(player.at(3675, 4957), "unstable_bag")
            player.tele(bag.tile.addY(1))
            player.objectOption(bag, "Search")
            tick(5)
            instructed(player, "Speak to Sir Vant again")
            assertTrue(player.viewport!!.hints.contains(knight.index), "The post-bag hint must point at Sir Vant.")
            player.tele(knight.tile.addX(1))
            get<InstructionHandlers>().handle(player, FinishRegionLoad)
            tick()
            player.npcOption(knight, "Talk-to")
            tick(5)
            player.skipDialogues()
            tick(5)
            assertTrue(player["unstable_foundations_supplies_explained", false])
            assertFalse(player.viewport!!.hints.contains(knight.index), "The hint must clear after his existing instructions.")
            instructed(player, "Use Sir Vant's oil can on the cloth")
            player.itemOption("Rip", "cloth_unstable_foundations")
            tick(4)
            instructed(player, "Use the oil can on each dry rag")
            repeat(2) {
                player.itemOnItem("sir_vants_oil_can", "rag")
                tick(4)
            }
            assertEquals("rags", player.quest(quest))
            instructed(player, "Use an oily rag on each")
            verifyHint(player, client, 3672, 4959, 150)
            val left = GameObjects.find(player.at(3672, 4959), "unstable_pillar_left")
            player.tele(left.tile.addX(1))
            player.itemOnObject(left, player.inventory.indexOf("oily_rag"))
            tick(5)
            verifyHint(player, client, 3672, 4967, 150)
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.HintEncoderKt")
        }
    }

    @Test
    fun `Native voice packets match tutorial speakers and both skill routes`() {
        io.mockk.mockkStatic("world.gregs.voidps.network.login.protocol.encode.SoundEncoderKt")
        try {
            for (wood in listOf(false, true)) {
                val player = tutorial("choose", "voice_route_$wood")
                val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
                player.client = client
                val roddeck = NPCs.findOrNull(player.tile.regionLevel, "unstable_roddeck")!!
                player.tele(roddeck.tile.addX(1))
                player.npcOption(roddeck, "Talk-to")
                tick(5)
                player.skipDialogues()
                for (id in listOf(1102, 1085, 1068)) {
                    io.mockk.verify(exactly = 1) { client.playSpeech(id, 0, 255, 1) }
                }
                io.mockk.verifyOrder {
                    client.stopSpeech()
                    client.playSpeech(1102, 0, 255, 1)
                    client.stopSpeech()
                    client.playSpeech(1085, 0, 255, 1)
                    client.stopSpeech()
                    client.playSpeech(1068, 0, 255, 1)
                    client.stopSpeech()
                }
                player.dialogueOption(if (wood) 2 else 1)
                tick(5)
                assertEquals("blockage", player.quest(quest))
                io.mockk.verify(exactly = 1) { client.playSpeech(if (wood) 1031 else 1037, 0, 255, 1) }
                val blockage = GameObjects.find(player.at(3662, if (wood) 4966 else 4963), if (wood) "unstable_blockage_roots" else "unstable_blockage_rock")
                player.tele(blockage.tile.addX(1))
                get<InstructionHandlers>().handle(player, FinishRegionLoad)
                tick()
                player.objectOption(blockage, if (wood) "Chop" else "Mine")
                tick(5)
                assertEquals("practice", player.quest(quest))
                io.mockk.verify(exactly = 1) { client.playSpeech(if (wood) 1101 else 1067, 0, 255, 1) }
                val resource = if (wood) GameObjects.find(player.at(3677, 4973), "unstable_root_1") else GameObjects.find(player.at(3665, 4966), "unstable_rock_1")
                player.tele(resource.tile.addX(1))
                get<InstructionHandlers>().handle(player, FinishRegionLoad)
                tick()
                repeat(3) {
                    player.objectOption(resource, if (wood) "Chop" else "Mine")
                    tick(5)
                }
                assertEquals("clear_exit", player.quest(quest))
                io.mockk.verify(exactly = 1) { client.playSpeech(if (wood) 1142 else 1074, 0, 255, 1) }
                player.tele(blockage.tile.addX(1))
                get<InstructionHandlers>().handle(player, FinishRegionLoad)
                tick()
                player.objectOption(blockage, if (wood) "Chop" else "Mine")
                tick(5)
                assertEquals("passage", player.quest(quest))
                io.mockk.verify(exactly = 1) { client.playSpeech(1065, 0, 255, 1) }
            }
            for (male in listOf(false, true)) {
                val player = tutorial("meet", "voice_intro_$male") { it.body.male = male }
                val client: world.gregs.voidps.network.client.Client = io.mockk.mockk(relaxed = true)
                player.client = client
                val knight = NPCs.findOrNull(player.tile.regionLevel, "unstable_sir_vant_door")!!
                player.tele(knight.tile.addY(-1))
                get<InstructionHandlers>().handle(player, FinishRegionLoad)
                tick()
                player.npcOption(knight, "Talk-to")
                tick(10)
                player.skipDialogues()
                io.mockk.verify(exactly = 1) { client.playSpeech(if (male) 1850 else 373, 0, 255, 1) }
                io.mockk.verify(exactly = 1) { client.playSpeech(770, 0, 255, 1) }
                tickIf { player.quest(quest) == "dragon" }
                tick(3)
                assertEquals("assist", player.quest(quest))
                for (id in listOf(1319, 1284, 1292, 1215)) {
                    io.mockk.verify(exactly = 1) { client.playSpeech(id, 0, 255, 1) }
                }
            }
        } finally {
            io.mockk.unmockkStatic("world.gregs.voidps.network.login.protocol.encode.SoundEncoderKt")
        }
    }

    private fun tutorial(stage: String, name: String = "tutorial", setup: (Player) -> Unit = {}): Player {
        settings.setProperty("world.start.tutorial.skippable", "false")
        return createPlayer(UnstableFoundations.START, name) {
            it["unstable_foundations_active"] = true
            it[quest] = stage
            setup(it)
        }
    }

    private fun Player.at(x: Int, y: Int) = Tile(x, y).add(instanceOffset())
}
