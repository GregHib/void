package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.allocation.BotWeightedSpawn
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BotGameWorld
import content.bot.behaviour.action.BotJewelleryTeleport
import content.bot.behaviour.condition.BotInArea
import content.bot.behaviour.condition.BotInventorySetup
import content.entity.combat.target
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

/**
 * Clan Wars bots are given the same levels and kit as the old CombatTier/applyTier path gave them.
 * Expected values are a snapshot of applyTier, except multi-item slots which now use the best equippable undegraded item.
 */
class ClanWarsBotsTest : WorldTest() {

    private data class Expected(val role: String, val levels: String, val style: String, val equipment: String, val inventory: String)

    private val expected = listOf(
        Expected(
            "clan_wars_ffa_safe_zerker",
            levels = "Attack=60, Defence=45, Strength=80, Constitution=750, Prayer=95",
            style = "slash",
            equipment = "0:helm_of_neitiznotx1, 1:obsidian_capex1, 2:amulet_of_furyx1, 3:abyssal_whipx1, 4:fighter_torsox1, 7:rune_platelegsx1, 10:dragon_bootsx1, 12:berserker_ringx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, super_attack_4x1, super_strength_4x1, super_defence_4x1, dragon_dagger_p++x1, granite_maulx1, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_dharoker",
            levels = "Attack=70, Defence=70, Strength=70, Constitution=700, Prayer=95",
            style = "slash",
            equipment = "0:dharoks_helmx1, 1:obsidian_capex1, 3:dharoks_greataxex1, 4:dharoks_platebodyx1, 7:dharoks_platelegsx1, 10:dragon_bootsx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, super_attack_4x1, super_strength_4x1, super_defence_4x1, dwarven_rock_cakex1, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_ags_main",
            levels = "Attack=75, Defence=75, Strength=85, Constitution=850, Prayer=95",
            style = "slash",
            equipment = "0:helm_of_neitiznotx1, 1:obsidian_capex1, 2:amulet_of_furyx1, 3:armadyl_godswordx1, 4:bandos_chestplatex1, 7:bandos_tassetsx1, 10:bandos_bootsx1, 12:berserker_ringx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, saradomin_brew_4x1, saradomin_brew_4x1, overload_4x1, abyssal_whipx1, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_obby_pure",
            levels = "Strength=80, Constitution=700",
            style = "crush",
            equipment = "0:bearheadx1, 1:obsidian_capex1, 2:berserker_necklacex1, 3:tzhaar_ket_omx1, 4:iron_platebodyx1, 7:iron_platelegsx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_strength_4x1, super_strength_4x1, granite_maulx1, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_msb_pure",
            levels = "Constitution=700, Ranged=70, Prayer=95",
            style = "",
            equipment = "0:archer_helmx1, 1:avas_accumulatorx1, 3:magic_shortbowx1, 4:black_dragonhide_bodyx1, 7:black_dragonhide_chapsx1, 9:black_dragonhide_vambracesx1, 10:ranger_bootsx1, 13:rune_arrowx10000",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_ranging_potion_4x1, super_ranging_potion_4x1, rune_arrowx10000, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_karils_tank",
            levels = "Defence=70, Constitution=750, Ranged=75, Prayer=95",
            style = "",
            equipment = "0:karils_coifx1, 1:avas_accumulatorx1, 2:amulet_of_furyx1, 3:rune_crossbowx1, 4:karils_topx1, 7:karils_skirtx1, 9:black_dragonhide_vambracesx1, 10:ranger_bootsx1, 13:runite_boltsx10000",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, super_ranging_potion_4x1, super_ranging_potion_4x1, runite_boltsx10000, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_ancient_tank",
            levels = "Defence=70, Constitution=800, Prayer=95, Magic=94",
            style = "crush",
            equipment = "0:ahrims_hoodx1, 1:obsidian_capex1, 2:amulet_of_furyx1, 3:ancient_staffx1, 4:ahrims_robe_topx1, 5:zamoraks_book_of_chaosx1, 7:ahrims_robe_skirtx1, 10:infinity_bootsx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, saradomin_brew_4x1, saradomin_brew_4x1, super_restore_4x1, super_restore_4x1, super_magic_potion_4x1, super_magic_potion_4x1, blood_runex10000, death_runex10000, water_runex10000, chaos_runex10000, air_runex10000, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_safe_ancient_hybrid",
            levels = "Attack=75, Defence=70, Strength=80, Constitution=850, Ranged=75, Prayer=95, Magic=94",
            style = "crush",
            equipment = "0:ahrims_hoodx1, 1:obsidian_capex1, 2:amulet_of_furyx1, 3:ancient_staffx1, 4:ahrims_robe_topx1, 5:zamoraks_book_of_chaosx1, 7:ahrims_robe_skirtx1, 10:infinity_bootsx1, 12:berserker_ringx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, saradomin_brew_4x1, saradomin_brew_4x1, super_restore_4x1, super_restore_4x1, blood_runex10000, death_runex10000, water_runex10000, chaos_runex10000, air_runex10000, armadyl_godswordx1, dark_bowx1, dragon_arrowx50, games_necklace_6x1",
        ),
        Expected(
            "clan_wars_ffa_dangerous_melee",
            levels = "Attack=60, Defence=40, Strength=70, Constitution=700, Prayer=95, Magic=94",
            style = "slash",
            equipment = "0:helm_of_neitiznotx1, 1:obsidian_capex1, 2:amulet_of_glory_4x1, 3:abyssal_whipx1, 4:fighter_torsox1, 7:rune_platelegsx1, 10:dragon_bootsx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, super_attack_4x1, super_strength_4x1, super_defence_4x1, death_runex400, astral_runex400, earth_runex400, dragon_dagger_p++x1",
        ),
        Expected(
            "clan_wars_ffa_dangerous_ranged",
            levels = "Defence=40, Constitution=700, Ranged=70, Prayer=95",
            style = "",
            equipment = "0:archer_helmx1, 1:avas_accumulatorx1, 2:amulet_of_glory_4x1, 3:magic_shortbowx1, 4:black_dragonhide_bodyx1, 7:black_dragonhide_chapsx1, 9:black_dragonhide_vambracesx1, 10:snakeskin_bootsx1, 13:rune_arrowx10000",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_ranging_potion_4x1, super_ranging_potion_4x1, rune_arrowx10000",
        ),
        Expected(
            "clan_wars_ffa_dangerous_magic",
            levels = "Defence=40, Constitution=700, Prayer=95, Magic=94",
            style = "crush",
            equipment = "0:mystic_hat_bluex1, 1:saradomin_capex1, 2:amulet_of_glory_4x1, 3:ancient_staffx1, 4:mystic_robe_top_bluex1, 5:zamoraks_book_of_chaosx1, 7:mystic_robe_bottom_bluex1, 9:mystic_gloves_bluex1, 10:mystic_boots_bluex1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, super_magic_potion_4x1, super_magic_potion_4x1, blood_runex2500, death_runex2500, water_runex10000, chaos_runex2500, air_runex10000",
        ),
        Expected(
            "clan_wars_ffa_dangerous_hybrid",
            levels = "Attack=75, Defence=60, Strength=80, Constitution=800, Ranged=75, Prayer=95, Magic=94",
            style = "slash",
            equipment = "0:helm_of_neitiznotx1, 1:obsidian_capex1, 2:amulet_of_glory_4x1, 3:abyssal_whipx1, 4:fighter_torsox1, 7:rune_platelegsx1, 10:dragon_bootsx1",
            inventory = "sharkx1, sharkx1, sharkx1, sharkx1, sharkx1, super_restore_4x1, super_restore_4x1, saradomin_brew_4x1, saradomin_brew_4x1, ancient_staffx1, mystic_robe_top_bluex1, mystic_robe_bottom_bluex1, mystic_hat_bluex1, mystic_boots_bluex1, blood_runex2000, death_runex2000, water_runex5000",
        ),
    ).associateBy { it.role }

