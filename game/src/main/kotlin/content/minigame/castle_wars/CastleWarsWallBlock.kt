package content.minigame.castle_wars

import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.type.Tile

class CastleWarsWallBlock : Script {
    init {
        worldSpawn {
            Collisions.add(2374, 3118, 0, CollisionFlag.OBJECT or CollisionFlag.OBJECT_ROUTE_BLOCKER)
        }
    }
}
