package content.area.asgarnia.burthorpe.warriors_guild

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.player.effect.energy.runEnergy
import dialogueOption
import equipItem
import interfaceOption
import itemOnObject
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

internal class WarriorsGuildTest : WorldTest() {

    private fun controller(id: String, tile: Tile) {
        if (NPCs.none { it.id == id }) {
            createNPC(id, tile)
        }
    }

    private fun Player.tokens(type: String): Int = this["warriors_guild_${type}_tokens", 0]

    @Test
    fun `Weak players are turned away at the front door`() {
        val player = createPlayer(Tile(2877, 3546), "wg-weak")
        player.objectOption(GameObjects.find(Tile(2877, 3546), "door_338_closed"), "Open")
        tick(4)

        assertEquals(2877, player.tile.x)
    }

    @Test
    fun `Level 99 attack is enough to enter`() {
        val player = createPlayer(Tile(2877, 3546), "wg-strong")
        player.experience.set(Skill.Attack, 14_000_000.0)
        player.objectOption(GameObjects.find(Tile(2877, 3546), "door_338_closed"), "Open")
        tick(4)

        assertEquals(2876, player.tile.x)
        assertTrue(player.hasOpen("warriors_guild"))
    }

    @Test
    fun `Hitting a dummy with the right style earns attack tokens`() {
        val player = createPlayer(Tile(2856, 3553), "wg-dummy")
        controller("ajjat", Tile(2851, 3553))
        val hole = Tile(2856, 3554)
        tickIf(150) { GameObjects.findOrNull(hole, "warriors_guild_dummy_accurate") == null }
        player["attack_style"] = "accurate"

        player.objectOption(GameObjects.find(hole, "warriors_guild_dummy_accurate"), "Hit")
        tick(2)

        assertEquals(5, player.tokens("attack"))
        assertEquals(15.0, player.experience.get(Skill.Attack))

        player.objectOption(GameObjects.find(hole, "warriors_guild_dummy_accurate"), "Hit")
        tick(2)
        assertEquals(5, player.tokens("attack"))
        assertTrue(player.containsMessage("You have already hit a dummy this turn."))
    }

    @Test
    fun `Hitting a dummy with the wrong style earns nothing`() {
        val player = createPlayer(Tile(2856, 3553), "wg-dummy-wrong")
        controller("ajjat", Tile(2851, 3553))
        val hole = Tile(2856, 3554)
        tickIf(150) { GameObjects.findOrNull(hole, "warriors_guild_dummy_accurate") == null }
        player["attack_style"] = "defensive"
        player["combat_style"] = "crush"

        player.objectOption(GameObjects.find(hole, "warriors_guild_dummy_accurate"), "Hit")
        tick(2)

        assertEquals(0, player.tokens("attack"))
        assertTrue(player.containsMessage("You whack the dummy while using the wrong attack style."))
    }

    @Test
    fun `Shield equips anywhere in the defence room`() {
        val player = createPlayer(Tile(2843, 3537, 1), "wg-shield")
        player.inventory.add("defensive_shield")

        player.equipItem("defensive_shield")
        tick()
        assertFalse(player.equipped(EquipSlot.Shield).id == "defensive_shield")

        player.tele(Tile(2844, 3550, 1))
        tick()
        player.equipItem("defensive_shield")
        tick()
        assertEquals("defensive_shield", player.equipped(EquipSlot.Shield).id)
        assertTrue(player.hasOpen("warriors_guild_defence_style"))
        for (tab in listOf("combat_styles", "stats", "friends_list", "ignore_list", "clan_chat", "music_player")) {
            assertTrue(player.hasOpen(tab), tab)
        }
        for (tab in listOf("task_system", "quest_journals", "inventory", "prayer_list", "modern_spellbook", "options", "emotes", "notes")) {
            assertFalse(player.hasOpen(tab), tab)
        }

        player.tele(Tile(2842, 3541, 1))
        tick()
        assertTrue(player.inventory.contains("defensive_shield"))
        assertFalse(player.hasOpen("warriors_guild_defence_style"))
        assertTrue(player.hasOpen("inventory"))
        assertTrue(player.hasOpen("modern_spellbook"))
    }