    @Test
    fun `Clan Wars roles are provisioned with the same levels and kit as before`() {
        val manager = scripts.filterIsInstance<BotCommands>().single().manager
        val provisioner = BotProvisioner(manager::activity)
        val seen = mutableSetOf<String>()
        for (id in listOf("clan_wars_ffa_safe", "clan_wars_ffa_dangerous")) {
            val allocation = BotSpawns.get(id) as BotWeightedSpawn
            for (role in allocation.roles) {
                val player = createPlayer(name = role.id.takeLast(12))
                val bot = Bot(player)
                player["bot"] = bot
                provisioner.provision(bot, role, allocation.config.starterItems)
                val exp = expected[role.activity] ?: error("No snapshot for ${role.activity}")
                seen.add(role.activity)
                assertEquals(exp.levels, Skill.all.filter { player.levels.getMax(it) > 1 || it == Skill.Constitution }.joinToString { "${it.name}=${player.levels.getMax(it)}" }, role.id)
                assertEquals(exp.style, player["combat_style", ""], role.id)
                assertEquals(exp.equipment, player.equipment.items.withIndex().filter { it.value.isNotEmpty() }.joinToString { "${it.index}:${it.value.id}x${it.value.amount}" }, role.id)
                assertEquals(exp.inventory, player.inventory.items.filter { it.isNotEmpty() }.joinToString { "${it.id}x${it.amount}" }, role.id)
                if (role.activity == "clan_wars_ffa_dangerous_hybrid") {
                    assertEquals("pvp_dangerous_hybrid", player["current_loadout", ""])
                }
                // Pinned bots must not need to bank: every setup row except the arena should already pass
                val activity = manager.bind(bot, manager.activity(role.activity)!!)
                for (condition in activity.setup) {
                    if (condition is BotInArea) continue
                    // Obby pures carry a granite maul they don't have the attack level to wield (same as before the move to loadouts)
                    if (role.id == "clan_wars_safe_obby_pure" && condition is BotInventorySetup) continue
                    assertTrue(condition.check(player)) { "${role.id} setup $condition not met" }
                }
            }
        }
        assertEquals(expected.keys, seen)
    }

