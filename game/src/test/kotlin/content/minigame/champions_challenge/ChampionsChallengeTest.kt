package content.minigame.champions_challenge

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.combat.underAttack
import content.entity.effect.toxin.poison
import content.entity.player.bank.bank
import content.entity.player.combat.special.specialAttackEnergy
import content.skill.magic.spell.spell
import content.skill.prayer.PrayerConfigs
import content.skill.summoning.follower
import dialogueOption
import equipItem
import interfaceOption
import itemOnNpc
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Delta
import world.gregs.voidps.type.Tile

internal class ChampionsChallengeTest : WorldTest() {

    private val lesser = listOf("earth_warrior", "ghoul", "giant", "goblin", "hobgoblin", "imp", "jogre", "lesser_demon", "skeleton", "zombie", "banshee", "aberrant_spectre", "mummy")
    private lateinit var larxus: NPC

    @BeforeEach
    fun spawn() {
        larxus = createNPC("larxus_champions_challenge", Tile(3187, 9766))
    }

    @Test
    fun `Statue can't be opened without a challenge`() {
        val player = player()
        player.objectOption(statue(), "Open")
        tick(3)
        assertNotNull(player.dialogue)
        assertNotNull(GameObjects.findOrNull(Tile(3184, 9766), "champions_statue_closed"))
    }

    @Test
    fun `Scroll starts a duel in a private arena`() {
        val player = player()
        challenge(player, "imp")
        descend(player)

        assertTrue(Instances.reserved(player.tile.region))
        assertEquals(Tile(3182, 9766), original(player))
        assertEquals(6, NPCs.at(player.tile.regionLevel).count { it.id.startsWith("mystery_figure") })

        enterArena(player)
        val champion = champion(player)!!
        assertEquals("imp_champion", champion.id)
        assertEquals(player, champion.owner)
        assertTrue(player.containsVarbit("unlocked_music_11", "victory_is_mine"))
    }

    @TestFactory
    fun `Every champion can be defeated for their reward`() = Tables.get("champions").rows().filter { it.int("index") > 0 }.map { row ->
        dynamicTest("Defeat ${row.rowId} champion") {
            val player = player("champ_${row.int("index")}")
            when (row.rowId) {
                "human" -> defeat(player, lesser.take(10))
                "gnome" -> defeat(player, lesser + "human")
            }
            val before = player["completed_champions_challenges", 0]
            allowedItems(player, row.string("items"))
            if (row.rowId == "human" || row.rowId == "gnome") {
                player.npcOption(larxus, "Talk-to")
                tick(2)
                player.skipDialogues()
                player.dialogueOption(1)
                tick()
                player.skipDialogues()
            } else {
                challenge(player, row.rowId)
            }
            descend(player)
            enterArena(player)
            val champion = champion(player)!!
            assertEquals(row.npc("npc"), champion.id)
            val slayer = player.experience.get(Skill.Slayer)
            val constitution = player.experience.get(Skill.Constitution)
            kill(champion, player)

            assertTrue(player["champion_defeated_${row.rowId}", false])
            assertEquals(before + 1, player["completed_champions_challenges", 0])
            assertEquals(slayer + row.int("experience"), player.experience.get(Skill.Slayer))
            assertTrue(player.experience.get(Skill.Constitution) >= constitution + row.int("experience"))
            assertFalse(player.inventory.contains(row.item("scroll")))
            assertTrue(player.hasOpen("champions_reward"))
            assertNull(player.get<String>("champion_challenge"))
            leave(player)
            assertEquals(Tile(3185, 9766), player.tile)
            player.closeInterfaces()
            tick(2)
        }
    }