    @Test
    fun `Animator room and defence room doors are walked through without opening to others`() {
        for ((start, door, end) in listOf(
            Triple(Tile(2854, 3546), "door_334_closed", Tile(2854, 3546).addY(-1)),
            Triple(Tile(2842, 3541, 1), "door_336_closed", Tile(2842, 3542, 1)),
        )) {
            val player = createPlayer(start, "wg-$door")
            val tile = if (door == "door_336_closed") Tile(2842, 3542, 1) else Tile(2854, 3546)
            // Wall flags only, the tile also carries the player standing on it
            val walls = Collisions.get(start.x, start.y, start.level) and 0xff

            player.objectOption(GameObjects.find(tile, door), "Open")
            tick(2)

            assertEquals(walls, Collisions.get(start.x, start.y, start.level) and 0xff, door)
            tick(3)
            assertEquals(end, player.tile, door)
        }
    }

    @Test
    fun `Heavy doors can be passed in both directions`() {
        var index = 0
        for ((y, id) in listOf(3552 to "heavy_door_closed", 3551 to "heavy_door_2_closed")) {
            for ((start, side) in listOf(Tile(2851, y, 1) to 2853, Tile(2854, y, 1) to 2852)) {
                val player = createPlayer(start, "wg-heavy-${index++}")

                player.objectOption(GameObjects.find(Tile(2852, y, 1), id), "Open")
                tick(10)

                assertEquals(side, player.tile.x, "$id from $start ended on ${player.tile}")
            }
        }
    }

    @TestFactory
    fun `Heavy doors let one person through at a time`() = listOf(
        3552 to "heavy_door_closed",
        3551 to "heavy_door_2_closed",
    ).flatMap { (y, id) ->
        // Right against the door, a step away and from either side
        listOf(2852 to 2852, 2851 to 2851, 2853 to 2853, 2854 to 2854, 2852 to 2853).map { (start, other) ->
            dynamicTest("$id from $start and $other") {
                val door = Tile(2852, y, 1)
                val players = listOf(start, other).mapIndexed { index, x -> createPlayer(Tile(x, y, 1), "wg-$y-$start-$other-$index") }
                val sides = players.map { if (it.tile.x > door.x) 2852 else 2853 }
                val crossed = { players.indices.count { players[it].tile.x == sides[it] } }

                for (player in players) {
                    player.objectOption(GameObjects.find(door, id), "Open")
                }
                tickIf(6) { crossed() == 0 }
                assertEquals(1, crossed())
                tick()
                assertEquals(1, crossed())

                tick(10)
                // Already at the door when it opened for the other player, so has to click again
                val left = players.filterIndexed { index, player -> player.tile.x != sides[index] }
                for (player in left) {
                    player.objectOption(GameObjects.find(door, id), "Open")
                }
                tick(10)
                assertEquals(2, crossed())
                // Closed behind them rather than left open for others
                assertNotNull(GameObjects.findOrNull(door, id))
            }
        }
    }

    @Test
    fun `Cyclopes drop noted bones when paid with every type of token`() {
        val tile = Tile(2850, 3541, 2)
        val player = createPlayer(tile.addX(-1), "wg-noted")
        player["warriors_guild_all_tokens"] = true
        val cyclops = createNPC("cyclopse_hammer", tile)

        cyclops.directHit(player, 2000)
        tick(8)

        val bones = FloorItems.at(tile).filter { it.id.startsWith("big_bones") }
        assertEquals(listOf("big_bones_noted" to 2), bones.map { it.id to it.amount })
    }

    @Test
    fun `Referee complains when hit by a shot`() {
        val player = createPlayer(Tile(2861, 3553, 1), "wg-shot-ref")
        player.experience.set(Skill.Strength, 14_000_000.0)
        player.levels.set(Skill.Strength, 99)
        player.inventory.add("iron_knife")
        player.equipItem("iron_knife")
        tick()
        // 12 yards from the throwing spot
        val ref = createNPC("ref", Tile(2874, 3553, 1))

        player.objectOption(GameObjects.find(Tile(2861, 3554, 1), "18lb_shot_pile"), "Throw")
        tickIf(20) { player.dialogue == null }
        player.dialogueOption(1)
        tickIf(20) { player.tokens("strength") == 0 }

        assertEquals("Oi! ${player.name}, Don't throw the ball outside the range!", ref.visuals.say.text)
    }