    @Test
    fun `Clan Wars bots restock on leaving`() {
        assertEquals(setOf("clan_wars"), BotSpawns.get("clan_wars_ffa_dangerous").config.restockAreas)
        assertEquals(setOf("clan_wars_teleport"), BotSpawns.get("clan_wars_ffa_safe").config.restockAreas)
    }

    @Test
    fun `Dangerous bots without food run for the exit on low health and return restocked`() {
        for (role in dangerousRoles) {
            val (bot, _) = fight(role)
            bot.removeAll { it.def.options.contains("Eat") }
            tick(5)
            assertTrue(bot.tile in Areas["clan_wars_ffa_dangerous_arena"], "$role left while healthy")

            bot.levels.set(Skill.Constitution, bot.levels.getMax(Skill.Constitution) * 40 / 100)
            assertLeavesAndReturns(role, bot)
            clearBots()
        }
    }

    @Test
    fun `Dangerous bots without prayer points or potions run for the exit and return restocked`() {
        for (role in dangerousRoles) {
            val (bot, _) = fight(role)
            bot.removeAll { it.id.startsWith("super_restore") }
            tick(5)
            assertTrue(bot.tile in Areas["clan_wars_ffa_dangerous_arena"], "$role left with prayer points")

            bot.levels.set(Skill.Prayer, 0)
            assertLeavesAndReturns(role, bot)
            clearBots()
        }
    }

    @Test
    fun `Bots killed on their way out return restocked`() {
        val (bot, _) = fight("clan_wars_dangerous_melee")
        bot.removeAll { it.def.options.contains("Eat") }
        bot.levels.set(Skill.Constitution, 100)
        tick()
        assertTrue(bot.mode is PlayerOnObjectInteract)
        bot.levels.set(Skill.Constitution, 0)
        tickIf(30) { bot.tile !in Areas["clan_wars"] }
        tickIf(60) { bot.tile !in Areas["clan_wars_ffa_dangerous_arena"] }
        assertTrue(bot.inventory.contains("shark"))
    }

    @Test
    fun `Dangerous bots with food and prayer potions keep fighting`() {
        for (role in dangerousRoles) {
            val (bot, target) = fight(role)
            bot.levels.set(Skill.Constitution, bot.levels.getMax(Skill.Constitution) * 40 / 100)
            bot.levels.set(Skill.Prayer, 0)
            val food = bot.inventory.count("shark")
            tick(10)
            assertTrue(bot.inventory.count("shark") < food, "$role didn't eat")
            assertTrue(bot.levels.get(Skill.Prayer) > 0, "$role didn't restore prayer")
            assertTrue(bot.tile in Areas["clan_wars_ffa_dangerous_arena"], "$role left")
            assertEquals(target, bot.target, role)
            clearBots()
        }
    }

