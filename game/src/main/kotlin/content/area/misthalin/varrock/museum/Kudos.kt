package content.area.misthalin.varrock.museum

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound

/**
 * Points for helping out at the Varrock Museum
 */
val Player.kudos: Int
    get() = get("museum_kudos", 0)

fun Player.addKudos(amount: Int) {
    inc("museum_kudos", amount)
    sound("vm_gain_kudos")
}
