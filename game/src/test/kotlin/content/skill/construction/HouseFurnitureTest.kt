package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import content.activity.shooting_star.ShootingStarHandler
import content.activity.shooting_star.StarLocationData
import content.skill.construction.HouseBedroom.Companion.canRestyle
import content.skill.construction.HouseFurniture.Companion.clockTime
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import dialogueContinue
import dialogueOption
import intEntry
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verifyOrder
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Approachable
import world.gregs.voidps.engine.entity.Operation
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.contains
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.sendScript
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseFurnitureTest : WorldTest() {

    @Test
    fun `Take an item from a larder`() {
        val player = createPlayer(emptyTile)
        val larder = createObject("oak_larder", emptyTile.addY(1))

        player.objectOption(larder, "Search")
        tick()
        player.dialogueOption("line3")

        assertEquals(1, player.inventory.count("egg"))
        assertTrue(player.containsMessage("You take an egg."))
    }

    @Test
    fun `Take an item from the second page of shelves`() {
        val player = createPlayer(emptyTile)
        val shelves = createObject("teak_shelves_2", emptyTile.addY(1))

        player.objectOption(shelves, "Search")
        tick()
        player.dialogueOption("line5")
        player.dialogueOption("line5")

        assertEquals(1, player.inventory.count("chefs_hat"))
    }

    @Test
    fun `Can't take items with a full inventory`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("coins")
        player.inventory.add("shark", 27)
        val store = createObject("tool_store_1", emptyTile.addY(1))

        player.objectOption(store, "Search")
        tick()
        player.dialogueOption("line2")

        assertEquals(0, player.inventory.count("hammer"))
        assertTrue(player.containsMessage("inventory space"))
    }

    @Test
    fun `Fill a beer glass from a barrel`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("beer_glass")
        val barrel = createObject("dragon_bitter_barrel", emptyTile.addY(1))

        player.itemOnObject(barrel, 0)
        tick()

        assertEquals(0, player.inventory.count("beer_glass"))
        assertEquals(1, player.inventory.count("dragon_bitter"))
    }

    @Test
    fun `Light a fireplace`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("tinderbox", "logs")
        val fireplace = createObject("clay_fireplace", emptyTile.addX(-1))

        player.objectOption(fireplace, "Light")
        tick()

        assertEquals(0, player.inventory.count("logs"))
        assertNotNull(GameObjects.findOrNull(fireplace.tile, "clay_fireplace_lit"))
        assertEquals(80.0, player.experience.get(Skill.Firemaking))
    }

    @Test
    fun `Can't light a fireplace in building mode`() {
        val player = createPlayer(emptyTile)
        player["house_build_mode"] = true
        player.inventory.add("tinderbox", "logs")
        val fireplace = createObject("clay_fireplace", emptyTile.addX(-1))

        player.objectOption(fireplace, "Light")
        tick()

        assertEquals(1, player.inventory.count("logs"))
        assertNull(GameObjects.findOrNull(fireplace.tile, "clay_fireplace_lit"))
    }

    @Test
    fun `Can't light a fireplace without logs`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("tinderbox")
        val fireplace = createObject("marble_fireplace", emptyTile.addX(-1))

        player.objectOption(fireplace, "Light")
        tick()

        assertNull(GameObjects.findOrNull(fireplace.tile, "marble_fireplace_lit"))
        assertEquals(0.0, player.experience.get(Skill.Firemaking))
    }

    @Test
    fun `Light torches with marrentill`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 30)
        player.inventory.add("tinderbox", "clean_marrentill")
        val torches = createObject("steel_torches", emptyTile.addY(1))

        player.objectOption(torches, "Light")
        tick()

        assertEquals(0, player.inventory.count("clean_marrentill"))
        assertNotNull(GameObjects.findOrNull(torches.tile, "steel_torches_lit"))
    }

    @Test
    fun `Can't light torches without marrentill`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 30)
        player.inventory.add("tinderbox")
        val torches = createObject("steel_candlesticks", emptyTile.addY(1))

        player.objectOption(torches, "Light")
        tick()

        assertNull(GameObjects.findOrNull(torches.tile, "steel_candlesticks_lit"))
    }

    @Test
    fun `Can't light torches without the firemaking level`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 29)
        player.inventory.add("tinderbox")
        val torches = createObject("gold_candlesticks", emptyTile.addY(1))

        player.objectOption(torches, "Light")
        tick()

        assertNull(GameObjects.findOrNull(torches.tile, "gold_candlesticks_lit"))
        assertTrue(player.containsMessage("Firemaking level of 30"))
    }

    @Test
    fun `Light incense burners with marrentill`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 30)
        player.inventory.add("tinderbox", "clean_marrentill")
        val burners = createObject("incense_burners", emptyTile.addY(1))

        player.itemOnObject(burners, 1)
        tick()

        assertEquals(0, player.inventory.count("clean_marrentill"))
        assertNotNull(GameObjects.findOrNull(burners.tile, "incense_burners_lit"))
    }

    @Test
    fun `Can't light incense burners without marrentill`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 30)
        player.inventory.add("tinderbox")
        val burners = createObject("mahogany_burners", emptyTile.addY(1))

        player.objectOption(burners, "Light")
        tick()

        assertNull(GameObjects.findOrNull(burners.tile, "mahogany_burners_lit"))
    }

    @Test
    fun `Incense burners burn out depending on firemaking level`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Firemaking, 50)
        player.inventory.add("tinderbox", "clean_marrentill")
        val burners = createObject("marble_burners", emptyTile.addY(1))

        player.objectOption(burners, "Light")
        tick()
        // 200 + level 50 + random 49
        tick(298)
        assertNotNull(GameObjects.findOrNull(burners.tile, "marble_burners_lit"))
        tick()

        assertNull(GameObjects.findOrNull(burners.tile, "marble_burners_lit"))
        assertNotNull(GameObjects.findOrNull(burners.tile, "marble_burners"))
    }

    @Test
    fun `Offer bones on a house altar`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bones")
        val altar = createObject("prayer_altar_teak_saradomin", emptyTile.addY(1))

        player.itemOnObject(altar, 0)
        tick(2)

        assertEquals(0, player.inventory.count("bones"))
        assertEquals(4.9, player.experience.get(Skill.Prayer))
    }

    @Test
    fun `Lit incense burners increase house altar experience`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bones")
        val altar = createObject("prayer_altar_marble_zamorak", emptyTile.addY(1))
        val zone = altar.tile.zone.tile
        createObject("marble_burners_lit", zone.add(7, 7))
        createObject("marble_burners_lit", zone.add(6, 7))

        player.itemOnObject(altar, 0)
        tick(2)

        assertEquals(13.5, player.experience.get(Skill.Prayer))
    }

    @Test
    fun `Fill a bucket from a pump and tub`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bucket")
        val pump = createObject("pump_and_tub", emptyTile.addX(-1))

        player.itemOnObject(pump, 0)
        tick(2)

        assertEquals(1, player.inventory.count("bucket_of_water"))
    }

    @Test
    fun `Read a clock`() {
        val player = createPlayer(emptyTile)
        val clock = createObject("oak_clock", emptyTile.addY(1))

        player.objectOption(clock, "Read")
        tick()

        assertTrue(player.containsMessage("Rune"))
    }

    @Test
    fun `Clock time rounds to the nearest five minutes`() {
        assertEquals("It's Rune o'clock.", clockTime(1))
        assertEquals("It's a quarter past Rune.", clockTime(15))
        assertEquals("It's half past Rune.", clockTime(32))
        assertEquals("It's twenty to Rune.", clockTime(39))
        assertEquals("It's five to Rune.", clockTime(55))
        assertEquals("It's Rune o'clock.", clockTime(58))
    }

    @Test
    fun `Change clothes at a wardrobe`() {
        val player = createPlayer(emptyTile)
        val wardrobe = createObject("oak_wardrobe", emptyTile.addY(1))

        player.objectOption(wardrobe, "Change-clothes")
        tick()
        player.dialogueOption("line1")
        tick(2)

        assertTrue(player.hasOpen("thessalias_makeovers"))
    }

    @Test
    fun `Can't change clothes wearing armour`() {
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Chest.index, "bronze_platebody")
        val wardrobe = createObject("teak_drawers", emptyTile.addY(1))

        player.objectOption(wardrobe, "Change-clothes")
        tick()
        player.dialogueOption("line1")
        tick(2)

        assertFalse(player.hasOpen("thessalias_makeovers"))
    }

    @Test
    fun `Change shoes with a shoe box`() {
        val player = createPlayer(emptyTile)
        val box = createObject("shoe_box", emptyTile.addY(1))

        player.objectOption(box, "Change-clothes")
        tick(3)

        assertTrue(player.hasOpen("yrsas_shoe_store"))
    }

    @Test
    fun `Change hairstyle at a dresser`() {
        val player = createPlayer(emptyTile)
        val dresser = createObject("gilded_dresser", emptyTile.addY(1))

        player.objectOption(dresser, "Preen")
        tick(3)

        assertTrue(player.hasOpen("hairdressers_salon"))
    }

    @Test
    fun `Confirming a makeover in a house doesn't talk to the shopkeeper`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val dresser = createObject("oak_dresser", emptyTile.addY(1))
        player.objectOption(dresser, "Preen")
        tick(3)

        player.interfaceOption("hairdressers_salon", "confirm", "Confirm")
        tick()

        assertFalse(player.hasOpen("hairdressers_salon"))
        assertNull(player.dialogue)
    }

    @Test
    fun `Talk to a mounted head`() {
        val player = createPlayer(emptyTile)
        val head = createObject("kbd_heads_trophy", emptyTile.addY(1))

        player.objectOption(head, "Talk-to")
        tick()

        assertNotNull(player.dialogue)
    }

    @Test
    fun `Teleport with a mounted amulet of glory`() {
        val player = createPlayer(emptyTile)
        val glory = createObject("amulet_of_glory_mounted", emptyTile.addY(1))

        player.objectOption(glory, "Rub")
        tick()
        player.dialogueOption("line1")
        tick(5)

        assertTrue(player.tile in Areas["edgeville_teleport"])
    }

    @Test
    fun `Ringing a bell-pull without a servant`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val bell = createObject("posh_bell_pull", emptyTile.addY(1))

        player.objectOption(bell, "Ring")
        tick()

        assertTrue(player.containsMessage("no servant"))
    }

    @Test
    fun `Build up the statue of Dahmaroc with pairs of replica pieces`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val plinth = createObject("dahmaroc_statue_plinth", emptyTile.addY(1))
        player.inventory.add("replica_statue_piece_agility")

        player.itemOnObject(plinth, 0)
        tick(2)
        assertEquals(0, player["dahmaroc_statue", 0])

        player.inventory.add("replica_statue_piece")
        player.itemOnObject(plinth, 0)
        tick(2)
        assertEquals(1, player["dahmaroc_statue", 0])
        assertTrue(player.inventory.isEmpty())

        player["dahmaroc_statue"] = 14
        player.inventory.add("replica_statue_piece_hunter")
        player.inventory.add("replica_statue_piece_15")
        player.itemOnObject(GameObjects.find(emptyTile.addY(1), "dahmaroc_statue_1"), 1)
        tick(2)
        assertNotNull(GameObjects.findOrNull(emptyTile.addY(1), "dahmaroc_statue_15"))
        assertTrue(player.containsMessage("You add a section to the statue."))
        assertTrue(player.dialogue!!.startsWith("dialogue_message"))
    }

    @Test
    fun `Make teleport tablets at a lectern`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Magic, 25)
        player.inventory.add("soft_clay", 2)
        player.inventory.add("law_rune", 2)
        player.inventory.add("air_rune", 6)
        player.inventory.add("fire_rune", 2)
        val lectern = createObject("oak_lectern", emptyTile.addY(1))

        player.objectOption(lectern, "Study")
        tickIf { !player.hasOpen("teleport_tablets") }
        assertEquals(1, player.get<Int>("house_lectern_tier"))
        player.interfaceOption("teleport_tablets", "varrock_teleport", "Make-All")
        tick(8)

        assertEquals(2, player.inventory.count("varrock_teleport"))
        assertEquals(0, player.inventory.count("soft_clay"))
        assertEquals(0, player.inventory.count("law_rune"))
        assertEquals(70.0, player.experience.get(Skill.Magic))
    }

    @Test
    fun `Can't make tablets a lectern doesn't support`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("soft_clay")
        player.inventory.add("law_rune", 10)
        player.inventory.add("earth_rune", 10)
        player.inventory.add("air_rune", 10)
        val lectern = createObject("demon_lectern", emptyTile.addY(1))

        player.objectOption(lectern, "Study")
        tickIf { !player.hasOpen("teleport_tablets") }
        player.interfaceOption("teleport_tablets", "teleport_to_house", "Make")
        tick()

        assertEquals(0, player.inventory.count("teleport_to_house"))
        assertEquals(1, player.inventory.count("soft_clay"))
    }

    @Test
    fun `Can't make tablets without runes`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Magic, 99)
        player.inventory.add("soft_clay")
        val lectern = createObject("mahogany_demon_lectern", emptyTile.addY(1))

        player.objectOption(lectern, "Study")
        tickIf { !player.hasOpen("teleport_tablets") }
        player.interfaceOption("teleport_tablets", "bones_to_peaches", "Make")
        tick()

        assertEquals(0, player.inventory.count("bones_to_peaches"))
        assertEquals(1, player.inventory.count("soft_clay"))
    }

    @Test
    fun `Look for shooting stars through a telescope`() {
        val player = createPlayer(emptyTile)
        val telescope = createObject("mahogany_telescope", emptyTile.addY(1))
        ShootingStarHandler.nextLocation = StarLocationData.CRAFTING_GUILD
        ShootingStarHandler.nextTier = 4
        ShootingStarHandler.nextStarTick = GameLoop.tick + 1000

        player.objectOption(telescope, "Observe")
        tickIf { !player.hasOpen("star_telescope_meteor") }
        ShootingStarHandler.nextLocation = null

        assertTrue(player.dialogue!!.startsWith("dialogue_message"))
        assertTrue(player.hasOpen("star_telescope_meteor"))
    }

    @Test
    fun `Make clockwork at a clockmaker's bench`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 10)
        player.inventory.add("steel_bar", 2)
        val bench = createObject("crafting_table_2", emptyTile.addY(1))

        player.objectOption(bench, "Craft")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")

        assertEquals(1, player.inventory.count("clockwork"))
        assertEquals(15.0, player.experience.get(Skill.Crafting))
    }

    @Test
    fun `Make a clockwork cat on the best crafting table`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 85)
        player.inventory.add("clockwork")
        player.inventory.add("plank")
        val bench = createObject("crafting_table_4", emptyTile.addY(1))

        player.objectOption(bench, "Craft")
        tickIf { player.dialogue == null }
        player.dialogueOption("line5") // More...
        player.dialogueOption("line2") // Clockwork toy
        player.dialogueOption("line4")

        assertEquals(1, player.inventory.count("clockwork_cat"))
        assertEquals(15.0, player.experience.get(Skill.Crafting))
    }

    @Test
    fun `Paint a family crest on a helmet`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 38)
        player["heraldry_crest"] = 16
        player.inventory.add("steel_full_helm")
        val stand = createObject("pluming_stand", emptyTile.addY(1))

        player.objectOption(stand, "Make-helmet")
        tickIf { !player.inventory.contains("steel_heraldic_helm_zamorak") }

        assertEquals(0, player.inventory.count("steel_full_helm"))
    }

    @Test
    fun `Pick which item to paint on a better heraldry stand`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 43)
        player["heraldry_crest"] = 1
        player.inventory.add("rune_full_helm")
        player.inventory.add("steel_kiteshield")
        val easel = createObject("banner_easel", emptyTile.addY(1))

        player.objectOption(easel, "Use")
        tickIf { player.dialogue == null }
        player.dialogueOption("line2")

        assertEquals(1, player.inventory.count("steel_kiteshield_arrav"))
        assertEquals(1, player.inventory.count("rune_full_helm"))
    }

    @Test
    fun `Can't paint shields on a pluming stand`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 99)
        player["heraldry_crest"] = 1
        player.inventory.add("steel_kiteshield")
        val stand = createObject("pluming_stand", emptyTile.addY(1))

        player.objectOption(stand, "Make-helmet")
        tick(2)

        assertEquals(1, player.inventory.count("steel_kiteshield"))
    }

    @Test
    fun `Can't paint without a family crest`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Crafting, 99)
        player.inventory.add("plank", "bolt_of_cloth")
        val easel = createObject("banner_easel", emptyTile.addY(1))

        player.objectOption(easel, "Use")
        tickIf { player.dialogue == null }

        assertEquals(1, player.inventory.count("plank"))
    }

    @Test
    fun `Store a pet in a pet house`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("pet_cat")
        val house = createObject("oak_pet_house", emptyTile.addY(1))

        player.objectOption(house, "Store")
        tickIf { !player.hasOpen("pet_house") }
        player.interfaceOption("pet_house_side", "inventory", "Store-1", item = Item("pet_cat"), slot = 0)
        tick()

        assertEquals(0, player.inventory.count("pet_cat"))
        assertEquals(1, player.inventories.inventory("pet_house").count("pet_cat"))

        player.closeMenu()

        assertFalse(player.hasOpen("pet_house_side"))
        assertTrue(player.hasOpen("inventory"))
    }

    @Test
    fun `Pet houses only hold so many grown pets`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("pet_kitten")
        player.inventory.add("pet_cat_2")
        player.inventories.inventory("pet_house").add("pet_cat", 2)
        val house = createObject("oak_pet_house", emptyTile.addY(1))
        player.objectOption(house, "Store")
        tickIf { !player.hasOpen("pet_house") }

        player.interfaceOption("pet_house_side", "inventory", "Store-1", item = Item("pet_kitten"), slot = 0)
        tick()
        assertEquals(1, player.inventory.count("pet_kitten"))
        player.interfaceOption("pet_house_side", "inventory", "Store-1", item = Item("pet_cat_2"), slot = 1)
        tick()
        assertEquals(0, player.inventory.count("pet_cat_2"))

        player.inventory.add("pet_cat_2")
        player.interfaceOption("pet_house_side", "inventory", "Store-1", item = Item("pet_cat_2"), slot = 1)
        tick()
        assertEquals(1, player.inventory.count("pet_cat_2"))
        assertTrue(player.containsMessage("full"))
    }

    @Test
    fun `Oak cape racks don't hold capes of accomplishment`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("attack_cape")
        player.inventory.add("fire_cape")
        val rack = createObject("oak_cape_rack", emptyTile.addX(1))

        player.objectOption(rack, "Search")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_costume_room")
        }
        player.interfaceOption("poh_costume_room", "select_3", "Select")
        player.interfaceOption("poh_costume_room", "select_6", "Select")
        tick()

        assertEquals(1, player.inventory.count("attack_cape"))
        assertEquals(0, player.inventory.count("fire_cape"))
        assertTrue(player.containsMessage("can't hold any more"))
    }

    @Test
    fun `Take a pet from a pet house`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventories.inventory("pet_house").add("pet_kitten")
        val house = createObject("teak_pet_house", emptyTile.addY(1))

        player.objectOption(house, "Store")
        tickIf { !player.hasOpen("pet_house") }
        player.interfaceOption("pet_house", "items", "Take", item = Item("pet_kitten"), slot = 0)
        tick()

        assertEquals(1, player.inventory.count("pet_kitten"))
        assertEquals(0, player.inventories.inventory("pet_house").count("pet_kitten"))
    }

    @Test
    fun `Feed all fills the hunger of the following pet`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.pet = createNPC("pet_cat_baby", emptyTile)
        player["pet_active_item"] = "pet_kitten"
        player["pet_cat_hunger"] = 5000
        player["pet_cat_warn"] = 1
        val feeder = createObject("oak_pet_feeder", emptyTile.addY(1))

        player.objectOption(feeder, "Feed-all")
        tickIf { player.get("pet_cat_hunger", 0) != 0 }

        assertEquals(0, player["pet_cat_hunger", 0])
        assertEquals(0, player["pet_cat_warn", 0])
    }

    @Test
    fun `Pet feeders ignore players without a following pet`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventories.inventory("pet_house").add("pet_kitten")
        player["pet_cat_hunger"] = 5000
        val feeder = createObject("oak_pet_feeder", emptyTile.addY(1))

        player.objectOption(feeder, "Feed-all")
        tick(2)

        assertEquals(5000, player["pet_cat_hunger", 0])
        assertTrue(player.containsMessage("no pets with you"))
    }

    @Test
    fun `Throw darts at a dartboard`() {
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Weapon.index, "bronze_dart", 10)
        val board = createObject("dartboard", emptyTile.addY(1))

        player.objectOption(board, "Throw-at")
        tickIf { player["ranging_shots", 0] == 0 }

        assertEquals(9, player.equipment.count("bronze_dart"))
        assertTrue(player.hasOpen("poh_ranging"))
        assertEquals(1, player["ranging_shots", 0])
    }

    @Test
    fun `Can't shoot at an archery target without a bow`() {
        val player = createPlayer(emptyTile)
        val target = createObject("house_archery_target", emptyTile.addY(1))

        player.objectOption(target, "Shoot-at")
        tickIf { !player.containsMessage("must have a bow equipped") }
    }

    @Test
    fun `Owner adds prize money to the prize chest`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("coins", 30000)
        val chest = createObject("oak_prize_chest", emptyTile.addY(1))

        player.objectOption(chest, "Open")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        player.intEntry(10000)
        tick()

        assertEquals(10000, player["house_prize_money", 0])
        assertEquals(20000, player.inventory.count("coins"))
    }

    @Test
    fun `Every furniture option has an interaction`() {
        val missing = mutableListOf<String>()
        for (row in Tables.get("house_furniture").rows()) {
            for (id in Tables.objList("house_furniture.${row.rowId}.objects")) {
                val options = ObjectDefinitions.get(id).options ?: continue
                for (option in options.filterNotNull()) {
                    if (option == "Examine" || option == "Remove") {
                        continue
                    }
                    val key = "$option:$id"
                    if (!Operation.playerObject.containsKey(key) && !Operation.playerObject.containsKey("$option:*") && !Approachable.playerObject.containsKey(key)) {
                        missing.add("$option:$id")
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), missing.toString())
    }

    @Test
    fun `Scrying pool views a location unseen until the message is continued`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val observer = createPlayer(emptyTile)
        val pool = createObject("scrying_pool", emptyTile.addX(1))

        player.objectOption(pool, "Scry")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            player.dialogue == null
        }
        player.dialogueOption("line1")
        tickIf { !player.hasOpen("poh_scrying_pool") }
        val back = player.get<Tile>("scrying_return")!!

        assertTrue(player.appearance.hidden)
        assertTrue(player.contains("house_owner"))
        assertTrue(player.tile != back)
        assertFalse(observer.appearance.hidden)

        player.dialogueContinue()
        tick(2)

        assertFalse(player.appearance.hidden)
        assertFalse(player.hasOpen("poh_scrying_pool"))
        assertEquals(back, player.tile)
    }

    @Test
    fun `Walking while scrying returns the player`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val pool = createObject("scrying_pool", emptyTile.addX(1))

        player.objectOption(pool, "Scry")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            player.dialogue == null
        }
        player.dialogueOption("line1")
        tickIf { !player.hasOpen("poh_scrying_pool") }
        val back = player.get<Tile>("scrying_return")!!

        player.walk(back)
        tick(2)

        assertFalse(player.appearance.hidden)
        assertFalse(player.hasOpen("poh_scrying_pool"))
        assertEquals(back, player.tile)
    }

    @Test
    fun `Can't scry with a follower`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.follower = createNPC("spirit_wolf_familiar", emptyTile.addY(2))
        val pool = createObject("scrying_pool", emptyTile.addX(1))

        player.objectOption(pool, "Scry")
        tickIf { !player.containsMessage("cannot scry while you have a follower") }
    }

    @Test
    fun `Bookcase shows books unlocked by completed quests`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player["dwarf_cannon"] = "completed"
        val book = "instruction_manual"
        val bookcase = createObject("oak_bookcase", emptyTile.addX(1))

        player.objectOption(bookcase, "Search")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_bookcase")
        }
        val books: List<String> = player["house_books_1", emptyList()]
        assertTrue(book in books)
        assertFalse("the_shield_of_arrav_book" in books)
        // Books without a quest are always unlocked
        assertTrue("construction_guide" in books)

        player.interfaceOption("poh_bookcase", "books", "Take", item = Item(book), slot = 3)
        tick()

        assertEquals(1, player.inventory.count(book))
    }

    @Test
    fun `Store and take an item from a magic wardrobe`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("skeletal_helm", "skeletal_top", "skeletal_bottoms", "skeletal_gloves", "skeletal_boots")
        val wardrobe = createObject("oak_magic_wardrobe", emptyTile.addX(1))

        player.objectOption(wardrobe, "Open")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_costume_room")
        }
        val row = 4 // Skeletal armour
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(0, player.inventory.count("skeletal_helm") + player.inventory.count("skeletal_boots"))
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(1, player.inventory.count("skeletal_helm"))
        assertEquals(1, player.inventory.count("skeletal_boots"))
    }

    @Test
    fun `Magic wardrobe needs the full set to store`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("skeletal_helm")
        val wardrobe = createObject("oak_magic_wardrobe", emptyTile.addX(1))

        player.objectOption(wardrobe, "Open")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_costume_room")
        }
        val row = 4 // Skeletal armour
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(1, player.inventory.count("skeletal_helm"))
    }

    @Test
    fun `Trail rewards stored in a better chest can still be taken but not added to`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.addVarbit("poh_costume_room_treasure_trail_3_inv", "robin_hood_hat_poh")
        player.inventory.add("robin_hood_hat")
        val chest = createObject("oak_treasure_chest", emptyTile.addX(1))
        player.objectOption(chest, "Open")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            player.dialogue == null
        }
        player.dialogueOption("line2")
        tickIf { !player.hasOpen("poh_costume_room") }
        assertEquals("treasure_trail_3", player.get<String>("house_costume_storage"))

        player.interfaceOption("poh_costume_room", "select_9", "Select")
        tick()
        assertEquals(2, player.inventory.count("robin_hood_hat"))
        player.interfaceOption("poh_costume_room", "select_9", "Select")
        tick()
        assertEquals(2, player.inventory.count("robin_hood_hat"))
    }

    @Test
    fun `Treasure chest asks which level of treasure trail reward to take`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val chest = createObject("teak_treasure_chest", emptyTile.addX(1))

        player.objectOption(chest, "Open")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            player.dialogue == null
        }
        player.dialogueOption("line2")
        tickIf { !player.hasOpen("poh_costume_room") }

        assertEquals("treasure_trail_2", player.get<String>("house_costume_storage"))
    }

    @Test
    fun `Cape rack pages through more capes than fit on the interface`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("summoning_cape")
        val rack = createObject("marble_cape_rack", emptyTile.addX(1))

        player.objectOption(rack, "Search")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_costume_room")
        }
        player.interfaceOption("poh_costume_room", "select_30", "Select")
        tick()
        val row = 1 // First cape on the second page
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(0, player.inventory.count("summoning_cape"))
    }

    @Test
    fun `Store and take a holiday item from a toy box`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("snow_globe")
        val box = createObject("oak_toy_box", emptyTile.addX(1))

        player.objectOption(box, "Open")
        tickIf {
            player["house_owner"] = player.accountName // Walking up to the furniture leaves the house
            !player.hasOpen("poh_costume_room")
        }
        val row = 29 // Snow globe is the last item on the first page
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(0, player.inventory.count("snow_globe"))
        assertTrue(player.containsVarbit("poh_toy_box", "snow_globe"))
        player.interfaceOption("poh_costume_room", "select_$row", "Select")
        tick()

        assertEquals(1, player.inventory.count("snow_globe"))
        assertFalse(player.containsVarbit("poh_toy_box", "snow_globe"))
    }

    @Test
    fun `Hangman guesses a letter straight away`() {
        val player = createPlayer(emptyTile)
        val game = createObject("hangman_game", emptyTile.addY(1))

        player.objectOption(game, "Activate")
        tickIf { player.get<NPC>("hangman_npc") == null }
        tick(2)
        val gallows = player.get<NPC>("hangman_npc")!!
        assertTrue(player.containsMessage("You activate the hangman game."))
        assertNotNull(GameObjects.findOrNull(game.tile, "invisible_seat"))
        player["hangman_word"] = "WIZARD"
        player["hangman_guessed"] = ""
        player["hangman_wrong"] = 0

        player.npcOption(gallows, "Guess-letter")
        tickIf { !player.hasOpen("poh_hangman") }
        player.interfaceOption("poh_hangman", "q", "Select")
        tick(2)

        assertEquals("Q", player.get<String>("hangman_guessed"))
        assertEquals(1, player.get<Int>("hangman_wrong"))
        assertEquals("poh_hangman_armour2", gallows.transformId)
        assertFalse(player.hasOpen("poh_hangman"))
        assertTrue(player.containsMessage("Hangman word: ______"))

        player.npcOption(gallows, "Banish")
        tick(3)
    }

    @Test
    fun `Hangman final guess of the missing letters wins`() {
        val player = createPlayer(emptyTile)
        val game = createObject("hangman_game", emptyTile.addY(1))
        player.objectOption(game, "Activate")
        tickIf { player.get<NPC>("hangman_npc") == null }
        tick(2)
        val gallows = player.get<NPC>("hangman_npc")!!
        player["hangman_word"] = "WIZARD"
        player["hangman_guessed"] = "WIARD"

        player.npcOption(gallows, "Guess-letter")
        tickIf { !player.hasOpen("poh_hangman") }
        player.interfaceOption("poh_hangman", "guess", "Guess")
        player.interfaceOption("poh_hangman", "x", "Select")
        player.interfaceOption("poh_hangman", "guess", "Guess")
        tick(3)
        assertTrue(player.contains("hangman_word"))
        assertTrue(player.containsMessage("guessed wrongly").not())

        player.npcOption(gallows, "Guess-letter")
        tickIf { !player.hasOpen("poh_hangman") }
        player.interfaceOption("poh_hangman", "guess", "Guess")
        player.interfaceOption("poh_hangman", "z", "Select")
        player.interfaceOption("poh_hangman", "guess", "Guess")
        tick(3)

        assertFalse(player.contains("hangman_word"))
        assertTrue(player.containsMessage("is the winner!"))

        player.npcOption(gallows, "Banish")
        tick(3)
    }

    @Test
    fun `Banishing hangman puts the game back`() {
        val player = createPlayer(emptyTile)
        val game = createObject("hangman_game", emptyTile.addY(1))
        player.objectOption(game, "Activate")
        tickIf { player.get<NPC>("hangman_npc") == null }
        tick(2)
        val gallows = player.get<NPC>("hangman_npc")!!

        player.npcOption(gallows, "Banish")
        tick(3)

        assertNotNull(GameObjects.findOrNull(game.tile, "hangman_game"))
        assertNull(player.get<NPC>("hangman_npc"))
    }

    @Test
    fun `Attack stone cracks and shatters after enough damage`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int) = until - 1
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Strength, 99)
        player.experience.set(Skill.Strength, 0.0)
        val tile = emptyTile.addY(1)
        val stone = createObject("clay_attack_stone", tile)

        player.objectOption(stone, "Set-up")
        tickIf { NPCs.findOrNull(tile, "poh_tbt_limestone_000") == null }
        val npc = NPCs.find(tile, "poh_tbt_limestone_000")
        var hits = 0
        while (NPCs.at(tile).any { it.id.startsWith("poh_tbt_limestone_") } && hits++ < 400) {
            player.npcOption(npc, "Hit")
            tick(3)
        }

        assertTrue(hits < 400)
        assertNotNull(GameObjects.findOrNull(tile, "clay_attack_stone"))
        assertEquals(100.0, player.experience.get(Skill.Strength) + player.experience.get(Skill.Attack) + player.experience.get(Skill.Defence), 0.5)
    }

    @Test
    fun `Can't set up games in building mode`() {
        val player = createPlayer(emptyTile)
        player["house_build_mode"] = true

        for ((id, text) in listOf(
            "clay_attack_stone" to "an attack stone",
            "elemental_balance_1" to "an elemental balance",
            "treasure_hunt" to "summon the fairy",
        )) {
            val obj = createObject(id, emptyTile.addY(1))
            player.objectOption(obj, if (id.endsWith("stone")) "Set-up" else "Activate")
            tickIf { !player.containsMessage(text) }
        }
    }

    @Test
    fun `Summon and banish a jester`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val jester = createObject("jester", emptyTile.addY(1))

        player.objectOption(jester, "Activate")
        tickIf { player.get<NPC>("house_jester") == null }
        val npc = player.get<NPC>("house_jester")!!
        assertEquals("poh_mimic", npc.id)
        assertNotNull(GameObjects.findOrNull(jester.tile, "jester_active"))

        player.tele(npc.tile.addY(-1))
        player["house_owner"] = player.accountName // Moving leaves the house
        player.npcOption(npc, "Banish")
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line1")
        tick(2)

        assertNotNull(GameObjects.findOrNull(jester.tile, "jester"))
        assertTrue(NPCs.at(npc.tile).none { it.id == "poh_mimic" })
    }

    @Test
    fun `Copying the jester scores a point`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val jester = createObject("jester", emptyTile.addY(1))

        player.objectOption(jester, "Activate")
        tickIf { player["jester_state", ""] != "copy" }
        val sequence: List<String> = player["jester_sequence", emptyList()]
        player["house_owner"] = player.accountName // Walking up to the jester leaves the house
        player.open("emotes")
        for (emote in sequence) {
            val component = InterfaceDefinitions.getComponent("emotes", emote)!!
            player.interfaceOption("emotes", emote, component.options!!.first { it != null }!!)
            tick()
            // Copies count once the emote has finished playing
            tickIf { player.suspension != null }
        }

        assertEquals(1, player["jester_score", 0])
        tickIf { player["jester_state", ""] != "demo" }
        assertEquals(2, player.get<List<String>>("jester_sequence")!!.size)
    }

    @Test
    fun `Elemental balance sphere is summoned and banished`() {
        val player = createPlayer(emptyTile)
        val tile = emptyTile.addY(1)
        val balance = createObject("elemental_balance_1", tile)

        player.objectOption(balance, "Activate")
        tickIf { NPCs.findOrNull(tile, "poh_elemental_balance_1") == null }
        val sphere = NPCs.find(tile, "poh_elemental_balance_1")

        player.npcOption(sphere, "Banish")
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick(5)

        assertNull(NPCs.findOrNull(tile, "poh_elemental_balance_1"))
        assertNotNull(GameObjects.findOrNull(tile, "elemental_balance_1"))
    }

    @Test
    fun `Magic stone is inert without a hidden fairy`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("treasure_stone")

        player.itemOption("Feel", "treasure_stone")
        tick()

        assertTrue(player.containsMessage("The stone is inert"))
    }

    @Test
    fun `Weapons rack gives items without a message`() {
        val player = createPlayer(emptyTile)
        val rack = createObject("weapons_rack", emptyTile.addY(1))

        player.objectOption(rack, "Search")
        tickIf { player.dialogue == null }
        player.dialogueOption("line3")
        tick()

        assertEquals(1, player.inventory.count("wooden_sword"))
        assertFalse(player.containsMessage("You take"))
    }

    @Test
    fun `Crystal of power changes a staff's element`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("staff_of_air")
        player.inventory.add("mystic_air_staff")
        player.inventory.add("water_rune", 1000)
        val crystal = createObject("crystal_of_power", emptyTile.addY(1))

        player.itemOnObject(crystal, 0)
        tick(2)
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.count("staff_of_water"))

        player.itemOnObject(crystal, 1)
        tick(2)
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.count("mystic_water_staff"))
        assertEquals(0, player.inventory.count("water_rune"))
    }

    @Test
    fun `Crystal of power needs runes for a battlestaff`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("air_battlestaff")
        player.inventory.add("water_rune", 99)
        val crystal = createObject("crystal_of_power", emptyTile.addY(1))

        player.itemOnObject(crystal, 0)
        tick(2)
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.count("air_battlestaff"))
        assertEquals(99, player.inventory.count("water_rune"))
    }

    @Test
    fun `Hoop score board closes after a while without throwing`() {
        val player = createPlayer(emptyTile)
        val hoop = createObject("hoop_stick", emptyTile.addY(1))

        player.objectOption(hoop, "Hoop")
        tickIf { !player.hasOpen("poh_ranging") }
        tick(30)
        assertTrue(player.hasOpen("poh_ranging"))
        tick(30)

        assertFalse(player.hasOpen("poh_ranging"))
        assertEquals(0, player["ranging_shots", 0])
    }

    @Test
    fun `Hoop can be thrown again while on the stick`() {
        val player = createPlayer(emptyTile)
        val hoop = createObject("hoop_and_stick", emptyTile.addY(1))

        player.objectOption(hoop, "Hoop")
        tickIf { player["ranging_shots", 0] == 0 }

        assertEquals(1, player["ranging_shots", 0])
    }

    @Test
    fun `Hoop comes back off the stick after a throw`() {
        val player = createPlayer(emptyTile)
        val hoop = createObject("hoop_stick", emptyTile.addY(1))

        player.objectOption(hoop, "Hoop")
        tickIf { player["ranging_shots", 0] == 0 }
        assertNotNull(GameObjects.findOrNull(hoop.tile, "hoop_and_stick"))
        tick(5)

        assertNotNull(GameObjects.findOrNull(hoop.tile, "hoop_stick"))
    }

    @Test
    fun `Attack stone shows a hit`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Strength, 99)
        val tile = emptyTile.addY(1)
        val stone = createObject("clay_attack_stone", tile)
        player.objectOption(stone, "Set-up")
        tickIf { NPCs.findOrNull(tile, "poh_tbt_limestone_000") == null }
        tick(2)
        val npc = NPCs.find(tile, "poh_tbt_limestone_000")
        assertNull(GameObjects.findOrNull(tile, "clay_attack_stone"))

        player.npcOption(npc, "Hit")
        tickIf { npc.visuals.hits.splats.all { it == null } }

        assertEquals(1, npc.visuals.hits.splats.count { it != null })
    }

    @Test
    fun `Only one jester and only the owner can banish him`() {
        val owner = createPlayer(emptyTile)
        owner["house_owner"] = owner.accountName
        val guest = createPlayer(emptyTile.addX(2), "guest")
        guest["house_owner"] = owner.accountName
        val jester = createObject("jester", emptyTile.addY(1))
        val other = createObject("jester", emptyTile.addX(4).addY(1))

        guest.tele(jester.tile.addY(-1))
        guest["house_owner"] = owner.accountName // Moving leaves the house
        guest.objectOption(jester, "Activate")
        tickIf { owner.get<NPC>("house_jester") == null }
        guest.tele(other.tile.addY(-1))
        guest["house_owner"] = owner.accountName
        guest.objectOption(other, "Activate")
        tickIf { !guest.containsMessage("already a jester") }
        val npc = owner.get<NPC>("house_jester")!!
        assertNotNull(GameObjects.findOrNull(other.tile, "jester"))

        val third = createPlayer(emptyTile.addX(-2), "third")
        owner["house_owner"] = owner.accountName
        third.tele(npc.tile.addY(-1))
        third["house_owner"] = owner.accountName
        owner["house_owner"] = owner.accountName
        third.npcOption(npc, "Banish")
        tickIf { !third.containsMessage("Only the house owner") }

        assertNotNull(owner.get<NPC>("house_jester"))
    }

    @Test
    fun `Dressers only offer some hairstyles`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        val dresser = createObject("teak_dresser", emptyTile.addY(1))
        player.objectOption(dresser, "Preen")
        tick(3)
        player["house_owner"] = player.accountName
        val hair = player["makeover_hair", 0]

        player.interfaceOption("hairdressers_salon", "styles", slot = 8, optionIndex = 0)
        assertEquals(hair, player["makeover_hair", 0])
        assertTrue(player.containsMessage("better furniture"))

        player.interfaceOption("hairdressers_salon", "styles", slot = 6, optionIndex = 0)
        assertEquals(3, player["makeover_hair", 0])
    }

    @Test
    fun `Refused clothes are taken off of the preview`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player["house_dresser"] = "oak_drawers"
        player["makeover_top"] = 18
        player["makeover_arms"] = 26
        player["makeover_wrists"] = 33
        val client = mockk<Client>(relaxed = true)
        player.client = client
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt") {
            assertTrue(player.canRestyle("wrists"))
            assertFalse(player.canRestyle("top"))

            verifyOrder {
                client.sendScript(1514, listOf(1, 18, 2))
                client.sendScript(1514, listOf(1, 26, 3))
                client.sendScript(1514, listOf(1, 33, 4))
            }
        }
    }

    @Test
    fun `Guests can view the costume room but not take from it`() {
        val owner = createPlayer(emptyTile, "owner")
        owner["house_owner"] = owner.accountName
        owner.addVarbit("poh_costume_room_capes_inv", "fire_cape_poh")
        val guest = createPlayer(emptyTile, "guest")
        guest["house_owner"] = owner.accountName
        val rack = createObject("oak_cape_rack", emptyTile.addY(1))

        guest.objectOption(rack, "Search")
        tick(2)
        assertTrue(guest.hasOpen("poh_costume_room"))
        guest.interfaceOption("poh_costume_room", "select_3", "Select")
        tick()

        assertTrue(guest.inventory.isEmpty())
        assertTrue(guest.containsMessage("your own house"))
        assertTrue(owner.containsVarbit("poh_costume_room_capes_inv", "fire_cape_poh"))
    }

    @Test
    fun `Costume rooms need a bank pin`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player["bank_pin"] = "1234"
        val rack = createObject("oak_cape_rack", emptyTile.addY(1))

        player.objectOption(rack, "Search")
        tick(2)

        assertFalse(player.hasOpen("poh_costume_room"))
        assertTrue(player.hasOpen("bank_pin"))
    }

    @Test
    fun `Use a pet on a pet house to store it`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("pet_cat")
        val house = createObject("oak_pet_house", emptyTile.addY(1))

        player.itemOnObject(house, 0)
        tick(2)

        assertTrue(player.inventory.isEmpty())
        assertEquals(1, player.inventories.inventory("pet_house").count("pet_cat"))
    }

    @Test
    fun `Feed all feeds pets in the inventory`() {
        val player = createPlayer(emptyTile)
        player["house_owner"] = player.accountName
        player.inventory.add("pet_kitten")
        player["pet_cat_hunger"] = 5000
        val feeder = createObject("oak_pet_feeder", emptyTile.addY(1))

        player.objectOption(feeder, "Feed-all")
        tick(2)

        assertEquals(0, player["pet_cat_hunger", 0])
    }
}
