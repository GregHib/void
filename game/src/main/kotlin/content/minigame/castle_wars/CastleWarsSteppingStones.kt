package content.minigame.castle_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.cantReach
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

class CastleWarsSteppingStones : Script {
    init {
        objectApproach("Jump-to", "castle_wars_steping_stone") { (target) ->
            approachRange(1)
            jump(target)
        }

        objectOperate("Jump-to", "castle_wars_steping_stone") { (target) ->
            jump(target)
        }
    }

    private suspend fun Player.jump(target: GameObject) {
        if (tile == target.tile) {
            return
        }
        val entry = entryTile(target.tile)
        if (entry != null && tile != entry && !onSteppingStone()) {
            walkToDelay(entry, forceWalk = true)
            if (tile != entry) {
                cantReach()
                return
            }
        }
        if (!tile.within(target.tile, 1)) {
            cantReach()
            return
        }
        val start = tile
        val direction = target.tile.delta(tile).toDirection()
        anim("stepping_stone_jump", delay = 20)
        exactMoveDelay(target.tile, startDelay = 30, delay = 45, direction = direction)
        if (tile == start) {
            return
        }
        sound("jump")
    }

    private fun Player.onSteppingStone(): Boolean {
        val stones = listOf(
            Tile(2420, 3123), Tile(2419, 3123), Tile(2419, 3124), Tile(2419, 3125), Tile(2418, 3125),
            Tile(2378, 3084), Tile(2378, 3085), Tile(2377, 3085), Tile(2377, 3086), Tile(2377, 3087), Tile(2377, 3088)
        )
        return tile in stones
    }

    private fun entryTile(stone: Tile): Tile? = when (stone) {
        Tile(2420, 3123) -> Tile(2420, 3122)
        Tile(2418, 3125) -> Tile(2418, 3126)
        Tile(2378, 3084) -> Tile(2378, 3083)
        Tile(2377, 3088) -> Tile(2377, 3089)
        else -> null
    }
}
