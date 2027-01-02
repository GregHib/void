package content.skill.magic.spell

import FakeRandom
import WorldTest
import content.entity.combat.hit.hit
import content.entity.effect.frozen
import content.skill.prayer.getActivePrayerVarKey
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.GraphicDefinitions
import world.gregs.voidps.engine.data.definition.SoundDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.login.protocol.encode.playSoundEffect
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom

internal class SpellSplashTest : WorldTest() {

    @ParameterizedTest
    @ValueSource(strings = ["wind_strike", "ice_barrage", "saradomin_strike", "bind", "curse", "teleport_block"])
    fun `Missed spells splash`(spell: String) {
        miss()
        val player = createPlayer(emptyTile)
        val target = target()

        player.hit(target, offensiveType = "magic", spell = spell)

        assertEquals(listOf("spell_splash"), graphics(target))
    }

    @Test
    fun `Spells which hit for zero play their impact`() {
        val player = createPlayer(emptyTile)
        val target = target()

        player.hit(target, offensiveType = "magic", spell = "ice_barrage", damage = 0)

        assertEquals(listOf("ice_barrage_impact"), graphics(target))
    }

    @ParameterizedTest
    @CsvSource(
        "ice_barrage,spell_splash",
        "blood_rush,blood_rush_splash",
        "saradomin_strike,saradomin_strike_splash",
    )
    fun `Missed spells play a splash sound`(spell: String, sound: String) {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.SoundEncoderKt")
        try {
            miss()
            val (player, client) = createClient("caster", emptyTile)
            val sounds: SoundDefinitions = get()

            player.hit(target(), offensiveType = "magic", spell = spell)
            tick(5)

            verify(exactly = 1) { client.playSoundEffect(sounds.get(sound).id, any(), any(), any(), any()) }
            verify(exactly = 0) { client.playSoundEffect(sounds.get("${spell}_impact").id, any(), any(), any(), any()) }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.SoundEncoderKt")
        }
    }

    @Test
    fun `Protection prayers don't turn a miss into a hit`() {
        miss()
        val player = createPlayer(emptyTile)
        val target = target()
        target.addVarbit(target.getActivePrayerVarKey(), "protect_from_magic")

        player.hit(target, offensiveType = "magic", spell = "bind")

        assertFalse(target.frozen)
        assertEquals(listOf("spell_splash"), graphics(target))
    }

    @Test
    fun `Charge doesn't turn a missed god spell into a hit`() {
        miss()
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Weapon.index, "saradomin_staff")
        player.equipment.set(EquipSlot.Cape.index, "saradomin_cape")
        player.start("charge", 60, epochSeconds())
        val target = target()

        player.hit(target, offensiveType = "magic", spell = "saradomin_strike")

        assertEquals(listOf("spell_splash"), graphics(target))
        assertEquals(990, target.levels.get(Skill.Constitution))
    }

    @ParameterizedTest
    @CsvSource(
        "battle_mage_saradomin,saradomin_strike",
        "kolodion_ogre,claws_of_guthix",
        "dark_wizard_water,confuse",
    )
    fun `Npc spells splash once`(id: String, attack: String) {
        miss()
        val target = target()
        val npc = createNPC(id, target.tile.addY(4))
        npc["next_attack"] = attack
        npc.start("action_delay", 10) // Only attack once

        CombatApi.swing(npc, target, "magic")

        assertEquals(listOf("spell_splash"), graphics(target))
    }

    private fun target(): Player = createPlayer(emptyTile.addY(4)) {
        it.levels.set(Skill.Constitution, 990)
    }

    private fun miss() {
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 1.0
        })
    }

    /**
     * Names of all the splash and impact graphics played on [target] until every hit has landed
     */
    private fun graphics(target: Character): List<String> {
        val names = listOf("spell_splash", "wind_strike_impact", "ice_barrage_impact", "saradomin_strike_impact", "claws_of_guthix_impact", "bind_impact", "curse_impact", "teleport_block_impact", "confuse_impact")
            .associateBy { GraphicDefinitions.get(it).id }
        val played = mutableListOf<String>()
        repeat(6) {
            for (graphic in listOf(target.visuals.secondaryGraphic, target.visuals.primaryGraphic)) {
                played.add(names[graphic.id] ?: continue)
            }
            tick()
        }
        return played
    }
}
