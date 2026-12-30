package content.skill.woodcutting

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirementsToUse
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.equips

object Hatchet {
    private val hatchets = listOf(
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
        Item("inferno_adze"),
    )

    /**
     * The inferno adze is always used when wielded, but only as a last resort when carried so logs aren't burnt unintentionally.
     * https://web.archive.org/web/20110201/http://www.runescape.com/kbase/viewarticle.ws?article_id=790
     */
    fun best(player: Player): Item? = hatchets.last().takeIf { player.equips(it.id) && hasRequirements(player, it) } ?: hatchets.firstOrNull { hasRequirements(player, it) && player.carriesItem(it.id) }

    fun hasRequirements(player: Player, hatchet: Item, message: Boolean = false): Boolean = player.hasRequirementsToUse(hatchet, message, setOf(Skill.Firemaking, Skill.Woodcutting))
}
