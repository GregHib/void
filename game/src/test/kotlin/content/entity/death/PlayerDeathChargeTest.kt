package content.entity.death

import WorldTest
import content.bot.behaviour.loadout.addBotItem
import content.bot.behaviour.loadout.botItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.PlayerLevels
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class PlayerDeathChargeTest : WorldTest() {

    @Test
    fun `Bots are given chargeable items fully charged`() {
        val player = createPlayer()
        player.equipment.transaction { set(EquipSlot.Weapon.index, botItem("chaotic_rapier", 1)) }
        player.inventory.transaction { addBotItem("chaotic_maul", 1) }

        assertEquals(30_000, player.equipment[EquipSlot.Weapon.index].charges())
        assertEquals(30_000, player.inventory[0].charges())
    }

    @Test
    fun `Items kept on death keep their charges`() {
        val player = createPlayer(Tile(3222, 3218))
        player.experience.player = player
        player.levels.link(player, PlayerLevels(player.experience))
        player.equipment.transaction { set(EquipSlot.Weapon.index, botItem("chaotic_rapier", 1)) }

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertEquals("chaotic_rapier", player.inventory[0].id)
        assertEquals(30_000, player.inventory[0].charges())
    }
}
