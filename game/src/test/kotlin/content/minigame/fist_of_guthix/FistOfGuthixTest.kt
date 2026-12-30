package content.minigame.fist_of_guthix

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.Target
import content.entity.combat.hit.Hit
import content.entity.combat.hit.directHit
import content.entity.effect.transform
import content.entity.player.combat.CombatExperience
import content.skill.magic.spell.removeSpellItems
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.follower
import content.skill.summoning.summonFamiliar
import content.social.trade.offer
import dialogueOption
import interfaceOption
import itemOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.moveAll
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.setRandom

internal class FistOfGuthixTest : WorldTest() {

    private val waitingRoom = Tile(1653, 5600)
    private val centre = Tile(1663, 5695)

    @BeforeEach
    fun spawnFiara() {
        createNPC("fiara", Tile(1714, 5602))
    }

    private fun lobbyPlayer(name: String): Player {
        val player = createPlayer(Tile(1718, 5598), name)
        player["fist_of_guthix_completed_fiara_what_is_this_place_dialogue"] = true
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic, Skill.Constitution)) {
            player.experience.set(skill, 14000000.0)
            player.levels.clear(skill)
        }
        return player
    }

    private fun Player.enter() {
        objectOption(GameObjects.find(Tile(1719, 5598), "fist_of_guthix_lobby_passageway"), "Go-through")
        tick(3)
    }

    private fun match(): FogMatch {
        val first = lobbyPlayer("first")
        val second = lobbyPlayer("second")
        first.enter()
        second.enter()
        tickIf(200) { first.fogMatch == null }
        return first.fogMatch!!
    }

    private fun hunt(match: FogMatch = match()): FogMatch {
        tickIf { match.stage != FogStage.Hunt }
        return match
    }

    private fun FogMatch.wieldStone() {
        hunted.player.equipment.set(EquipSlot.Weapon.index, FogSupplies.stone(hunted.charges))
    }

    @Test
    fun `New players are sent to talk to Fiara`() {
        val player = createPlayer(Tile(1718, 5598))

        player.enter()

        assertFalse(player.tile in Areas["fist_of_guthix_waiting_room"])
    }

    @Test
    fun `Supplies are given in the waiting room and taken when leaving`() {
        val player = lobbyPlayer("player")

        player.enter()

        assertTrue(player.tile in Areas["fist_of_guthix_waiting_room"])
        assertEquals(5, player.inventory.count("bandages_fist_of_guthix"))
        assertEquals(300, player.inventory.count("catalytic_rune"))
        assertEquals(1000, player.inventory.count("elemental_rune"))
        assertEquals(1, player.inventory.count("tele_orb"))

        player.objectOption(GameObjects.find(Tile(1654, 5600), "fist_of_guthix_lobby_passageway"), "Go-through")
        tick(3)

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertTrue(player.inventory.isEmpty())
    }

    @ParameterizedTest
    @CsvSource("shark,false", "air_rune,false", "super_restore_4,false", "rune_essence,false", "tinderbox,false", "rune_platebody_noted,false", "red_afro,false", "rune_scimitar,true", "steel_titan_pouch,true", "steel_of_legends_scroll,true", "fist_of_guthix_token,true", "bronze_arrow,true")
    fun `Only items for combat are allowed`(item: String, allowed: Boolean) {
        val player = lobbyPlayer("player")
        assertTrue(player.inventory.add(item))

        player.enter()

        assertEquals(allowed, player.tile in Areas["fist_of_guthix_waiting_room"])
    }

    @Test
    fun `Odd player out keeps waiting`() {
        val players = List(3) { lobbyPlayer("player_$it").apply { enter() } }

        tickIf(200) { players.none { it.fogMatch != null } }

        assertEquals(2, players.count { it.fogMatch != null })
        val left = players.single { it.fogMatch == null }
        assertTrue(left.tile in Areas["fist_of_guthix_waiting_room"])
        assertEquals(5, left.inventory.count("bandages_fist_of_guthix"))
    }

    @Test
    fun `Emotes can't be used in the waiting room`() {
        val player = lobbyPlayer("player")
        player.enter()
        player.open("emotes")

        player.interfaceOption("emotes", "yes", "Yes")
        assertTrue(player.containsMessage("You are not here to do this."))

        player.objectOption(GameObjects.find(Tile(1654, 5600), "fist_of_guthix_lobby_passageway"), "Go-through")
        tick(3)
        assertFalse(player.contains("no_emote_message"))
    }

    @Test
    fun `Familiars can be attacked by the opponent until the game is over`() {
        val match = hunt()
        val hunted = match.hunted.player
        val hunter = match.hunter.player
        hunted.levels.set(Skill.Summoning, 99)
        hunted.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
        tick(2)
        val familiar = hunted.follower!!
        assertEquals("steel_titan_familiar_combat", familiar.transform)
        assertTrue(Target.attackable(hunter, familiar, message = false))
        assertFalse(Target.attackable(hunted, familiar, message = false))

        match.round = 1
        match.ticks = 999
        tickIf { hunted.fogMatch != null }

        assertEquals("", familiar.transform)
    }

    @Test
    fun `Combat gives half experience during a game`() {
        val match = hunt()
        val hunter = match.hunter.player
        val hunted = match.hunted.player
        val outsider = lobbyPlayer("outsider")
        val hunterBefore = hunter.experience.get(Skill.Attack)
        val outsiderBefore = outsider.experience.get(Skill.Attack)
        val experience = scripts.filterIsInstance<CombatExperience>().first()

        experience.grant(hunter, hunted, Skill.Attack, 80.0)
        experience.grant(outsider, hunted, Skill.Attack, 80.0)

        assertEquals(outsider.experience.get(Skill.Attack) - outsiderBefore, (hunter.experience.get(Skill.Attack) - hunterBefore) * 2, 0.01)
    }

    @Test
    fun `Starting tiles can be stood on`() {
        val player = createPlayer(centre)
        for (row in Tables.get("fist_of_guthix_starts").rows()) {
            for (tile in listOf(row.tile("first"), row.tile("second"))) {
                assertTrue(tile in Areas["fist_of_guthix_arena"])
                player.tele(tile.add(2, 0))
                assertNotNull(Rectangle(tile.x, tile.y, tile.x, tile.y).random(player), "$tile")
            }
        }
    }

    @Test
    fun `Players start opposite each other and swap roles after the hunted dies`() {
        val match = hunt()
        val hunted = match.hunted.player
        val hunter = match.hunter.player
        assertTrue(hunted.tile.distanceTo(hunter.tile) > 40)
        assertEquals("fist_of_guthix", hunted["minigame_format", "none"])
        assertEquals("fist_of_guthix_hunter", hunter["minigame_format", "none"])
        match.hunted.charges = 100

        hunted.directHit(hunter, 990, "instant_kill")
        tickIf { match.stage != FogStage.Hunt || match.round == 0 }

        assertEquals(hunter, match.hunted.player)
        assertEquals(100, match.side(hunted).charges)
        assertEquals(990, hunted.levels.get(Skill.Constitution))
        assertFalse(hunted.dead)
        assertTrue(hunted.tile in Areas["fist_of_guthix_arena"])
    }

    @Test
    fun `Hunter dying doesn't end the round`() {
        val match = hunt()
        val hunter = match.hunter

        hunter.player.tele(centre)
        hunter.player.directHit(match.hunted.player, 990, "instant_kill")
        tick(10)

        assertEquals(FogStage.Hunt, match.stage)
        assertEquals(0, match.round)
        assertEquals(hunter.start, hunter.player.tile)
        assertFalse(hunter.player.dead)
    }

    @ParameterizedTest
    @CsvSource("1661,5733,3", "1661,5727,6", "1664,5720,10", "1645,5700,15", "1664,5706,21", "1662,5702,28", "1664,5696,28", "1662,5690,28", "1626,5700,3")
    fun `Charges depend on the ground`(x: Int, y: Int, charge: Int) {
        val match = hunt()
        match.hunted.player.tele(Tile(x, y))
        match.wieldStone()

        tickIf { match.hunted.charges == 0 }

        assertEquals(charge, match.hunted.charges)
    }

    @Test
    fun `Stone only charges when wielded`() {
        val match = hunt()
        val hunted = match.hunted.player
        val dispenser = listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0).firstNotNullOf { (x, y) -> GameObjects.at(match.hunted.start.add(x, y)).firstOrNull { it.id == "fist_of_guthix_stone_dispenser" } }

        hunted.objectOption(dispenser, "Take-stone")
        tick(12)

        assertTrue(hunted.containsMessage("You take a magical stone from the dispenser."))
        assertTrue(hunted.inventory.contains("stone_of_power_5"))
        assertEquals(0, match.hunted.charges)
        assertNull(match.hunter.player.inventory.items.firstOrNull { it.id.startsWith("stone") })
    }

    @Test
    fun `Stone hurts every six charges`() {
        val match = hunt()
        val hunted = match.hunted.player
        hunted.tele(centre)
        match.wieldStone()

        tickIf { match.hunted.pulses < 5 }
        assertEquals(990, hunted.levels.get(Skill.Constitution))
        tickIf { match.hunted.pulses < 6 }
        tick()

        assertEquals(970, hunted.levels.get(Skill.Constitution))
    }

    @Test
    fun `Hunted fight with less of their level closer to the centre`() {
        val match = hunt()
        assertEquals(99, match.weaken(match.hunter.player, 99))
        val hunted = match.hunted.player
        hunted.tele(centre)
        assertEquals(49, match.weaken(hunted, 99))
        assertEquals(99, hunted.levels.get(Skill.Attack))
        hunted.tele(1661, 5733)
        assertEquals(89, match.weaken(hunted, 99))
    }

    @Test
    fun `Hunted defend against magic with less of their magic level`() {
        val match = hunt()
        val hunted = match.hunted.player
        val hunter = match.hunter.player
        hunted.tele(centre)
        val weakened = Hit.rating(hunter, hunted, "magic", Item.EMPTY, special = false, offense = false)

        hunted.levels.set(Skill.Defence, 49)
        hunted.levels.set(Skill.Magic, 49)
        match.hunted = match.hunter
        val expected = Hit.rating(hunter, hunted, "magic", Item.EMPTY, special = false, offense = false)

        assertEquals(expected, weakened)
    }

    @Test
    fun `Round ends at five thousand charges`() {
        val match = hunt()
        match.hunted.player.tele(centre)
        match.hunted.charges = 4990
        match.wieldStone()
        assertEquals("stone_of_power", match.hunted.player.equipped(EquipSlot.Weapon).id)

        tickIf { match.stage == FogStage.Hunt }

        assertEquals(5000, match.sides.maxOf { it.charges })
        assertTrue(match.sides.none { it.player.equipped(EquipSlot.Weapon).isNotEmpty() })
    }

    @Test
    fun `Round ends after ten minutes`() {
        val match = hunt()
        match.ticks = 998

        tick()
        assertEquals(FogStage.Hunt, match.stage)
        tick()

        assertEquals(FogStage.Break, match.stage)
    }

    @Test
    fun `Only opponents can fight and not with the stone`() {
        val match = match()
        val (first, second) = match.sides.map { it.player }
        assertFalse(Target.attackable(first, second))
        hunt(match)
        val outsider = createPlayer(first.tile.add(1, 0), "outsider")
        outsider["in_pvp"] = true

        assertTrue(Target.attackable(first, second))
        assertTrue(Target.attackable(second, first))
        assertFalse(Target.attackable(outsider, first))
        assertFalse(Target.attackable(first, outsider))
        assertTrue(first.containsMessage("You can only attack your opponent!"))
    }

    @Test
    fun `Hunted hide in houses until they step out`() {
        val match = hunt()
        val hunted = match.hunted.player
        val hunter = match.hunter.player
        val barrier = GameObjects.find(Tile(1669, 5704), "fist_of_guthix_barrier")
        hunted.tele(1669, 5704)
        tick()

        hunted.objectOption(barrier, "Pass")
        tick(3)

        assertEquals(Tile(1668, 5704), hunted.tile)
        assertEquals("fist_of_guthix_house_4", match.hunted.house)
        assertTrue(hunted.levels.get(Skill.Constitution) in listOf(940, 950))
        assertTrue(hunted.containsMessage("You feel some of your life drain as you enter through the barrier."))
        assertTrue(hunted.unseen)
        assertFalse(Target.attackable(hunter, hunted))
        match.wieldStone()
        tick(8)
        assertEquals(0, match.hunted.charges)
        assertTrue(hunted.levels.get(Skill.Constitution) in 900..920)

        hunted.objectOption(barrier, "Pass")
        tick(3)

        assertEquals(Tile(1669, 5704), hunted.tile)
        assertNull(match.hunted.house)
        assertFalse(hunted.unseen)

        hunted.objectOption(barrier, "Pass")
        tick(3)
        assertNull(match.hunted.house)
        assertTrue(hunted.containsMessage("You have recently left a portal house and have to wait a while before going through the barrier again."))
    }

    @Test
    fun `Opponent leaving while stepping up to a house doesn't walk back to the arena`() {
        val match = hunt()
        val hunted = match.hunted.player
        val barrier = GameObjects.find(Tile(1669, 5704), "fist_of_guthix_barrier")
        hunted.tele(1669, 5705)
        tick()
        hunted.objectOption(barrier, "Pass")
        tickIf(10) { hunted.steps.isEmpty() }
        assertNull(match.hunted.house)

        Despawn.player(match.hunter.player)
        tick(2)
        val lobby = hunted.tile
        assertTrue(lobby in Areas["fist_of_guthix_lobby"])
        tick(10)

        assertEquals(lobby, hunted.tile)
    }

    @Test
    fun `Hunter can't enter houses`() {
        val match = hunt()
        val hunter = match.hunter.player
        hunter.tele(1669, 5704)
        tick()

        hunter.objectOption(GameObjects.find(Tile(1669, 5704), "fist_of_guthix_barrier"), "Pass")
        tick(3)

        assertEquals(Tile(1669, 5704), hunter.tile)
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `Portals cost charges and don't always work`(success: Boolean) {
        val match = hunt()
        val hunted = match.hunted.player
        hunted.tele(1668, 5704)
        match.hunted.house = "fist_of_guthix_house_4"
        hunted.unseen = true
        match.hunted.charges = 25
        tick()
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int) = if (success) 0 else (1 shl bitCount.coerceAtMost(30)) - 1
            override fun nextDouble() = if (success) 0.0 else 0.95
        })

        hunted.objectOption(GameObjects.find(Tile(1667, 5704), "fist_of_guthix_portal"), "Enter")
        tick(6)

        assertEquals(5, match.hunted.charges)
        assertEquals(success, match.hunted.house != null)
        assertEquals(success, hunted.unseen)
        assertTrue(match.hunted.house != "fist_of_guthix_house_4")
        assertTrue(hunted.tile !in Areas["fist_of_guthix_house_4"])

        hunted.objectOption(GameObjects.find(Tile(1667, 5704), "fist_of_guthix_portal"), "Enter")
        tick(6)
        assertEquals(5, match.hunted.charges)
    }

    @Test
    fun `Tele-orb leads to the centre once`() {
        val waiting = lobbyPlayer("waiting")
        waiting.enter()
        waiting.itemOption("Teleport", "tele_orb")
        tick(5)
        assertTrue(waiting.containsMessage("You should save it for when you really need it."))
        waiting.objectOption(GameObjects.find(Tile(1654, 5600), "fist_of_guthix_lobby_passageway"), "Go-through")
        tick(3)

        val match = hunt()
        val hunted = match.hunted.player
        hunted.itemOption("Teleport", "tele_orb")
        tick(5)

        assertTrue(hunted.tile in Areas["fist_of_guthix_centre"])
        assertFalse(hunted.inventory.contains("tele_orb"))
    }

    @Test
    fun `Client is told the role it needs to count minigame runes`() {
        val format = VariableDefinitions.get("minigame_format")!!

        assertEquals(2, format.values.toInt("fist_of_guthix_hunter"))
        assertEquals(3, format.values.toInt("fist_of_guthix"))
    }

    @Test
    fun `Spells use elemental and catalytic runes until the game is over`() {
        val match = hunt()
        val hunter = match.hunter.player

        assertTrue(hunter.removeSpellItems("wind_strike"))

        assertEquals(999, hunter.inventory.count("elemental_rune"))
        assertEquals(299, hunter.inventory.count("catalytic_rune"))

        match.round = 1
        match.ticks = 999
        tickIf { hunter.fogMatch != null }

        assertEquals("none", hunter["minigame_format", "none"])
    }

    @Test
    fun `Hunted can only cast defensive lunar spells`() {
        val match = hunt()
        val hunted = match.hunted.player
        assertFalse(hunted.removeSpellItems("wind_strike"))
        assertTrue(match.hunter.player.removeSpellItems("wind_strike"))
        assertFalse(match.hunter.player.removeSpellItems("low_level_alchemy"))
        assertTrue(match.hunter.player.containsMessage("You are not here to do this."))
        hunted["spellbook_config"] = 2
        assertTrue(FogRestrictions.canCast(hunted, "vengeance", false))
        assertFalse(FogRestrictions.canCast(hunted, "heal_other", false))
    }

    @Test
    fun `Player with the most charges wins tokens and rating`() {
        val match = hunt()
        val (first, second) = match.sides
        first.charges = 2000
        second.charges = 1000
        first.player["fist_of_guthix_rating"] = 50
        second.player["fist_of_guthix_rating"] = 50
        match.round = 1
        match.ticks = 999

        tick(10)

        for (side in match.sides) {
            assertNull(side.player.fogMatch)
            assertTrue(side.player.tile in Areas["fist_of_guthix_lobby"])
            assertFalse(side.player["in_pvp", false])
            assertEquals(0, side.player.inventory.count("elemental_rune"))
        }
        assertTrue(first.player.inventory.count("fist_of_guthix_token") > 1)
        assertEquals(1, second.player.inventory.count("fist_of_guthix_token"))
        assertTrue(first.player["fist_of_guthix_rating", 0] > 50)
        assertTrue(second.player["fist_of_guthix_rating", 0] < 50)
    }

    @ParameterizedTest
    @CsvSource("658,7", "602,7", "644,7", "510,6", "594,7", "606,7", "1767,12", "569,6", "549,6", "675,7")
    fun `Tokens match recorded games`(charges: Int, tokens: Int) {
        val match = hunt()
        val winner = match.sides.first()
        for (skill in Skill.all) {
            winner.player.experience.set(skill, 60000.0)
        }
        winner.charges = charges
        match.round = 1
        match.ticks = 999

        tick(10)

        assertEquals(tokens, winner.player.inventory.count("fist_of_guthix_token"))
        assertTrue(winner.player.containsMessage("Congratulations, you won!"))
    }

    @Test
    fun `Both lose a tie`() {
        val match = hunt()
        for (side in match.sides) {
            side.charges = 647
            side.player["fist_of_guthix_rating"] = 50
        }
        match.round = 1
        match.ticks = 999

        tick(10)

        for (side in match.sides) {
            assertEquals(1, side.player.inventory.count("fist_of_guthix_token"))
            assertEquals(48, side.player["fist_of_guthix_rating", 0])
        }
    }

    @ParameterizedTest
    @CsvSource("50,2", "1,1", "0,0")
    fun `Message shows the rating which was really lost`(rating: Int, lost: Int) {
        val match = hunt()
        val player = match.sides.first().player
        player["fist_of_guthix_rating"] = rating
        match.round = 1
        match.ticks = 999

        tick(10)

        assertEquals(rating - lost, player["fist_of_guthix_rating", 0])
        assertTrue(player.containsMessage("You have lost $lost rating and been awarded 1 Fist of Guthix token for good effort."))
    }

    @Test
    fun `Forfeiting through a tunnel gives the win to the opponent`() {
        val match = hunt()
        val hunter = match.hunter.player
        hunter.tele(1691, 5713)
        tick()

        hunter.objectOption(GameObjects.find(Tile(1691, 5714), "fist_of_guthix_forfeit_tunnel_right"), "Exit-through")
        tick(4)
        hunter.dialogueOption("line1")
        tick(2)

        assertTrue(hunter.containsMessage("You forfeit and lose the game."))
        assertEquals(0, hunter.inventory.count("fist_of_guthix_token"))
        assertEquals(1, hunter["fist_of_guthix_forfeiter", 0])
        assertTrue(match.hunted.player.inventory.count("fist_of_guthix_token") > 0)
        assertTrue(hunter.tile in Areas["fist_of_guthix_lobby"])
    }

    @Test
    fun `Logging out forfeits and compensates those who weren't hunted yet`() {
        val match = hunt()
        val quitter = match.hunted.player
        val hunter = match.hunter

        Despawn.player(quitter)
        tick(2)

        assertEquals(500, hunter.charges)
        assertNull(hunter.player.fogMatch)
        assertTrue(quitter.tile in Areas["fist_of_guthix_lobby"])
        assertEquals(0, quitter.inventory.count("elemental_rune"))
    }

    @Test
    fun `Nobody forfeits when the server stops`() {
        val match = hunt()

        World.shutdown()

        assertFalse(World.stopping)
        for (side in match.sides) {
            val player = side.player
            assertNull(player.fogMatch)
            assertEquals(0, player["fist_of_guthix_forfeiter", 0])
            assertEquals(0, player["fist_of_guthix_rating", 0])
            assertFalse(player.containsMessage("You forfeit and lose the game."))
            assertEquals(0, player.inventory.count("fist_of_guthix_token"))
            assertEquals(0, player.inventory.count("elemental_rune"))
        }
    }

    @Test
    fun `Void familiars and rings of life don't work during a game`() {
        val match = hunt()
        val hunted = match.hunted.player
        hunted.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        hunted.levels.set(Skill.Summoning, 99)
        hunted.summonFamiliar(NPCDefinitions.get("void_shifter_familiar"), restart = false)
        tick(2)

        assertFalse(FamiliarSpecialMoves.instant.getValue("void_shifter_familiar").invoke(hunted))
        hunted.levels.set(Skill.Constitution, 50)
        tick(8)

        assertEquals("ring_of_life", hunted.equipped(EquipSlot.Ring).id)
        assertNotNull(hunted.fogMatch)
        assertTrue(hunted.tile in Areas["fist_of_guthix_arena"])
        assertEquals(0, hunted["fist_of_guthix_forfeiter", 0])
    }

    @Test
    fun `Rings of life aren't used up in the waiting room`() {
        val player = lobbyPlayer("player")
        player.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        player.enter()

        player.levels.set(Skill.Constitution, 50)
        tick(8)

        assertEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertTrue(player.tile in Areas["fist_of_guthix_waiting_room"])
    }

    @Test
    fun `Overloads wear off when a game starts`() {
        val first = lobbyPlayer("first")
        val second = lobbyPlayer("second")
        first["overload_refreshes_remaining"] = 20
        first.timers.start("overload")
        assertTrue(first.levels.get(Skill.Attack) > 99)
        first.enter()
        second.enter()
        tickIf(200) { first.fogMatch == null }
        first["god_mode"] = true

        tick(40)

        assertFalse(first.timers.contains("overload"))
        assertFalse(first.softTimers.contains("overload_hits"))
        assertEquals(99, first.levels.get(Skill.Attack))
        assertEquals(990, first.levels.get(Skill.Constitution))
    }

    @Test
    fun `Logging out of the waiting room stops waiting`() {
        val quitter = lobbyPlayer("quitter")
        quitter.enter()
        Despawn.player(quitter)
        val waiting = lobbyPlayer("waiting")
        waiting.enter()

        tick(100)

        assertNull(waiting.fogMatch)
        assertEquals(0, quitter.inventory.count("elemental_rune"))
    }

    @Test
    fun `Ammunition left in the arena is handed back`() {
        val match = hunt()
        val hunter = match.hunter.player
        FloorItems.add(centre, "rune_arrow", 7, owner = hunter)
        FloorItems.add(centre.add(1, 0), "rune_arrow", 3, owner = "somebody else")
        tick()
        assertEquals(hunter.name, FloorItems.first(centre, "rune_arrow").owner)
        match.round = 1
        match.ticks = 999

        tick(10)

        assertEquals(7, hunter.inventory.count("rune_arrow"))
        assertNotNull(FloorItems.firstOrNull(centre.add(1, 0), "rune_arrow"))
    }

    @Test
    fun `Supplies can't be kept in the price checker or a familiar`() {
        val player = lobbyPlayer("player")
        player.enter()
        player.inventory.moveAll(player.offer)
        player.beastOfBurden.add("elemental_rune", 10)

        player.objectOption(GameObjects.find(Tile(1654, 5600), "fist_of_guthix_lobby_passageway"), "Go-through")
        tick(3)

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertTrue(player.inventory.isEmpty())
        assertTrue(player.offer.isEmpty())
        assertTrue(player.beastOfBurden.isEmpty())
    }

    @Test
    fun `Food can't be brought in with the price checker`() {
        val player = lobbyPlayer("player")
        player.offer.add("shark")

        player.enter()

        assertFalse(player.tile in Areas["fist_of_guthix_waiting_room"])
    }

    @Test
    fun `Bandages only work during a game`() {
        val player = createPlayer(Tile(3221, 3218))
        player.levels.set(Skill.Constitution, 10)
        player.inventory.add("bandages_fist_of_guthix")

        player.itemOption("Heal", "bandages_fist_of_guthix")
        tick(2)

        assertEquals(1, player.inventory.count("bandages_fist_of_guthix"))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `Players dying as their opponent leaves return to the lobby`(hunted: Boolean) {
        val match = hunt()
        val dying = if (hunted) match.hunted.player else match.hunter.player
        val quitter = match.opponent(dying)
        dying.directHit(quitter, 990, "instant_kill")
        tick(2)
        assertTrue(dying.dead)

        Despawn.player(quitter)
        tick(10)

        assertFalse(dying.dead)
        assertNull(dying.fogMatch)
        assertTrue(dying.tile in Areas["fist_of_guthix_lobby"])
    }

    @Test
    fun `Dying in the waiting room is safe`() {
        val player = lobbyPlayer("player")
        player.inventory.add("rune_scimitar")
        player.enter()

        player.directHit(990, "instant_kill")
        tick(10)

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertEquals(1, player.inventory.count("rune_scimitar"))
        assertEquals(0, player.inventory.count("elemental_rune"))
    }
}
