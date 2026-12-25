package content.area.troll_country.god_wars_dungeon.zaros

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.Target
import content.entity.combat.attacking
import content.entity.combat.hit.Hit
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.effect.freeze
import content.entity.effect.frozen
import content.entity.effect.stun
import content.entity.effect.stunned
import content.entity.effect.toxin.poison
import content.entity.effect.transform
import content.skill.magic.spell.spell
import content.skill.prayer.Prayer
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.setDrain
import content.skill.ranged.ammo
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.charge
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.map.Overlap
import world.gregs.voidps.network.login.protocol.visual.update.HitSplat
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NexTest : WorldTest() {

    private val far = Tile(2913, 5193)

    @Test
    fun `Entering wakes Nex who calls her mages before fighting`() {
        fighter(far)
        fighter(far.addX(1))
        tick(3)
        assertEquals(1, NPCs.at(far.regionLevel).count { it.id == "nex" })
        val nex = nex()
        assertEquals("intro", nex["nex_phase", ""])
        for (mage in listOf("fumus", "umbra", "cruor", "glacies")) {
            assertNull(mage(mage))
        }

        tick(24)

        assertEquals("smoke", nex["nex_phase", ""])
        assertEquals(Tile(2912, 5216), mage("fumus")?.tile)
        assertEquals(Tile(2937, 5216), mage("umbra")?.tile)
        assertEquals(Tile(2937, 5190), mage("cruor")?.tile)
        assertEquals(Tile(2912, 5190), mage("glacies")?.tile)
    }

    @Test
    fun `Leaving resets the room`() {
        val player = fighter(far)
        val prisoner = createNPC("blood_reaver", Tile(2896, 5206))
        tick(26)

        player.tele(3200, 3200, 0)
        tick(4)

        assertTrue(NPCs.at(far.regionLevel).none { it.id == "nex" || it.id == "fumus" })
        assertTrue(prisoner in NPCs.at(far.regionLevel))
        player.tele(far)
        tick(4)
        assertEquals("intro", nex()["nex_phase", ""])
    }

    @ParameterizedTest
    @CsvSource("smoke,24000,fumus,shadow", "shadow,18000,umbra,blood", "blood,12000,cruor,ice", "ice,6000,glacies,zaros")
    fun `Nex can't be hurt until her mage dies`(phase: String, health: Int, mage: String, next: String) {
        val (player, nex) = fight(phase)
        val minion = NPCs.add(mage, Tile(2913, 5215))
        tick()
        assertEquals(0, player.hit(minion, offensiveType = "range", damage = 100))

        nex.levels.set(Skill.Constitution, health + 10)
        assertEquals(10, player.hit(nex, offensiveType = "range", delay = 0, damage = 10))
        tick(2)

        assertEquals(0, player.hit(nex, offensiveType = "range", damage = 100))
        assertEquals(100, player.hit(minion, offensiveType = "stab", damage = 100))
        minion.levels.set(Skill.Constitution, 10)
        minion.directHit(player, 10)
        tick(2)

        assertEquals(next, nex["nex_phase", ""])
        assertEquals(100, player.hit(nex, offensiveType = "range", damage = 100))
    }

    @ParameterizedTest
    @CsvSource(
        "barrage,false",
        "chinchompa,false",
        "dragon_bolts,false",
        "retribution,false",
        "barrage,true",
        "chinchompa,true",
        "dragon_bolts,true",
        "retribution,true",
    )
    fun `Mages are shielded from indirect hits until called on`(attack: String, exposed: Boolean) {
        val (player, nex) = fight("smoke")
        val glacies = NPCs.add("glacies", far.addX(1))
        nex.tele(far.addX(2))
        tick()
        glacies["nex_exposed"] = exposed
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.0
            override fun nextInt(until: Int) = until - 1
            override fun nextInt(from: Int, until: Int) = until - 1
        })

        when (attack) {
            "barrage" -> {
                player.spell = "ice_barrage"
                player.hit(nex, offensiveType = "magic", damage = 200)
            }
            "chinchompa" -> player.hit(nex, weapon = Item("red_chinchompa"), offensiveType = "range", damage = 200)
            "dragon_bolts" -> {
                player.ammo = "dragon_bolts_e"
                player.hit(glacies, weapon = Item("rune_crossbow"), offensiveType = "range", damage = 0)
            }
            "retribution" -> {
                player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "retribution")
                player.levels.set(Skill.Prayer, 99)
                player.levels.set(Skill.Constitution, 0)
            }
        }
        tick(5)

        assertEquals(exposed, glacies.levels.get(Skill.Constitution) < 6000)
    }

    @ParameterizedTest
    @CsvSource("true,18000", "false,17980")
    fun `Recoil can't hurt Nex until her mage dies`(barrier: Boolean, health: Int) {
        val (player, nex) = fight("shadow")
        nex.levels.set(Skill.Constitution, 18000)
        nex["nex_barrier"] = barrier
        player.equipment.set(EquipSlot.Ring.index, "ring_of_recoil")
        player.equipment.charge(player, EquipSlot.Ring.index, 400)

        nex.hit(player, offensiveType = "damage", delay = 0, damage = 100)
        tick()

        assertEquals(890, player.levels.get(Skill.Constitution))
        assertEquals(health, nex.levels.get(Skill.Constitution))
    }

    @ParameterizedTest
    @CsvSource(
        "fumus,2912,5216,abyssal_whip,",
        "fumus,2912,5216,magic_shortbow,rune_arrow",
        "cruor,2937,5190,abyssal_whip,",
        "cruor,2937,5190,magic_shortbow,rune_arrow",
        "glacies,2912,5190,abyssal_whip,",
        "glacies,2912,5190,magic_shortbow,rune_arrow",
    )
    fun `Mages can be reached on their platforms`(id: String, x: Int, y: Int, weapon: String, ammo: String?) {
        val (player, _) = fight("smoke")
        val mage = NPCs.add(id, Tile(x, y))
        mage["nex_exposed"] = true
        player.equipment.set(EquipSlot.Weapon.index, weapon)
        if (ammo != null) {
            player.equipment.set(EquipSlot.Ammo.index, ammo, 100)
        }
        player.tele(if (x < 2925) 2918 else 2932, if (y > 5203) 5214 else 5192)
        tick()

        player.npcOption(mage, "Attack")
        tick(8)

        assertTrue(player.hasClock("action_delay"))
        assertEquals(mage, player.target)
    }

    @Test
    fun `Mages stay dead`() {
        val (player, _) = fight("smoke")
        val fumus = NPCs.add("fumus", Tile(2913, 5215))
        fumus["nex_exposed"] = true
        tick()
        fumus.levels.set(Skill.Constitution, 10)
        fumus.directHit(player, 10)

        tick(100)

        assertNull(mage("fumus"))
    }

    @Test
    fun `Nex flies to targets she can't walk to`() {
        val (player, nex) = fight("smoke")
        nex.start("nex_special_delay", 100)
        nex.stop("nex_busy")
        nex.tele(2932, 5202, 0)
        player.tele(2932, 5214, 0)

        tick(20)

        assertTrue(nex.tile.distanceTo(player.tile) <= 8)
    }

    @Test
    fun `Nex flies when she can't see her target`() {
        val (player, nex) = fight("smoke")
        nex.start("nex_special_delay", 100)
        player.tele(2923, 5201, 0)
        nex.tele(2923, 5202, 0)
        nex.mode = CombatMovement(nex, player)
        nex.stop("nex_busy")

        tick(12)

        assertNotEquals(Tile(2923, 5202), nex.tile)
    }

    @Test
    fun `Nex doesn't stay above someone attacking a mage`() {
        val (player, nex) = fight("smoke")
        val glacies = NPCs.add("glacies", Tile(2922, 5193))
        nex.start("nex_special_delay", 100)
        player.tele(2921, 5193, 0)
        tick()
        player.npcOption(glacies, "Attack")
        tick()
        nex.tele(2919, 5191, 0)
        nex.mode = CombatMovement(nex, player)
        nex.stop("nex_busy")

        tick(12)

        assertEquals(Tile(2921, 5193), player.tile)
        assertEquals(glacies, player.target)
        assertFalse(Overlap.isUnder(nex.tile, 3, player.tile, 1))
    }

    @ParameterizedTest
    @CsvSource("nex", "nex_soul_split", "nex_deflect_melee")
    fun `Nex doesn't wander off from those in the corners`(form: String) {
        val (player, nex) = fight("zaros")
        nex["nex_curse_attacks"] = 1
        if (form != "nex") {
            nex.transform(form)
        }
        player.tele(2913, 5215, 0)
        nex.tele(2918, 5212, 0)
        nex.mode = Wander(nex)

        nex.stop("nex_busy")
        tick(2)

        assertIs<CombatMovement>(nex.mode)
        assertEquals(player, nex.target)
    }

    @Test
    fun `Entering as the last player leaves keeps Nex around`() {
        val (player, _) = fight("smoke")
        val next = fighter(Tile(3200, 3200))

        player.tele(3200, 3200, 0)
        tick()
        next.tele(far)
        tick(4)

        assertEquals("smoke", nex()["nex_phase", ""])
    }

    @Test
    fun `Other effects don't stop the fight`() {
        val (player, nex) = fight("smoke")

        nex.softTimers.start("phantom_strike")
        tick(3)
        assertTrue(nex.softTimers.contains("nex_fight"))

        player.tele(3200, 3200, 0)
        tick(4)
        assertTrue(NPCs.at(far.regionLevel).none { it.id == "nex" })
    }

    @Test
    fun `Mages fight once called even when poisoned`() {
        val (player, nex) = fight("ice")
        val glacies = NPCs.add("glacies", Tile(2913, 5191))
        tick()
        player.poison(glacies, 60)
        tick(4)
        assertNull(glacies.target)

        nex.levels.set(Skill.Constitution, 6010)
        nex.directHit(player, 10)
        tick(4)

        assertEquals(player, glacies.target)
    }

    @Test
    fun `Nex can't be stunned`() {
        val (player, nex) = fight("smoke")

        assertFalse(player.stun(nex, 5))
        assertFalse(nex.stunned)
    }

    @Test
    fun `Damage is capped`() {
        val (player, nex) = fight("smoke")

        assertEquals(500, player.hit(nex, offensiveType = "range", damage = 900))
    }

    @Test
    fun `Prayer only blocks a quarter`() {
        val (player, nex) = fight("smoke")
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic")

        assertEquals(249, nex.hit(player, offensiveType = "magic", damage = 332))
    }

    @ParameterizedTest
    @CsvSource("smoke,60", "ice,60", "zaros,225")
    fun `Protect from melee blocks most until the final phase`(phase: String, damage: Int) {
        val (player, nex) = fight(phase)
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_melee")

        assertEquals(damage, nex.hit(player, offensiveType = "slash", damage = 300))
    }

    @ParameterizedTest
    @CsvSource("shadow,range,200,87", "shadow,range,10,87", "shadow,slash,200,87", "shadow,damage,200,90", "smoke,slash,200,90")
    fun `Shadow phase attacks drain prayer`(phase: String, type: String, damage: Int, prayer: Int) {
        val (player, nex) = fight(phase)
        player.levels.set(Skill.Prayer, 90)

        nex.hit(player, offensiveType = type, damage = damage)

        assertEquals(prayer, player.levels.get(Skill.Prayer))
    }

    @Test
    fun `Virus spreads to those close by`() {
        val (player, nex) = fight("smoke")
        val close = fighter(player.tile.addX(1))
        val away = fighter(player.tile.addX(3))
        player.levels.set(Skill.Prayer, 90)

        special(nex, player, "virus")

        assertEquals("*Cough*", player.visuals.say.text)
        assertFalse(close.softTimers.contains("nex_virus"))
        tick(4)
        assertTrue(close.softTimers.contains("nex_virus"))
        assertFalse(away.softTimers.contains("nex_virus"))
        assertEquals(97, player.levels.get(Skill.Attack))
        assertEquals(88, player.levels.get(Skill.Prayer))

        close.tele(2935, 5203, 0)
        tick(12)
        assertTrue(player.softTimers.contains("nex_virus"))
        assertEquals(80, player.levels.get(Skill.Prayer))
        tick(3)
        assertFalse(player.softTimers.contains("nex_virus"))
        assertEquals(80, player.levels.get(Skill.Prayer))
        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Virus can be caught again once it clears`() {
        val (player, nex) = fight("smoke")

        special(nex, player, "virus")
        tick(20)
        assertFalse(player.softTimers.contains("nex_virus"))
        special(nex, player, "virus")

        assertTrue(player.softTimers.contains("nex_virus"))
    }

    @Test
    fun `No escape only hits the chosen walkway`() {
        val (player, nex) = fight("smoke")
        val walkways = listOf(Tile(2925, 5210), Tile(2925, 5195), Tile(2917, 5203), Tile(2933, 5203)).map { fighter(it) }

        special(nex, player, "no_escape")
        tick(9)

        assertEquals(1, walkways.count { it.levels.get(Skill.Constitution) < 990 })
        assertEquals(990, player.levels.get(Skill.Constitution))
        assertEquals(Tile(2924, 5202), nex.tile)
    }

    @Test
    fun `Drag pulls in the furthest player and stops them praying`() {
        val (player, nex) = fight("smoke")
        val close = fighter(nex.tile.add(4, 1))
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic")

        special(nex, player, "drag")
        tick(1)

        // The corners by the middle are inside of the ice statues
        assertEquals(nex.tile.add(-1, 0), player.tile)
        assertEquals(nex.tile.add(4, 1), close.tile)
        assertTrue(player.softTimers.contains("sever"))
        assertFalse(player.containsMessage("You've been stunned!"))
        assertTrue(player.get<List<String>>(PrayerConfigs.ACTIVE_PRAYERS).isNullOrEmpty())
    }

    @Test
    fun `Shadow traps hit those who stay still`() {
        val (player, nex) = fight("shadow")
        val mover = fighter(player.tile.addX(3))

        special(nex, player, "shadow_traps")
        assertNotNull(GameObjects.findOrNull(player.tile) { it.id == "nex_shadow_trap" } ?: GameObjects.getShape(player.tile, 10))
        mover.tele(mover.tile.addX(1))
        tick(5)

        assertTrue(player.levels.get(Skill.Constitution) <= 610)
        assertEquals(990, mover.levels.get(Skill.Constitution))
    }

    @ParameterizedTest
    @CsvSource("smoke,no_escape", "blood,siphon", "ice,containment")
    fun `Specials don't stop players attacking`(phase: String, special: String) {
        val (player, nex) = fight(phase)
        player.levels.set(Skill.Constitution, 9900)

        nex.stop("nex_busy")
        CombatApi.attack(nex, player, "nex:$special")
        repeat(4) {
            tick()
            assertTrue(Target.attackable(player, nex))
            assertEquals(Tile(2924, 5202), nex.tile)
        }
    }

    @Test
    fun `Shielded mages can be attacked but not hurt`() {
        val (player, _) = fight("smoke")
        val fumus = NPCs.add("fumus", Tile(2913, 5215))
        tick()

        assertTrue(Target.attackable(player, fumus))
        assertEquals(0, player.hit(fumus, offensiveType = "range", delay = 0, damage = 100))
        tick(4)

        assertEquals(6000, fumus.levels.get(Skill.Constitution))
        assertEquals(990, player.levels.get(Skill.Constitution))
        assertFalse(fumus.attacking)
    }

    @Test
    fun `Siphon heals from damage for eight ticks`() {
        val (player, nex) = fight("blood")
        nex.levels.set(Skill.Constitution, 15000)

        special(nex, player, "siphon")
        // Not until it lands
        assertEquals(300, player.hit(nex, offensiveType = "range", damage = 300, delay = 2))
        assertEquals(15000, nex.levels.get(Skill.Constitution))
        tick(3)
        assertEquals(15300, nex.levels.get(Skill.Constitution))
        // Including those already in the air
        nex.visuals.hits.reset()
        nex.directHit(player, 200, "range")
        nex.directHit(player, 0, "range")
        nex.directHit(player, -1, "range")
        assertEquals(15500, nex.levels.get(Skill.Constitution))
        val splats = nex.visuals.hits.splats.filterNotNull()
        assertEquals(listOf(200, 0, 0), splats.map { it.amount })
        assertTrue(splats.all { it.mark == HitSplat.Mark.Healed && it.percentage == 131 })

        // Anything landing after it ends hurts her, even if it was fired during
        tick(4)
        assertTrue(nex["nex_siphoning", false])
        player.hit(nex, offensiveType = "range", damage = 200, delay = 3)
        tick(5)
        assertFalse(nex["nex_siphoning", false])
        assertEquals(15300, nex.levels.get(Skill.Constitution))
    }

    @Test
    fun `Siphon returns the life left in the last reavers`() {
        val (player, nex) = fight("blood")
        nex.levels.set(Skill.Constitution, 15000)
        nex["nex_barrier"] = true // No new reavers
        val reaver = NPCs.add("blood_reaver", nex.tile.addX(4))
        reaver["nex_summoned"] = true
        tick()
        nex.visuals.hits.reset()

        special(nex, player, "siphon")

        assertEquals(16010, nex.levels.get(Skill.Constitution))
        tick(3)
        assertTrue(NPCs.at(far.regionLevel).none { it.id == "blood_reaver" })
        assertFalse(nex.visuals.hits.needsReset())
    }

    @ParameterizedTest
    @CsvSource("true", "false")
    fun `Summoned reavers stay dead`(collapsing: Boolean) {
        val (player, nex) = fight("blood")
        nex["nex_barrier"] = true // No new reavers
        val reaver = NPCs.add("blood_reaver", nex.tile.addX(4))
        reaver["nex_summoned"] = true
        tick()

        if (collapsing) {
            special(nex, player, "siphon")
        }
        reaver.levels.set(Skill.Constitution, 10)
        reaver.directHit(player, 10)
        tick(50)

        assertTrue(NPCs.at(far.regionLevel).none { it.id == "blood_reaver" })
    }

    @Test
    fun `Blood attacks heal without a hitsplat`() {
        val (player, nex) = fight("blood")
        nex.levels.set(Skill.Constitution, 15000)
        nex.visuals.hits.reset()

        nex.hit(player, offensiveType = "magic", spell = "nex_blood", damage = 200)

        assertEquals(15050, nex.levels.get(Skill.Constitution))
        assertFalse(nex.visuals.hits.needsReset())
    }

    @ParameterizedTest
    @CsvSource("true", "false")
    fun `Blood sacrifice halves prayer unless the target gets away`(escapes: Boolean) {
        val (player, nex) = fight("blood")
        val target = fighter(nex.tile.add(4, 1))
        player.levels.set(Skill.Prayer, 80)
        target.levels.set(Skill.Prayer, 60)

        special(nex, target, "blood_sacrifice")
        if (escapes) {
            target.tele(2935, 5203, 0)
        }
        tick(8)

        assertEquals(if (escapes) 80 else 40, player.levels.get(Skill.Prayer))
        assertEquals(if (escapes) 60 else 30, target.levels.get(Skill.Prayer))
        assertEquals(!escapes, target.containsMessage("You didn't make it far enough in time - Nex fires a punishing attack!"))
        assertEquals(escapes, target.containsMessage("You managed to run far enough from Nex to avoid her sacrifice attack!"))
    }

    @Test
    fun `Containment surrounds Nex`() {
        val (player, nex) = fight("ice")
        val close = fighter(nex.tile.add(3, 1))
        val outside = fighter(nex.tile.add(4, 1))
        hitEveryTime()

        special(nex, player, "containment")
        tick(6)

        // 350 less what's restored naturally since
        assertTrue(close.levels.get(Skill.Constitution) in 640..690)
        assertTrue(close.containsMessage("The icicles spike you to the spot!"))
        assertFalse(close.containsMessage("You've been stunned!"))
        assertTrue(close.softTimers.contains("sever"))
        assertTrue(close.stunned)
        assertEquals(990, outside.levels.get(Skill.Constitution))
        assertTrue(stalagmite(nex.tile.add(3, 0)))
        assertFalse(stalagmite(nex.tile.add(4, 0)))
        tick(9)
        assertFalse(stalagmite(nex.tile.add(3, 0)))
    }

    @Test
    fun `Ice prison hurts the trapped player`() {
        val (player, nex) = fight("ice")
        val bystander = fighter(player.tile.addX(1))
        setRandom(object : FakeRandom() {
            // The first to have entered is imprisoned
            override fun nextInt(until: Int) = until - 1
        })

        special(nex, player, "ice_prison")
        tick(4)
        assertEquals(990, bystander.levels.get(Skill.Constitution))
        assertTrue(stalagmite(player.tile.addY(1)))
        assertTrue(player.stunned)
        assertFalse(player.containsMessage("You've been stunned!"))
        tick(10)

        assertTrue(player.levels.get(Skill.Constitution) <= 520)
        assertTrue(player.containsMessage("The centre of the ice prison freezes you to the bone!"))
        assertFalse(stalagmite(player.tile.addY(1)))
    }

    @Test
    fun `Break a stalagmite to free the trapped player`() {
        val (player, nex) = fight("ice")
        special(nex, player, "ice_prison")
        tick(4)
        assertTrue(player.stunned)
        assertTrue(player.softTimers.contains("sever"))
        val friend = fighter(player.tile.addX(2))

        friend.objectOption(GameObjects.getShape(player.tile.addX(1), 10)!!, "Attack")
        tick(2)
        assertFalse(stalagmite(player.tile.addX(1)))
        assertTrue(stalagmite(player.tile.addY(1)))
        assertTrue(stalagmite(player.tile.add(1, 1)))
        assertTrue(friend.containsMessage("You managed to destroy the icicle!"))
        assertFalse(player.stunned)
        assertFalse(player.delayed)
        player.tele(player.tile.addX(1))
        tick(8)

        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Leaving the chamber ends being imprisoned`() {
        val (player, nex) = fight("ice")
        special(nex, player, "ice_prison")
        tick(4)
        assertTrue(player["nex_imprisoned", false])

        player.tele(2900, 5203, 0)
        tick(4)

        assertNull(NPCs.findOrNull(nex.tile.regionLevel, "nex"))
        assertFalse(player["nex_imprisoned", false])
    }

    @Test
    fun `Breaking a corner leaves the stalagmites beside it`() {
        val (player, nex) = fight("ice")
        special(nex, player, "ice_prison")
        tick(4)
        val centre = player.tile
        val friend = fighter(centre.add(2, 1))

        friend.objectOption(GameObjects.getShape(centre.add(1, 1), 10)!!, "Attack")
        tick(2)

        assertFalse(stalagmite(centre.add(1, 1)))
        assertTrue(stalagmite(centre.addX(1)))
        assertTrue(stalagmite(centre.addY(1)))
        assertFalse(player.stunned)
    }

    @Test
    fun `Final phase heals and cycles through curses`() {
        val (player, nex) = fight("ice")
        val glacies = NPCs.add("glacies", Tile(2913, 5191))
        tick()
        nex.levels.set(Skill.Constitution, 6000)
        glacies.levels.set(Skill.Constitution, 10)
        glacies.directHit(player, 10)
        tick(2)
        assertEquals(12000, nex.levels.get(Skill.Constitution))
        // Turmoil
        assertEquals(460, nex.levels.get(Skill.Attack))
        assertEquals(319, nex.levels.get(Skill.Strength))
        assertEquals(299, nex.levels.get(Skill.Defence))
        player.levels.set(Skill.Attack, 80)
        Hit.rating(nex, player, "slash", Item.EMPTY, special = false, offense = true)
        assertEquals(12, nex["turmoil_attack_bonus", 0])

        val forms = mutableListOf<String>()
        repeat(10) {
            nex.stop("nex_busy")
            CombatApi.prepare(nex, player)
            forms.add(nex.transform)
        }

        assertEquals(List(3) { "nex_soul_split" } + List(3) { "nex_deflect_melee" } + List(3) { "" } + "nex_soul_split", forms)
    }

    @Test
    fun `Wrath hurts those around her body`() {
        val (player, nex) = fight("zaros")
        val close = fighter(nex.tile.add(4, 1))

        nex.levels.set(Skill.Constitution, 10)
        nex.directHit(close, 10)
        tick(2)
        assertEquals("nex_wrath", nex.transform)
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        tick(7)

        assertEquals(430, close.levels.get(Skill.Constitution))
        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Nex still drops if everyone leaves as she dies`() {
        val (player, nex) = fight("zaros")
        val tile = nex.tile

        nex.levels.set(Skill.Constitution, 10)
        nex.directHit(player, 10)
        tick(2)
        assertTrue(nex.dead)
        player.tele(2900, 5203, 0)
        tick(20)

        assertTrue(FloorItems.at(tile.zone).any { items -> items.any { it.id == "big_bones" } })
        assertNull(NPCs.findOrNull(tile.regionLevel, "nex"))
    }

    @Test
    fun `Nex goes for the furthest player then the least magic defence`() {
        val (player, nex) = fight("smoke")
        nex.start("nex_special_delay", 100)
        player.tele(2929, 5203, 0)
        val furthest = fighter(Tile(2930, 5203))
        val weakest = fighter(Tile(2930, 5204))
        weakest.levels.set(Skill.Magic, 1)

        nex.stop("nex_busy")
        tick(1)
        assertEquals(weakest, nex.target)

        weakest.tele(2927, 5203, 0)
        nex.mode = EmptyMode
        tick(1)
        assertEquals(furthest, nex.target)
    }

    @Test
    fun `Blood attacks splash onto those next to the target`() {
        val (player, nex) = fight("blood")
        hitEveryTime()
        val close = fighter(player.tile.addX(1))
        val away = fighter(player.tile.addX(3))

        special(nex, player, "blood")
        tick(6)

        assertTrue(player.levels.get(Skill.Constitution) < 990)
        assertTrue(close.levels.get(Skill.Constitution) < 990)
        assertEquals(990, away.levels.get(Skill.Constitution))
    }

    @ParameterizedTest
    @CsvSource("true", "false")
    fun `Siphon only summons reavers until Cruor is called`(called: Boolean) {
        val (player, nex) = fight("blood")
        // Skip the rare chance of none
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until == 10) 9 else Random.Default.nextInt(until)
            override fun nextInt(from: Int, until: Int) = Random.Default.nextInt(from, until)
        })
        nex["nex_barrier"] = called

        special(nex, player, "siphon")
        tick(2)

        assertEquals(if (called) 0 else 2, NPCs.at(far.regionLevel).count { it["nex_summoned", false] })
    }

    @ParameterizedTest
    @CsvSource("true", "false")
    fun `Protecting from magic stops ice freezing`(protect: Boolean) {
        val (player, nex) = fight("ice")
        hitEveryTime()
        if (protect) {
            player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic")
        }

        special(nex, player, "ice")
        tick(6)

        assertTrue(player.levels.get(Skill.Constitution) < 990)
        assertEquals(!protect, player.frozen)
    }

    @ParameterizedTest
    @CsvSource("nex,97,90", "nex_soul_split,99,86", "nex_deflect_melee,99,90")
    fun `Final phase drains depend on her curse`(form: String, attack: Int, prayer: Int) {
        val (player, nex) = fight("zaros")
        player.levels.set(Skill.Prayer, 90)
        if (form != "nex") {
            nex.transform(form)
        }

        nex.hit(player, offensiveType = "damage", delay = 0, damage = 200)
        tick(2)

        assertEquals(attack, player.levels.get(Skill.Attack))
        assertEquals(prayer, player.levels.get(Skill.Prayer))
    }

    @Test
    fun `Soul split heals without a hitsplat`() {
        val (player, nex) = fight("zaros")
        nex.levels.set(Skill.Constitution, 5000)
        nex.transform("nex_soul_split")
        nex.visuals.hits.reset()

        nex.hit(player, offensiveType = "magic", damage = 200)

        assertEquals(5200, nex.levels.get(Skill.Constitution))
        assertFalse(nex.visuals.hits.needsReset())
    }

    @ParameterizedTest
    @CsvSource("smoke,200,200", "shadow,66,66", "ice,200,100", "blood,200,100", "zaros,200,160")
    fun `Players hit after the target take less in the later phases`(phase: String, first: Int, second: Int) {
        val (player, nex) = fight(phase)
        val other = fighter(player.tile.addY(1))
        nex.tele(player.tile.addX(3))
        rollInTurn(200)

        special(nex, player, phase)
        tick(6)

        assertEquals(listOf(first, second), listOf(player, other).map { 990 - it.levels.get(Skill.Constitution) })
    }

    @Test
    fun `Players after the target are hit from east to west then north to south`() {
        val (player, nex) = fight("zaros")
        val west = fighter(Tile(2915, 5203))
        val south = fighter(Tile(2925, 5194))
        val north = fighter(Tile(2925, 5212))
        val east = fighter(Tile(2935, 5203))
        player.tele(2925, 5193, 0)
        rollInTurn(100)

        special(nex, player, "zaros")
        tick(6)

        assertEquals(listOf(100, 80, 64, 51, 40), listOf(player, east, north, south, west).map { 990 - it.levels.get(Skill.Constitution) })
    }

    @Test
    fun `Drained levels come back with the next phase`() {
        val (player, nex) = fight("smoke")
        val defence = nex.levels.get(Skill.Defence)
        nex.levels.drain(Skill.Defence, 100)
        nex.setDrain(Skill.Defence, 10, 10)
        assertEquals(defence - 100, nex.levels.get(Skill.Defence))
        assertEquals(80, Prayer.effectiveLevelModifier(nex, Skill.Defence, accuracy = false, level = 100))
        val fumus = NPCs.add("fumus", Tile(2913, 5215))
        fumus["nex_exposed"] = true
        tick()

        fumus.levels.set(Skill.Constitution, 10)
        fumus.directHit(player, 10)
        tick(2)

        assertEquals("shadow", nex["nex_phase", ""])
        assertEquals(defence, nex.levels.get(Skill.Defence))
        assertEquals(100, Prayer.effectiveLevelModifier(nex, Skill.Defence, accuracy = false, level = 100))
    }

    @ParameterizedTest
    @CsvSource("ice", "zaros")
    fun `Magic runs out if enough players are hit`(phase: String) {
        val (player, nex) = fight(phase)
        val other = fighter(player.tile.addY(1))
        nex.tele(player.tile.addX(3))
        rollInTurn(1)

        special(nex, player, phase)
        tick(6)

        assertEquals(listOf(989, 990), listOf(player, other).map { it.levels.get(Skill.Constitution) })
    }

    @Test
    fun `Shadow damage is divided by distance`() {
        val (player, nex) = fight("shadow")
        nex.tele(2924, 5202, 0)
        // Next to her, then two and three tiles away
        val team = listOf(2923 to 5203, 2922 to 5203, 2921 to 5203).map { (x, y) -> fighter(Tile(x, y)) }
        player.tele(2913, 5193, 0)
        rollInTurn(274)

        special(nex, player, "shadow")
        tick(6)

        assertEquals(listOf(274, 137, 91), team.map { 990 - it.levels.get(Skill.Constitution) })
        assertEquals(990, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Deflect melee blocks melee and deals some of it back`() {
        val (player, nex) = fight("zaros")
        nex.transform("nex_deflect_melee")

        assertEquals(0, player.hit(nex, offensiveType = "slash", delay = 0, damage = 200))
        assertEquals(970, player.levels.get(Skill.Constitution))
        assertEquals(200, player.hit(nex, offensiveType = "range", delay = 0, damage = 200))
        assertEquals(970, player.levels.get(Skill.Constitution))

        nex.transform("nex_soul_split")
        assertEquals(200, player.hit(nex, offensiveType = "slash", delay = 0, damage = 200))
        assertEquals(970, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Darkness and traps take turns every four attacks`() {
        val (player, nex) = fight("shadow")
        val specials = mutableListOf<String?>()
        repeat(9) {
            nex.stop("nex_busy")
            CombatApi.prepare(nex, player)
            specials.add(nex["next_attack"])
            nex.start("nex_busy", 1000)
            tick(4)
        }

        assertEquals(listOf("embrace_darkness", null, null, null, "shadow_traps", null, null, null, "embrace_darkness"), specials)
    }

    @Test
    fun `Darkness only hurts those next to Nex`() {
        val (_, nex) = fight("shadow")
        val close = fighter(nex.tile.add(3, 1))
        val away = fighter(nex.tile.add(4, 1))

        special(nex, close, "embrace_darkness")
        tick(4)

        assertTrue(close.levels.get(Skill.Constitution) < 990)
        assertEquals(990, away.levels.get(Skill.Constitution))
    }

    /**
     * Attacks always land and nothing rare happens
     */
    private fun hitEveryTime() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
            override fun nextInt(from: Int, until: Int) = until - 1
            override fun nextDouble() = 0.3
        })
    }

    // She retaliates in between so the length decides what she's doing as she's free again
    @ParameterizedTest
    @CsvSource("4", "5", "6", "7")
    fun `Nex goes for the furthest player after a special even while being hit`(busy: Int) {
        val (player, nex) = fight("smoke")
        nex.start("nex_special_delay", 100)
        player.tele(nex.tile.add(3, 0))
        val tank = fighter(nex.tile.add(3, 1))
        val furthest = fighter(Tile(2936, 5215))
        nex.mode = EmptyMode
        nex.start("nex_busy", busy)
        repeat(busy + 2) {
            tank.hit(nex, offensiveType = "slash", delay = 0, damage = 10)
            tick()
        }
        hitEveryTime()
        // Stays with them rather than turning back to those who are now further away
        tick(8)

        assertEquals(furthest, nex.target)
        assertTrue(furthest.levels.get(Skill.Constitution) < 990)
    }

    @Test
    fun `Trapped players are hurt straight away and can't free themselves`() {
        val (player, nex) = fight("ice")
        special(nex, player, "ice_prison")
        tick(4)

        nex.hit(player, offensiveType = "damage", delay = 0, damage = 100)
        player.objectOption(GameObjects.getShape(player.tile.addX(1), 10)!!, "Attack")
        tick(2)

        assertEquals(890, player.levels.get(Skill.Constitution))
        assertTrue(stalagmite(player.tile.addX(1)))
        assertTrue(player.stunned)
    }

    @Test
    fun `Being stunned doesn't shorten a freeze`() {
        val (player, nex) = fight("ice")
        nex.freeze(player, 26)

        nex.stun(player, 6, delay = false)
        tick(10)

        assertFalse(player.stunned)
        assertTrue(player.hasClock("movement_delay"))
    }

    /**
     * Always hits, dealing each of [damage] in turn
     */
    private fun rollInTurn(vararg damage: Int) {
        var index = 0
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.0
            override fun nextInt(until: Int) = if (until == Nex.MAX_HIT + 1) damage[index++ % damage.size] else until - 1
        })
    }

    private fun stalagmite(tile: Tile) = GameObjects.getShape(tile, 10)?.id?.contains("stalagmite") == true

    private fun nex() = NPCs.at(far.regionLevel).first { it.id == "nex" }

    private fun mage(id: String) = NPCs.at(far.regionLevel).firstOrNull { it.id == id }

    private fun fighter(tile: Tile): Player {
        val player = createPlayer(tile)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)) {
            player.levels.set(skill, 99)
        }
        player.levels.set(Skill.Constitution, 990)
        return player
    }

    /**
     * Skip to a [phase] without Nex attacking on her own
     */
    private fun fight(phase: String): Pair<Player, NPC> {
        val player = fighter(far)
        tick(3)
        val nex = nex()
        nex["nex_phase"] = phase
        nex.start("nex_busy", 1000)
        return player to nex
    }

    private fun special(nex: NPC, target: Player, id: String) {
        CombatApi.attack(nex, target, "nex:$id")
        nex.start("nex_busy", 1000)
    }
}
