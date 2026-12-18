package world.gregs.voidps.engine.data.config

import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item

/**
 * @param skill skill type
 * @param level required skill level
 * @param xp experience gained in the process
 * @param requires items required
 * @param requiresOne one of these items is required, none are consumed (e.g. alternative tools)
 * @param one one of these items needs to be consumed
 * @param remove items to be consumed
 * @param add items created or by-products
 * @param fail by-products when unsuccessful
 * @param delay ticks before the process starts
 * @param ticks till the end of the process
 * @param type the dialogue type
 * @param chance success rate
 * @param animation to perform
 * @param graphic to perform
 * @param sound to play
 * @param message to send
 * @param failure message
 * @param question override for make-x question
 * @param maximum the maximum number of make-x allowed
 * @param members only can be made on members worlds
 * @param variable player variable which must be set to make
 * @param variableMessage message when [variable] isn't set
 */
data class ItemOnItemDefinition(
    val skill: Skill? = null,
    val level: Int = 1,
    val xp: Double = 0.0,
    val requires: List<Item> = emptyList(),
    val requiresOne: List<Item> = emptyList(),
    val one: List<Item> = emptyList(),
    val remove: List<Item> = emptyList(),
    val add: List<Item> = emptyList(),
    val fail: List<Item> = emptyList(),
    val delay: Int = 1,
    val ticks: Int = 0,
    val chance: IntRange = Level.SUCCESS,
    val type: String = "make",
    val animation: String = "",
    val graphic: String = "",
    val sound: String = "",
    val message: String = "",
    val failure: String = "",
    val requiresMessage: String = "",
    val question: String = "How many would you like to $type?",
    val maximum: Int = -1,
    val members: Boolean = false,
    val variable: String = "",
    val variableMessage: String = "",
) {

    companion object {
        val EMPTY = ItemOnItemDefinition(Skill.Attack)
    }
}
