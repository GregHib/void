package world.gregs.voidps.engine.client.update

import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.update.iterator.TaskIterator
import world.gregs.voidps.engine.entity.Entity
import world.gregs.voidps.engine.entity.character.*
import world.gregs.voidps.engine.suspend.Suspension
import world.gregs.voidps.engine.suspend.resumeSuspension
import world.gregs.voidps.type.Tile

abstract class CharacterTask<C : Character>(
    private val iterator: TaskIterator<C>,
) : Runnable {

    abstract val characters: Iterable<C>

    open fun predicate(character: C): Boolean = true

    abstract fun run(character: C)

    override fun run() {
        iterator.run(this)
    }

    protected fun checkTileFacing(character: Character) {
        if (!character.visuals.moved && character.contains("face_entity")) {
            val any = character.remove<Any>("face_entity")!!
            if (any is Entity) {
                if (any !is Character || character.watching(any)) {
                    character.clearWatch()
                }
                character.face(any)
            } else if (any is Tile) {
                character.clearWatch()
                character.face(any)
            }
        }
    }

    protected fun checkDelay(character: Character) {
        if (character.delay > 1) {
            character.delay--
        } else if (character.delay != 1 || !resumesNextTick(character)) {
            character.delay = 0
            character.resumeSuspension()
        }
    }

    /**
     * A delay started before this point in the tick (e.g. by an instruction) would otherwise end a tick before its
     * suspension is resumed, letting the player's next click cancel the rest of the script.
     */
    private fun resumesNextTick(character: Character): Boolean {
        val suspension = character.suspension
        return suspension is Suspension.Delay && suspension.tick == GameLoop.tick + 1
    }

    companion object {
        const val DEBUG = false
    }
}