    @Test
    fun `Matching defence style earns defence tokens`() {
        val player = createPlayer(Tile(2842, 3545, 1), "wg-catapult")
        controller("gamfred", Tile(2841, 3541, 1))
        player.inventory.add("defensive_shield")
        player.equipItem("defensive_shield")
        tick()
        player.interfaceOption("warriors_guild_defence_style", "stab", "Select")

        tickIf(150) { player.tokens("defence") == 0 }

        assertEquals(4, player.tokens("defence"))
        assertEquals(10.0, player.experience.get(Skill.Defence))
    }

    @Test
    fun `Wrong defence style hurts`() {
        val player = createPlayer(Tile(2842, 3545, 1), "wg-catapult-wrong")
        controller("gamfred", Tile(2841, 3541, 1))
        player.inventory.add("defensive_shield")
        player.equipItem("defensive_shield")
        tick()
        player.interfaceOption("warriors_guild_defence_style", "magic", "Select")

        tickIf(30) { !player.containsMessage("You fail defending") }

        assertEquals(0, player.tokens("defence"))
        assertTrue(player.containsMessage("You fail defending against the spiky ball."))
    }

    @Test
    fun `Standing on the target without a shield is dodged`() {
        val player = createPlayer(Tile(2842, 3545, 1), "wg-catapult-dodge")
        controller("gamfred", Tile(2841, 3541, 1))
        val health = player.levels.get(Skill.Constitution)

        tickIf(30) { player.dialogue == null }

        assertTrue(player.containsMessage("You dodge out of the way of the missile."))
        assertEquals(Tile(2842, 3544, 1), player.tile)
        assertEquals(health, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Throwing shot earns strength tokens by distance`() {
        val player = createPlayer(Tile(2861, 3553, 1), "wg-shot")
        player.experience.set(Skill.Strength, 14_000_000.0)
        player.levels.set(Skill.Strength, 99)
        val before = player.experience.get(Skill.Strength)

        player.objectOption(GameObjects.find(Tile(2861, 3554, 1), "18lb_shot_pile"), "Throw")
        tickIf(20) { player.dialogue == null }
        player.dialogueOption(1)
        tick(16)

        assertEquals(13, player.tokens("strength"))
        assertEquals(before + 108.0, player.experience.get(Skill.Strength))
        assertTrue(player.runEnergy < 10000)
    }

    @Test
    fun `Fumbled shot lands on the thrower's toe`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(Tile(2861, 3547, 1), "wg-shot-fumble")
        val health = player.levels.get(Skill.Constitution)

        player.objectOption(GameObjects.find(Tile(2861, 3548, 1), "22lb_shot_pile"), "Throw")
        tickIf(20) { player.dialogue == null }
        player.dialogueOption(1)
        tick(12)

        assertTrue(player.containsMessage("You throw the shot as hard as you can."))
        assertTrue(player.containsMessage("You fumble and drop the shot on your toe. Ow!"))
        assertEquals(health - 10, player.levels.get(Skill.Constitution))
        assertEquals(listOf("22lb_shot"), FloorItems.at(player.tile).map { it.id })
        assertEquals(0, player.tokens("strength"))
        assertNotNull(player.dialogue)
    }

    @Test
    fun `Shot needs free hands`() {
        val player = createPlayer(Tile(2861, 3553, 1), "wg-shot-hands")
        player.inventory.add("bronze_sword")
        player.equipItem("bronze_sword")
        tick()

        player.objectOption(GameObjects.find(Tile(2861, 3554, 1), "18lb_shot_pile"), "Throw")
        tick(4)

        assertEquals(0, player.tokens("strength"))
        assertNotNull(player.dialogue)
    }

    @Test
    fun `Balance tokens are paid when the kegs fall`() {
        val player = createPlayer(Tile(2870, 3541, 1), "wg-kegs")
        val keg = GameObjects.at(Tile(2870, 3542, 1)).first { it.id.startsWith("warriors_guild_keg") }

        player.objectOption(keg, "Pick-up")
        tick(5)
        assertEquals("one_barrel", player.equipped(EquipSlot.Hat).id)

        tick(10)
        assertEquals(0, player.tokens("balance"))
        assertEquals(1.2, player.experience.get(Skill.Strength), 0.01)

        val health = player.levels.get(Skill.Constitution)
        player.runEnergy = 0
        tick(10)
        assertTrue(player.equipped(EquipSlot.Hat).isEmpty())
        assertEquals(2, player.tokens("balance"))
        assertEquals(0, player["warriors_guild_keg_tokens", 0])
        assertTrue(player.levels.get(Skill.Constitution) < health)
    }

    @Test
    fun `Kegs are put down when leaving the room`() {
        val player = createPlayer(Tile(2870, 3541, 1), "wg-kegs-leave")
        val keg = GameObjects.at(Tile(2870, 3542, 1)).first { it.id.startsWith("warriors_guild_keg") }
        player.objectOption(keg, "Pick-up")
        tick(5)

        player.tele(Tile(2855, 3541, 1))
        tick()

        assertTrue(player.equipped(EquipSlot.Hat).isEmpty())
        assertEquals(0, player["warriors_guild_kegs", 0])
    }

    @Test
    fun `Leaving with kegs pays nothing until the next fall`() {
        val player = createPlayer(Tile(2870, 3541, 1), "wg-kegs-carry")
        val keg = GameObjects.at(Tile(2870, 3542, 1)).first { it.id.startsWith("warriors_guild_keg") }
        player.objectOption(keg, "Pick-up")
        tick(15)

        player.tele(Tile(2855, 3541, 1))
        tick()

        assertEquals(0, player.tokens("balance"))
        assertEquals(2, player["warriors_guild_keg_tokens", 0])
    }

    @Test
    fun `Keg tag has to be played in order for strength experience`() {
        val player = createPlayer(Tile(2870, 3541, 1), "wg-tag")
        val ids = listOf("warriors_guild_tag_keg", "crate_375", "warriors_guild_tag_barrel", "warriors_guild_tag_boxes", "warriors_guild_tag_shelves")
        val locations = ids.map { id -> Areas["warriors_guild_keg_room"].flatMap { GameObjects.at(it.copy(level = 1)) }.first { it.id == id } }

        player.objectOption(locations[0], "Tag")
        tick(12)
        assertTrue(player.containsMessage("You must be balancing a keg on your head before you can start keg tag."))

        player["warriors_guild_kegs"] = 2
        for (i in 1..5) {
            player["warriors_guild_tag_$i"] = i
        }
        player.objectOption(locations[1], "Tag")
        tick(12)
        assertTrue(player.containsMessage("Wrong location to tag. Check at the top of your screen for the order."))

        for ((index, ordinal) in listOf("First", "Second", "Third", "Fourth", "Fifth").withIndex()) {
            assertEquals(0.0, player.experience.get(Skill.Strength))
            player.objectOption(locations[index], "Tag")
            tick(12)
            assertTrue(player.containsMessage("$ordinal location tagged correctly."), ordinal)
        }
        assertEquals(4.0, player.experience.get(Skill.Strength))
        assertFalse(player["warriors_guild_tagged_1", false])
    }

    private fun enterCyclopes(player: Player, component: String) {
        player.objectOption(GameObjects.find(Tile(2847, 3540, 2), "door_334_closed"), "Open")
        tick(2)
        player.skipDialogues()
        player.interfaceOption("warriors_guild_token_options", component, "Select")
        player.interfaceOption("warriors_guild_token_options", "accept", "Ok")
        tick(2)
    }

    @Test
    fun `One token type pays 20 on entry and each minute`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-cyclops-single")
        player["warriors_guild_attack_tokens"] = 220
        player.inventory.add("iron_defender")

        enterCyclopes(player, "attack")

        assertEquals(2848, player.tile.x)
        assertEquals(200, player.tokens("attack"))
        assertEquals(2, player["warriors_guild_defender_tier", 0])

        tick(101)
        assertEquals(180, player.tokens("attack"))
    }