    @Test
    fun `Leprechaun is fought in the training room without counting as a champion`() {
        val player = player()
        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
        player.skipDialogues()
        player.objectOption(GameObjects.find(Tile(3189, 9764), "champions_training_trapdoor_opened"), "Climb-down")
        tick(8)

        assertEquals(Tile(3145, 9741, 1), original(player))
        val leprechaun = champion(player)!!
        assertEquals("leprechaun_champion", leprechaun.id)
        kill(leprechaun, player)

        assertTrue(player["champion_defeated_leprechaun", false])
        assertEquals(0, player["completed_champions_challenges", 0])
        assertEquals(200.0, player.experience.get(Skill.Slayer))
        assertFalse(player.containsVarbit("unlocked_music_11", "victory_is_mine"))
        player.closeInterfaces()
        tick(3)
        assertNull(player.dialogue)
    }

    @Test
    fun `Training needs empty hands and pockets`() {
        val player = player()
        player.inventory.add("lobster")
        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
        assertNull(player.get<String>("champion_challenge"))
    }

    @TestFactory
    fun `Champions only allow certain styles`() = listOf(
        "giant" to listOf("melee"),
        "goblin" to listOf("magic"),
        "hobgoblin" to listOf("range", "magic"),
        "imp" to listOf("melee", "range", "magic"),
        "jogre" to listOf("melee", "magic"),
        "skeleton" to listOf("range"),
        "zombie" to listOf("melee", "range"),
        "banshee" to listOf("range", "magic"),
        "gnome" to listOf("magic"),
    ).map { (champion, allowed) ->
        dynamicTest("$champion allows $allowed") {
            for (style in listOf("melee", "range", "magic")) {
                val player = player("style_${champion}_$style")
                player["champions_arena"] = true
                player["champion_challenge"] = champion
                val target = createNPC("cow_default", player.tile.addX(1))
                CombatApi.prepare(player, target, style)
                tick()
                assertEquals(style !in allowed, player.containsMessage("in this duel"), "$champion $style")
            }
        }
    }

    @TestFactory
    fun `Champions only allow certain items`() = listOf(
        Triple("ghoul", listOf("abyssal_whip"), listOf("lobster")),
        Triple("lesser_demon", listOf("lobster"), listOf("abyssal_whip")),
        Triple("mummy", listOf("abyssal_whip"), listOf("rune_kiteshield")),
        Triple("aberrant_spectre", listOf("rune_2h_sword"), listOf("rune_scimitar")),
        Triple("human", listOf(), listOf("lobster")),
        Triple("gnome", listOf("staff_of_air"), listOf("rune_kiteshield")),
    ).flatMap { (champion, allowed, refused) ->
        listOf(allowed to true, refused to false).map { (items, expected) ->
            dynamicTest("$champion with $items is $expected") {
                val player = player("items_${champion}_$expected")
                for (item in items) {
                    if (champion == "aberrant_spectre") {
                        player.equipment.set(EquipSlot.Weapon.index, item)
                    } else {
                        player.inventory.add(item)
                    }
                }
                player["champion_challenge"] = champion
                createObject("champions_statue_opened", Tile(3184, 9766))
                player.objectOption(GameObjects.find(Tile(3184, 9766), "champions_statue_opened"), "Climb-down")
                tick(8)
                assertEquals(expected, player.contains("champions_arena"))
            }
        }
    }

    @Test
    fun `Special attacks are turned off against the imp`() {
        val player = player()
        player.equipment.set(EquipSlot.Weapon.index, "dragon_dagger")
        player["special_attack"] = true
        challenge(player, "imp")
        descend(player)
        assertFalse(player["special_attack", false])

        // Works as soon as it's turned on
        player.equipment.set(EquipSlot.Weapon.index, "dragon_battleaxe")
        player["special_attack"] = true
        assertFalse(player["special_attack", false])
        assertEquals(1, player.levels.get(Skill.Strength))
        assertEquals(1000, player.specialAttackEnergy)
        assertTrue(player.containsMessage("You're not allowed to use special attacks in this duel."))
        tick(2)
        assertNotNull(player.dialogue)

        leave(player)
        player["special_attack"] = true
        assertTrue(player.levels.get(Skill.Strength) > 1)
    }

