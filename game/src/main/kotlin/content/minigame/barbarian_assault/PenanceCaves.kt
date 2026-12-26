package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Defenders can board up the caves the Penance come from for a while
 * https://oldschool.runescape.wiki/w/Penance_cave
 */
class PenanceCaves : Script {
    init {
        objectOperate("Block", "penance_cave") { (target) ->
            block(this, target)
        }

        objectOperate("Fix", "penance_cave_broken") { (target) ->
            block(this, target)
        }

        itemOnObjectOperate("hammer,logs", "penance_cave,penance_cave_broken") { (target) ->
            block(this, target)
        }

        // "Any player can demolish the barricade"
        objectOperate("Demolish", "penance_cave_blocked") { (target) ->
            val wave = penanceWave ?: return@objectOperate
            anim("penance_cave_smash")
            sound("penance_cave_smash")
            delay(2)
            smash(wave, target)
        }
    }

    private suspend fun block(player: Player, target: GameObject) {
        val wave = player.penanceWave ?: return
        val kind = kind(wave, target.tile) ?: return
        if (!RunnerTraps.canBuild(player, wave)) {
            return
        }
        player.anim("penance_cave_block")
        player.sound("penance_cave_block")
        // As long as a trap takes, no recording shows one being built
        player.delay(RunnerTraps.REPAIR_TICKS)
        if (wave.over || kind in wave.blocked || !player.inventory.remove("logs")) {
            return
        }
        cave(wave, kind)?.replace("penance_cave_blocked")
        wave.blocked[kind] = wave.ticks + BLOCKED_TICKS
        player.message("You barricade the cave.") // TODO proper message
    }

    companion object {
        // "Barricades stop the Penance creatures from appearing for over ten seconds"
        // https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Defender
        private const val BLOCKED_TICKS = 20
        private val CAVES = listOf(Tile(17, 47), Tile(23, 48), Tile(35, 48), Tile(41, 47))

        /**
         * Which of the Penance come out of the cave at [tile]
         */
        private fun kind(wave: PenanceWave, tile: Tile): String? {
            val local = wave.local(tile)
            return PenanceWave.KINDS.firstOrNull { wave.arena.tile(it).x in local.x..local.x + 2 }
        }

        private fun cave(wave: PenanceWave, kind: String): GameObject? {
            val x = wave.arena.tile(kind).x
            val offset = CAVES.first { x in it.x..it.x + 2 }
            return GameObjects.findOrNull(wave.tile(offset)) { it.id.startsWith("penance_cave") }
        }

        private fun smash(wave: PenanceWave, cave: GameObject) {
            val kind = kind(wave, cave.tile) ?: return
            if (wave.blocked.remove(kind) == null) {
                return
            }
            cave.replace("penance_cave_broken")
        }

        /**
         * The Penance break through in the end
         */
        fun check(wave: PenanceWave) {
            for (kind in wave.blocked.filterValues { wave.ticks >= it }.keys) {
                val cave = cave(wave, kind) ?: continue
                areaSound("penance_cave_smash", cave.tile, radius = 10)
                smash(wave, cave)
            }
        }
    }
}
