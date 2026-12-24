package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.entity.combat.hit.directHit
import content.entity.combat.killer
import content.entity.player.bank.bank
import content.skill.summoning.follower
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.colourOverlay
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIsNot
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NexBotsTest : WorldTest() {

    private val bank = Tile(2903, 5203)

    @BeforeEach
    fun setup() {
        val maps = get<MapDefinitions>()
        for (x in 2896..2936 step 8) {
            for (y in 5184..5216 step 8) {
                val zone = Zone(x shr 3, y shr 3, 0)
                maps.loadZone(zone, zone, 0)
            }
        }
    }

    @Test
    fun `No bots unless turned on`() {
        reload("false")
        createPlayer(bank)
        login(20)
        assertEquals(0, bots())
    }

    @Test
    fun `Bots fill the team and leave as players join`() {
        reload("true")
        login(20)
        assertEquals(0, bots())

        val first = createPlayer(bank, "first")
        login(60)
        assertEquals(7, bots())
        // Waiting for the player to climb down
        assertTrue(Players.none { it.isBot && it.tile in Areas["nex_chamber"] })

        first["god_mode"] = true
        first.tele(2912, 5196)
        login(40)
        assertEquals(7, Players.count { it.isBot && it.tile in Areas["nex_chamber"] })

        val second = createPlayer(bank.addX(1), "second")
        login(20)
        assertEquals(6, bots())

        first.tele(3200, 3200)
        second.tele(3200, 3200)
        login(20)
        assertEquals(6, bots())
        login(220)
        assertEquals(0, bots())
    }

    @Test
    fun `Bots climb down with a pack yak once a player has`() {
        val bot = bot(bank)
        val player = createPlayer(bank.addX(1))
        tick(20)
        assertTrue(bot.tile in Areas["zaros_chamber"])

        player.tele(2912, 5196)
        player["god_mode"] = true
        tick(20)

        assertTrue(bot.tile in Areas["nex_chamber"])
        assertEquals(30, bot.beastOfBurden.count)
        assertEquals(21, bot.beastOfBurden.count("saradomin_brew_4"))
    }

    @Test
    fun `Kills go to real players`() {
        val bot = bot(Tile(2914, 5210))
        val player = createPlayer(Tile(2914, 5212))
        val nex = NPCs.add("nex", Tile(2924, 5202))
        tick()
        nex["nex_phase"] = "zaros"
        nex.directHit(bot, 500)
        tick()
        assertNull(nex.killer)
        nex.directHit(player, 10)
        tick()
        assertEquals(player, nex.killer)
    }

    @Test
    fun `Nothing drops when only bots fought`() {
        val (bot, nex) = fight("zaros")
        nex.levels.set(Skill.Constitution, 10)
        nex.directHit(bot, 10)
        tick(20)
        assertTrue(Areas["nex_chamber"].toZones(0).all { FloorItems.at(it).flatten().isEmpty() })
    }

    @Test
    fun `Dead bots drop nothing and wait for the next kill`() {
        val (bot, nex) = fight("smoke")
        val player = createPlayer(Tile(2914, 5194))
        player["god_mode"] = true
        bot["god_mode"] = false
        bot.directHit(nex, 2000)
        assertTrue(AuditLog.logs.any { it.contains("NEX_BOT_DEATH\tsmoke") })
        tick(40)

        assertTrue(bot.tile in Areas["zaros_chamber"])
        assertTrue(Areas["nex_chamber"].toZones(0).all { FloorItems.at(it).flatten().isEmpty() })
        assertTrue(bot.inventory.contains("saradomin_brew_4"))
        NPCs.remove(nex)
        tick(30)
        assertTrue(bot.tile in Areas["nex_chamber"])
    }

    @Test
    fun `Bots stay off the walkways in the smoke phase`() {
        val (bot, _) = fight("smoke", Tile(2925, 5210))
        tick(8)
        assertFalse(bot.tile.x in 2924..2926 || bot.tile.y in 5202..5204)
    }

    @Test
    fun `Bots step off shadow traps`() {
        val (bot, nex) = fight("shadow")
        repeat(3) {
            CombatApi.attack(nex, bot, "nex:shadow_traps")
            val trap = bot.tile
            assertNotNull(GameObjects.findOrNull(trap, "nex_shadow_trap"))
            tick(5)
            assertNotEquals(trap, bot.tile)
        }
        assertFalse(hits(nex).containsKey("trap"))
    }

    @Test
    fun `Bots stop shooting while Nex siphons`() {
        val (bot, nex) = fight("blood")
        tickIf(20) { (bot.mode as? CombatMovement)?.target != nex }
        nex["nex_siphoning"] = true
        tick(3)
        assertIsNot<CombatMovement>(bot.mode)
    }

    @Test
    fun `Bots marked for sacrifice run away`() {
        val (bot, nex) = fight("blood", Tile(2919, 5203))
        bot.colourOverlay(0x643C0700, 0, 180)
        bot.softTimers.start("colour_overlay")
        tick(5)
        assertTrue(bot.tile.distanceTo(nex.tile.add(1, 1)) > 8)
    }

    @Test
    fun `Bots keep out of reach of containment`() {
        val (bot, nex) = fight("ice", Tile(2923, 5203))
        tick(4)
        assertTrue(bot.tile.distanceTo(nex.tile.add(1, 1)) > 2)
    }

    @Test
    fun `Bots free trapped players`() {
        fight("ice")
        val player = createPlayer(Tile(2914, 5210))
        player["god_mode"] = true
        player["nex_imprisoned"] = true
        for (tile in player.tile.toCuboid(1)) {
            if (tile != player.tile) {
                createObject("nex_prison_stalagmite", tile)
            }
        }
        tick(8)
        assertFalse(player["nex_imprisoned", false])
    }

    @Test
    fun `Bots standing too close spread out and stay there`() {
        val (first, nex) = fight("blood")
        nex["nex_siphoning"] = true
        val team = listOf(first, bot(Tile(2914, 5208)), bot(Tile(2914, 5208)))
        tick(3)
        for (bot in team) {
            bot.tele(2914, 5208)
        }
        tick(5)

        val tiles = team.map { it.tile }
        assertFalse(tiles.any { tile -> tiles.count { it.within(tile, 1) } > 1 }, "Too close $tiles")
        repeat(4) {
            tick()
            assertEquals(tiles, team.map { it.tile })
        }
    }

    @Test
    fun `Bots back away before Nex dies`() {
        val (bot, nex) = fight("zaros", Tile(2925, 5207))
        nex.levels.set(Skill.Constitution, 1000)
        tick(5)
        assertTrue(bot.tile.distanceTo(nex.tile.add(1, 1)) > 5)
    }

    @Test
    fun `Loadout command banks items and gives gear with a full pack yak`() {
        val admin = createPlayer(bank)
        admin.rights = PlayerRights.Admin
        runTest { Commands.call(admin, "master") }
        admin.inventory.add("coins", 5)
        admin.equipment.set(EquipSlot.Weapon.index, "abyssal_whip")

        // Same again when there's already a yak
        repeat(2) {
            runTest { Commands.call(admin, "nex_loadout") }
            tick(5)

            assertEquals(5, admin.bank.count("coins"))
            assertEquals(1, admin.bank.count("abyssal_whip"))
            assertEquals("chaotic_crossbow", admin.equipped(EquipSlot.Weapon).id)
            assertEquals(14, admin.inventory.count("saradomin_brew_4"))
            assertEquals("pack_yak_familiar", admin.follower?.id)
            assertEquals(30, admin.beastOfBurden.count)
        }
        assertEquals(1, admin.bank.count("chaotic_crossbow"))
        assertEquals(1, admin.inventory.count("pack_yak_pouch"))

        // Only what's missing is topped up
        admin.beastOfBurden.remove("saradomin_brew_4", 5)
        runTest { Commands.call(admin, "nex_loadout") }
        tick(5)
        assertEquals(21, admin.beastOfBurden.count("saradomin_brew_4"))
        assertEquals(9, admin.beastOfBurden.count("super_restore_4"))
    }

    @Test
    fun `Loadout command keeps items which can't be banked`() {
        val admin = createPlayer(bank)
        admin.rights = PlayerRights.Admin
        val item = ItemDefinitions.definitions.first { it.stringId.isNotEmpty() && it["unbankable", 0] == 1 }.stringId
        admin.inventory.add(item)

        runTest { Commands.call(admin, "nex_loadout") }
        tick(5)

        assertEquals(1, admin.inventory.count(item))
        assertTrue(admin.equipment.isEmpty())
    }

    private fun reload(enabled: String) {
        settings.setProperty("bots.boss.nex.enabled", enabled)
        SettingsReload.now()
    }

    /**
     * Bots log in at their own pace
     */
    private fun login(ticks: Int) = repeat(ticks) {
        tick()
        Thread.sleep(8)
    }

    private fun bots() = Players.count { it.isBot }

    private fun hits(nex: NPC): Map<String, Int> = nex["nex_bot_hits"] ?: emptyMap()

    private fun fight(phase: String, tile: Tile = Tile(2914, 5208)): Pair<Player, NPC> {
        val bot = bot(tile)
        bot["god_mode"] = true
        tick(3)
        val nex = NPCs.findOrNull(tile.regionLevel, "nex")!!
        nex.mode = EmptyMode
        nex["nex_phase"] = phase
        nex.start("nex_busy", 1000)
        bot.tele(tile)
        tick()
        return Pair(bot, nex)
    }

    private fun bot(tile: Tile): Player {
        val manager = scripts.filterIsInstance<BotCommands>().single().manager
        val allocation = BotSpawns.get("nex")
        val role = allocation.role("nex_ranger")!!
        val player = createPlayer(tile, "nex_bot_${Players.size}")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        bot.standIn = true
        BotProvisioner(manager::activity).provision(bot, role, allocation.config.starterItems)
        manager.add(bot)
        bot.pinned = role.activity
        manager.assign(bot, role.activity)
        player.running = true
        return player
    }
}
