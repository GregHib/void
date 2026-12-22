package content.area.karamja.kharazi_jungle

import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.carriesItem

/**
 * The jungle's edge is overgrown, the only way in or out is to cut through its trees and bushes.
 * https://runescape.wiki/w/Jungle_tree
 */
class KharaziJungle : Script {

    private val machetes = listOf("red_topaz_machete", "jade_machete", "opal_machete", "machete")

    init {
        objectOperate("Chop-down", "jungle_bush,jungle_bush_2") { (target) ->
            chopBush(target)
        }
    }

    /**
     * https://runescape.wiki/w/Jungle_bush
     */
    private suspend fun Player.chopBush(bush: GameObject) {
        val machete = machetes.firstOrNull { carriesItem(it) }
        if (machete == null) {
            message("You need a machete to cut your way through this dense jungle bush.")
            return
        }
        message("You swing your machete at the jungle plant.")
        do {
            anim("${machete}_chop")
            pause(3)
            if (!GameObjects.contains(bush)) {
                clearAnim()
                return
            }
        } while (!Level.success(levels.get(Skill.Woodcutting), CHANCE))
        clearAnim()
        bush.replace("jungle_bush_stump", ticks = REGROW_TICKS)
        addOrDrop("logs")
        exp(Skill.Woodcutting, 100.0)
        message("You hack your way through the jungle bush.")
        pushThrough(this, bush)
    }

    companion object {
        // Guessed, bushes are only known to "take a surprising amount of time"
        private val CHANCE = 16..64
        private const val REGROW_TICKS = 20

        /**
         * Steps into the gap left by a [plant] which has been cut down.
         */
        suspend fun pushThrough(player: Player, plant: GameObject) {
            player.walkOverDelay(plant.nearestTo(player.tile))
            player.message("You move deeper into the jungle.")
        }
    }
}