    @TestFactory
    fun `Dragonfire shields count as magic`() = listOf("giant" to false, "jogre" to true).map { (champion, allowed) ->
        dynamicTest("Discharge against $champion is $allowed") {
            val player = player("shield_$champion")
            player.equipment.set(EquipSlot.Shield.index, "dragonfire_shield_charged", 5)
            challenge(player, champion)
            descend(player)
            enterArena(player)
            player.target = champion(player)!!
            player.interfaceOption("worn_equipment", "shield_slot", "*", optionIndex = 1, item = player.equipment[EquipSlot.Shield.index])
            assertEquals(if (allowed) 4 else 5, player.equipment.charges(player, EquipSlot.Shield.index))
            assertEquals(!allowed, player.containsMessage("You're only allowed to use melee combat in this duel."))
        }
    }

    @Test
    fun `Prayers can't be used against the earth warrior`() {
        val player = player()
        player.levels.set(Skill.Prayer, 99)
        player.experience.set(Skill.Prayer, 14_000_000.0)
        challenge(player, "earth_warrior")
        descend(player)
        togglePrayer(player)
        assertFalse(player.containsVarbit(PrayerConfigs.ACTIVE_PRAYERS, "thick_skin"))
        assertTrue(player.containsMessage("You're not allowed to use prayers in this duel!"))
        leave(player)
        togglePrayer(player)
        assertTrue(player.containsVarbit(PrayerConfigs.ACTIVE_PRAYERS, "thick_skin"))
    }

    @Test
    fun `Shields can't be put on against the mummy`() {
        val player = player()
        challenge(player, "mummy")
        descend(player)
        player.inventory.add("rune_kiteshield")
        player.equipItem("rune_kiteshield")
        tick()
        assertTrue(player.equipped(EquipSlot.Shield).isEmpty())
    }

    @Test
    fun `Next champion attacks after one is defeated`() {
        val player = player()
        player["champions_calling_beads_claimed"] = true
        challenge(player, "ghoul")
        descend(player)
        enterArena(player)
        tick(12)
        kill(champion(player)!!, player)
        player.closeInterfaces()
        leave(player)
        challenge(player, "giant")
        descend(player)
        enterArena(player)
        val giant = champion(player)!!
        tick(16)
        assertTrue(giant.mode is CombatMovement)
        assertTrue(player.underAttack)
    }

    @Test
    fun `Leaving keeps the scroll and calls off the duel`() {
        val player = player()
        challenge(player, "imp")
        descend(player)
        enterArena(player)
        assertNotNull(champion(player))
        leave(player)

        assertEquals(Tile(3185, 9766), player.tile)
        assertTrue(player.inventory.contains("imp_champions_scroll"))
        assertNull(player.get<String>("champion_challenge"))
        assertFalse(player.contains("champions_arena"))
        assertFalse(player.contains("no_summoning_message"))
        assertEquals(0, NPCs.count { it.id == "imp_champion" && !it.contains("dead") && it.index != -1 && it.owner == player })
    }

    @Test
    fun `Dying keeps the challenge open`() {
        val player = player()
        challenge(player, "giant")
        descend(player)
        enterArena(player)
        player.levels.set(Skill.Constitution, 10)
        player.directHit(champion(player)!!, 10)
        tick(20)

        assertFalse(Instances.reserved(player.tile.region))
        assertFalse(player.contains("champions_arena"))
        assertFalse(player["champion_defeated_giant", false])
        assertTrue(player.inventory.contains("giant_champions_scroll"))
    }

    @Test
    fun `Logging out returns to the upper chamber`() {
        val player = player()
        challenge(player, "imp")
        descend(player)
        Despawn.player(player)
        assertEquals(Tile(3185, 9766), player.tile)
    }