    @Test
    fun `Jewellery teleport action takes a bot out of the arena`() {
        val (bot, _) = fight("clan_wars_dangerous_melee")
        bot.equipment.transaction { set(EquipSlot.Amulet.index, Item("games_necklace_6")) }
        val action = BotJewelleryTeleport("games_necklace_6", "clan_wars_teleport", success = BotInArea("clan_wars_teleport"))
        val frame = BehaviourFrame(bot.bot.frame().behaviour)
        tickIf(20) {
            action.update(bot.bot, BotGameWorld(), frame)
            bot.tile !in Areas["clan_wars_teleport"]
        }
    }

    @Test
    fun `Safe bots fight on without food or prayer`() {
        val (bot, target) = fight("clan_wars_safe_zerker", "clan_wars_ffa_safe")
        bot.removeAll { it.def.options.contains("Eat") || it.id.startsWith("super_restore") }
        bot.levels.set(Skill.Constitution, 100)
        bot.levels.set(Skill.Prayer, 0)
        tick(20)
        assertTrue(bot.tile in Areas["clan_wars_ffa_safe_arena"])
        assertEquals(target, bot.target)
    }

    private val dangerousRoles = listOf("clan_wars_dangerous_melee", "clan_wars_dangerous_ranged", "clan_wars_dangerous_magic", "clan_wars_dangerous_hybrid")

    /**
     * Two [role] bots fighting each other in their arena
     */
    private fun fight(role: String, allocation: String = "clan_wars_ffa_dangerous"): Pair<Player, Player> {
        val maps = get<MapDefinitions>()
        for ((xs, ys) in listOf(2784..2840 to 5496..5544, 2976..3032 to 5496..5544, 3248..3288 to 3664..3704)) {
            for (x in xs step 8) {
                for (y in ys step 8) {
                    val zone = Zone(x shr 3, y shr 3, 0)
                    maps.loadZone(zone, zone, 0)
                }
            }
        }
        val centre = if (allocation == "clan_wars_ffa_dangerous") Tile(3007, 5522) else Tile(2815, 5522)
        val bot = spawn(allocation, role, centre)
        val target = spawn(allocation, role, centre.addY(2))
        tickIf(50) { bot.target != target || target.target != bot }
        return bot to target
    }

    private fun spawn(allocation: String, roleId: String, tile: Tile): Player {
        val manager = scripts.filterIsInstance<BotCommands>().single().manager
        val strategy = BotSpawns.get(allocation)
        val role = strategy.role(roleId)!!
        val player = createPlayer(tile)
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = strategy.id
        bot.role = role.id
        BotProvisioner(manager::activity).provision(bot, role, strategy.config.starterItems)
        bot.pinned = role.activity
        manager.add(bot)
        manager.assign(bot, role.activity)
        player["clan_wars_ffa_portal"] = if (allocation == "clan_wars_ffa_dangerous") 1 else 0
        player.running = true
        return player
    }

    private fun clearBots() {
        val manager = scripts.filterIsInstance<BotCommands>().single().manager
        for (player in Players.toList()) {
            manager.remove(player.bot)
        }
        Players.clear()
    }

    private fun Player.removeAll(predicate: (Item) -> Boolean) {
        for (index in inventory.indices) {
            if (predicate(inventory[index])) {
                inventory.transaction { clear(index) }
            }
        }
    }

    private fun assertLeavesAndReturns(role: String, bot: Player) {
        var lobby = false
        // 14 tiles of running, so there's no time to stop and fight
        tickIf(12) {
            lobby = lobby || bot.tile in Areas["clan_wars_ffa_dangerous_lobby"]
            assertFalse(bot.dead, "$role died")
            bot.tile !in Areas["clan_wars"]
        }
        assertTrue(lobby, "$role didn't run to the exit")
        assertTrue(bot.inventory.contains("shark"), role)
        assertTrue(bot.inventory.contains("super_restore_4"), role)
        assertTrue(bot.levels.get(Skill.Prayer) > 0, role)
        assertEquals(bot.levels.getMax(Skill.Constitution), bot.levels.get(Skill.Constitution), role)
        tickIf(60) { bot.tile !in Areas["clan_wars_ffa_dangerous_arena"] }
    }
}
