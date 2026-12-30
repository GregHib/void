package content.entity.player.inv.item

import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * The version of [animation] with the first of [tools] carried in hand, as sacred and volatile clay tools have their own.
 * Animations without one, like cutting logs with a clay fletching knife, are the same whichever tool is used
 */
fun Player.toolAnimation(animation: String, tools: List<String>): String {
    val tool = inventory.items.firstOrNull { it.id in tools && AnimationDefinitions.contains("${animation}_${it.id}") } ?: return animation
    return "${animation}_${tool.id}"
}