    @Test
    fun `All token types pay 3 of each`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-cyclops-all")
        for (type in CyclopsRoom.TYPES) {
            player["warriors_guild_${type}_tokens"] = 30
        }

        enterCyclopes(player, "all")

        assertEquals(2848, player.tile.x)
        for (type in CyclopsRoom.TYPES) {
            assertEquals(27, player.tokens(type))
        }
    }

    @Test
    fun `Too few tokens are refused`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-cyclops-poor")
        player["warriors_guild_attack_tokens"] = 199

        player.objectOption(GameObjects.find(Tile(2847, 3540, 2), "door_334_closed"), "Open")
        tick(2)

        assertTrue(player.dialogue!!.startsWith("dialogue_obj"), player.dialogue)
        assertFalse(player.hasOpen("warriors_guild_token_options"))
        player.skipDialogues()
        assertEquals(2846, player.tile.x)
        assertEquals(199, player.tokens("attack"))
    }

    @Test
    fun `Running out of tokens sends the player back to the door`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-cyclops-out")
        player["warriors_guild_attack_tokens"] = 200

        enterCyclopes(player, "attack")
        player["warriors_guild_attack_tokens"] = 10
        tick(101)

        assertEquals(Tile(2846, 3540, 2), player.tile)
    }

    @Test
    fun `Cyclossus is summoned for players who showed a rune defender`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-cyclossus")
        player["warriors_guild_attack_tokens"] = 220
        player.inventory.add("rune_defender")
        enterCyclopes(player, "attack")
        val cyclops = createNPC("cyclopse_hammer", Tile(2850, 3541, 2))

        cyclops.directHit(player, 2000)
        tick(8)

        val cyclossus = NPCs.firstOrNull { it.id == "cyclossus" }
        assertNotNull(cyclossus)
        assertEquals(player, cyclossus!!.owner)
    }

    @Test
    fun `Cyclossus is not summoned without a rune defender`() {
        val player = createPlayer(Tile(2846, 3540, 2), "wg-no-cyclossus")
        player["warriors_guild_attack_tokens"] = 220
        player.inventory.add("adamant_defender")
        enterCyclopes(player, "attack")
        val cyclops = createNPC("cyclopse_hammer", Tile(2850, 3541, 2))

        cyclops.directHit(player, 2000)
        tick(8)

        assertTrue(NPCs.none { it.id == "cyclossus" })
    }

    @Test
    fun `Animated armour is fought for combat tokens`() {
        val player = createPlayer(Tile(2851, 3537), "wg-animator")
        player.inventory.add("bronze_full_helm", "bronze_platebody", "bronze_platelegs")

        player.itemOnObject(GameObjects.find(Tile(2851, 3536), "magical_animator"), 0)
        tick(12)

        val armour = NPCs.firstOrNull { it.id == "animated_bronze_armour" }
        assertNotNull(armour)
        assertFalse(player.inventory.contains("bronze_platebody"))

        armour!!.directHit(player, 1000)
        tick(8)

        assertEquals(10, player.tokens("combat"))
    }

    @Test
    fun `Animated armour drops the whole set`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
            override fun nextInt(from: Int, until: Int) = from
        })
        for ((index, metal) in ArmourAnimator.METALS.withIndex()) {
            val tile = Tile(2851, 3538 + index)
            val player = createPlayer(tile.addX(-1), "wg-drop-$metal")
            val armour = createNPC("animated_${metal}_armour", tile)

            armour.directHit(player, 2000)
            tick(8)

            val items = FloorItems.at(tile).map { it.id }
            assertTrue(items.containsAll(ArmourAnimator.pieces(metal)), "$metal dropped $items")
        }
    }

    @Test
    fun `Cyclopes drop one set of big bones and no quest shoulder bone`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
            override fun nextInt(from: Int, until: Int) = from
        })
        val tile = Tile(2850, 3541, 2)
        val player = createPlayer(tile.addX(-1), "wg-bones")
        val cyclops = createNPC("cyclopse_hammer", tile)

        cyclops.directHit(player, 2000)
        tick(8)

        val items = FloorItems.at(tile).map { it.id }
        assertEquals(1, items.count { it.startsWith("big_bones") }, "$items")
        assertFalse(items.contains("shoulder_bone"), "$items")
    }
}