    @Test
    fun `Scrolls of defeated champions are void`() {
        val player = player()
        defeat(player, listOf("imp"))
        player.inventory.add("imp_champions_scroll")
        player.itemOnNpc(larxus, 0)
        tick(2)
        player.skipDialogues()
        assertFalse(player.inventory.contains("imp_champions_scroll"))
        assertNull(player.get<String>("champion_challenge"))
    }

    @Test
    fun `Teleporting out of the arena is refused`() {
        val player = player()
        challenge(player, "imp")
        player.inventory.add("varrock_teleport")
        descend(player)
        player.itemOption("Break", "varrock_teleport")
        tick(6)
        assertTrue(player.contains("champions_arena"))
        assertTrue(player.inventory.contains("varrock_teleport"))
    }

    @Test
    fun `Cannons can't be set up in the arena`() {
        val player = player()
        player["dwarf_cannon"] = "completed"
        challenge(player, "imp")
        for (part in listOf("cannon_base", "cannon_stand", "cannon_barrels", "cannon_furnace")) {
            player.inventory.add(part)
        }
        descend(player)
        enterArena(player)
        player.itemOption("Set-up", "cannon_base")
        tick(2)
        assertTrue(player.containsMessage("It is not permitted to set up a cannon here."))
        assertFalse(player.contains("cannon_tile"))
        assertTrue(player.inventory.contains("cannon_base"))
    }

    @Test
    fun `Leon and Glophren issue challenges in turn`() {
        val player = player()
        defeat(player, lesser.take(9))
        challenge(player, lesser[9])
        descend(player)
        enterArena(player)
        kill(champion(player)!!, player)
        player.closeInterfaces()
        tick(3)
        assertNotNull(player.dialogue)
        player.skipDialogues()
        leave(player)
        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
        assertEquals("human", player["champion_challenge", ""])

        val second = player("second")
        defeat(second, lesser + "human")
        second.npcOption(larxus, "Talk-to")
        tick(2)
        second.skipDialogues()
        second.dialogueOption(1)
        tick()
        assertEquals("gnome", second["champion_challenge", ""])
    }

    @Test
    fun `Glophren hides among illusions until he is hurt`() {
        val player = player()
        player["god_mode"] = true
        defeat(player, lesser + "human")
        player["champion_challenge"] = "gnome"
        createObject("champions_statue_opened", Tile(3184, 9766))
        descend(player)
        enterArena(player)
        val glophren = champion(player)!!
        tickIf(60) { !glophren["vanished", false] }
        tick()

        val illusions = NPCs.at(player.tile.regionLevel).filter { it.id == "glophren_illusion" }
        assertEquals(4, illusions.size)
        assertEquals(5, (illusions + glophren).map { it.tile }.toSet().size)

        player.hit(illusions.first(), offensiveType = "magic", damage = 100, delay = 0)
        tick(3)
        assertTrue(glophren["vanished", false])
        assertEquals(4, NPCs.at(player.tile.regionLevel).count { it.id == "glophren_illusion" })

        player.hit(glophren, offensiveType = "magic", damage = 100, delay = 0)
        tick(3)
        assertFalse(glophren["vanished", false])
        assertEquals(0, NPCs.at(player.tile.regionLevel).count { it.id == "glophren_illusion" })

        // An npc only has one timer, which poison takes
        player.poison(glophren, 48)
        tickIf(60) { !glophren["vanished", false] }
        assertTrue(glophren["vanished", false])
    }

    @Test
    fun `Glophren isn't pointed out`() {
        val player = player()
        defeat(player, lesser + "human")
        player["champion_challenge"] = "gnome"
        createObject("champions_statue_opened", Tile(3184, 9766))
        descend(player)
        enterArena(player)
        assertFalse(champion(player)!!.contains("hinted_players"))
    }

