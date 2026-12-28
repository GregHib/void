package content.skill.woodcutting

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirementsToUse
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.carriesItem

object Hatchet {
    private val hatchets = listOf(
        Item("inferno_adze"),
        Item("volatile_clay_hatchet"),
        Item("sacred_clay_hatchet"),
        Item("dragon_hatchet"),
        Item("rune_hatchet"),
        Item("adamant_hatchet"),
        Item("mithril_hatchet"),
        Item("black_hatchet"),
        Item("steel_hatchet"),
        Item("iron_hatchet"),
        Item("bronze_hatchet"),
        // Dungeoneering
        Item("primal_hatchet_bound"),
        Item("primal_hatchet"),
        Item("promethium_hatchet_bound"),
        Item("promethium_hatchet"),
        Item("gorgonite_hatchet_bound"),
        Item("gorgonite_hatchet"),
        Item("katagon_hatchet_bound"),
        Item("katagon_hatchet"),
        Item("argonite_hatchet_bound"),
        Item("argonite_hatchet"),
        Item("zephyrium_hatchet_bound"),
        Item("zephyrium_hatchet"),
        Item("fractite_hatchet_bound"),
        Item("fractite_hatchet"),
        Item("kratonite_hatchet_bound"),
        Item("kratonite_hatchet"),
        Item("marmaros_hatchet_bound"),
        Item("marmaros_hatchet"),
        Item("bathus_hatchet_bound"),
        Item("bathus_hatchet"),
        Item("novite_hatchet_bound"),
        Item("novite_hatchet"),
    )

    fun best(player: Player): Item? = hatchets.firstOrNull { hasRequirements(player, it) && player.carriesItem(it.id) }

    fun hasRequirements(player: Player, hatchet: Item, message: Boolean = false): Boolean = player.hasRequirementsToUse(hatchet, message, setOf(Skill.Firemaking, Skill.Woodcutting))
}