    @Test
    fun `Mummy catches fire from fire spells`() {
        val player = player()
        challenge(player, "mummy")
        descend(player)
        enterArena(player)
        val mummy = champion(player)!!
        player.hit(mummy, offensiveType = "magic", damage = 50, spell = "ice_rush", delay = 0)
        tick(2)
        assertEquals("champion_mummy", mummy.transformId)
        player.hit(mummy, offensiveType = "magic", damage = 50, spell = "fire_blast", delay = 0)
        tick(2)
        assertEquals("champion_mummy_alight", mummy.transformId)
    }

    @Test
    fun `First win earns calling beads which can be replaced`() {
        val player = player()
        defeat(player, listOf("leprechaun", "imp"))
        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("calling_beads"))
        player.inventory.clear()
        player.closeInterfaces()

        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1) // I have lost my calling beads.
        player.skipDialogues()
        assertEquals(1, player.inventory.count("calling_beads"))
    }

    @Test
    fun `Glophren's rewards are handed over once as space allows`() {
        val player = player()
        defeat(player, lesser + "human" + "gnome" + "leprechaun")
        player["champions_calling_beads_claimed"] = true
        player.inventory.add("lobster", 26)
        talk(player)
        assertEquals(2, player.inventory.count("scroll_of_knowledge"))
        assertFalse(player["champions_coins_claimed", false])

        player.inventory.remove("lobster", 26)
        talk(player)
        assertEquals(4, player.inventory.count("scroll_of_knowledge"))
        assertEquals(50_000, player.inventory.count("coins"))

        player.inventory.clear()
        player.bank.add("scroll_of_knowledge", 4)
        talk(player)
        assertTrue(player.inventory.isEmpty())
    }

    @Test
    fun `Lost scrolls of knowledge are replaced but used ones aren't`() {
        val player = player()
        defeat(player, lesser + "human" + "gnome" + "leprechaun")
        player["champions_calling_beads_claimed"] = true
        talk(player)
        assertEquals(4, player.inventory.count("scroll_of_knowledge"))
        player.experience.set(Skill.Attack, 101_333.0)
        learn(player)
        assertEquals(3, player.inventory.count("scroll_of_knowledge"))
        player.closeInterfaces()

        player.inventory.remove("scroll_of_knowledge")
        talk(player)
        assertEquals(3, player.inventory.count("scroll_of_knowledge"))
        talk(player)
        assertEquals(3, player.inventory.count("scroll_of_knowledge"))
    }

    @Test
    fun `Scroll of knowledge teaches combat skills from level 50`() {
        val player = player()
        player.inventory.add("scroll_of_knowledge")
        learn(player)
        assertEquals(0.0, player.experience.get(Skill.Attack))
        assertEquals(1, player.inventory.count("scroll_of_knowledge"))

        player.closeInterfaces()
        player.experience.set(Skill.Attack, 101_333.0)
        learn(player)
        assertEquals(111_333.0, player.experience.get(Skill.Attack))
        assertEquals(0, player.inventory.count("scroll_of_knowledge"))
    }

    @Test
    fun `Banner carrier shows the chosen banner`() {
        val player = player()
        defeat(player, listOf("ghoul", "imp", "mummy"))
        player.inventory.add("calling_beads")
        player.itemOption("Summon", "calling_beads")
        tick(3)
        assertEquals("banner_carrier_3", player.follower?.id)

        player.npcOption(player.follower!!, "Change-banner")
        tick(2)
        assertTrue(player.hasOpen("champions_banner_select"))
        player.interfaceOption("champions_banner_select", "banners", optionIndex = 0, slot = 8)
        player.interfaceOption("champions_banner_select", "confirm", "Confirm")
        tick(4)
        assertEquals("banner_carrier_imp", player.follower?.id)

        player.itemOption("Summon", "calling_beads")
        tick(2)
        assertTrue(player.containsMessage("You already have a follower."))

        player.npcOption(player.follower!!, "Dismiss")
        tick(4)
        assertNull(player.follower)
        assertTrue(player.containsMessage("Your imp teleports away."))
    }

    @Test
    fun `Banner carrier leaves with its owner`() {
        val player = player()
        defeat(player, listOf("imp"))
        player.inventory.add("calling_beads")
        player.itemOption("Summon", "calling_beads")
        tick(3)
        Despawn.player(player)
        tick()
        assertEquals(0, NPCs.count { it.id.startsWith("banner_carrier") && it.index != -1 })
    }

    @Test
    fun `Scrolls stop dropping once their champion is defeated`() {
        val player = player()
        val tables = get<DropTables>()
        val drop = tables.getValue("imp_tertiary").drops.filterIsInstance<ItemDrop>().first { it.id == "imp_champions_scroll" }
        player.inventory.add("imp_champions_scroll")
        assertTrue(drop.predicate!!.invoke(player))
        player["champion_defeated_imp"] = true
        assertFalse(drop.predicate!!.invoke(player))
    }

    private fun player(name: String = "challenger"): Player {
        val player = createPlayer(Tile(3186, 9766), name)
        player.experience.set(Skill.Constitution, 14_000_000.0)
        player.levels.set(Skill.Constitution, 990)
        return player
    }

    private fun statue(): GameObject = GameObjects.find(Tile(3184, 9766), "champions_statue_closed")

    private fun allowedItems(player: Player, items: String) {
        if (items == "two_handed") {
            player.equipment.set(EquipSlot.Weapon.index, "rune_2h_sword")
        }
    }

    private fun defeat(player: Player, champions: List<String>) {
        for (champion in champions) {
            player["champion_defeated_$champion"] = true
        }
        player["completed_champions_challenges"] = champions.count { it != "leprechaun" }
    }

    private fun challenge(player: Player, champion: String) {
        player.inventory.add("${champion}_champions_scroll")
        player.itemOnNpc(larxus, player.inventory.indexOf("${champion}_champions_scroll"))
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
        assertEquals(champion, player["champion_challenge", ""])
        player.skipDialogues()
    }

    private fun descend(player: Player) {
        player.objectOption(GameObjects.find(Tile(3184, 9766), "champions_statue_opened"), "Climb-down")
        tick(6)
        assertTrue(player.contains("champions_arena"))
    }

    private fun enterArena(player: Player) {
        player.objectOption(GameObjects.find(player.tile.addX(-1), "champions_portcullis"), "Open")
        tick(4)
        assertEquals(Tile(3181, 9766), original(player))
    }

    private fun leave(player: Player) {
        player.closeInterfaces()
        tick(3)
        player.closeInterfaces()
        val offset = Delta(player.get<Long>("instance_offset")!!)
        if (original(player) != Tile(3182, 9766)) {
            player.objectOption(GameObjects.find(Tile(3181, 9766).add(offset), "champions_portcullis"), "Open")
            tickIf(40) { original(player) != Tile(3182, 9766) }
            tick(2)
        }
        player.objectOption(GameObjects.find(Tile(3183, 9766).add(offset), "champions_arena_ladder"), "Climb-up")
        tick(5)
    }

    private fun original(player: Player): Tile = player.tile.minus(Delta(player.get<Long>("instance_offset")!!))

    private fun champion(player: Player): NPC? = NPCs.indexed(player["champion_index", -1])

    private fun kill(champion: NPC, player: Player) {
        while (champion.levels.get(Skill.Constitution) > 0) {
            champion.directHit(player, champion.levels.get(Skill.Constitution))
        }
        tick(12)
    }

    private fun talk(player: Player) {
        player.npcOption(larxus, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.closeInterfaces()
        tick()
    }

    private fun learn(player: Player) {
        player.itemOption("Read", "scroll_of_knowledge")
        tick()
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
    }

    private fun togglePrayer(player: Player) {
        player.open("prayer_list")
        player.interfaceOption("prayer_list", "regular_prayers", "Activate", slot = 0)
        tick()
    }
}
