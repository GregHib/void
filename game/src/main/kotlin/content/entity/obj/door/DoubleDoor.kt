package content.entity.obj.door

import content.entity.obj.Replace
import content.entity.obj.door.Door.closed
import content.entity.obj.door.Door.isDoor
import content.entity.obj.door.Door.opened
import content.entity.obj.door.Gate.isGate
import world.gregs.voidps.cache.definition.data.ObjectDefinition
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.equals

object DoubleDoor {
    /**
     * Get the neighbouring door given either one of the door [gameObject]'s
     */
    fun get(player: Player, gameObject: GameObject, def: ObjectDefinition, clockwise: Int): GameObject? {
        var orientation = Direction.cardinal[gameObject.rotation(clockwise)]
        var door = GameObjects.getShape(gameObject.tile.add(orientation.delta), gameObject.shape)
        if (door != null && door.def(player).isDoor()) {
            return door
        }
        orientation = orientation.inverse()
        door = GameObjects.getShape(gameObject.tile.add(orientation.delta), gameObject.shape)
        if (door != null && door.def(player).isDoor()) {
            return door
        }
        if (def.isGate()) {
            orientation = orientation.rotate(2)
            door = GameObjects.getShape(gameObject.tile.add(orientation.delta), gameObject.shape)
            if (door != null && door.def(player).isGate()) {
                return door
            }
            orientation = orientation.inverse()
            door = GameObjects.getShape(gameObject.tile.add(orientation.delta), gameObject.shape)
            if (door != null && door.def(player).isGate()) {
                return door
            }
        }
        return null
    }

    /**
     * Open a pair of double doors [obj] and [double]
     */
    fun open(
        player: Player,
        obj: GameObject,
        def: ObjectDefinition,
        double: GameObject,
        ticks: Int,
        collision: Boolean = true,
        onRevert: (() -> Unit)? = null,
        convert: (ObjectDefinition) -> String = { it.opened },
    ) {
        val delta = obj.tile.delta(double.tile)
        val dir = Direction.cardinal[obj.rotation]
        val flip = dir.delta.equals(delta.x.coerceIn(-1, 1), delta.y.coerceIn(-1, 1))
        if (def.isGate()) {
            Gate.replace(player, obj, double, flip, ticks, collision, convert, 3, 1, 1, onRevert)
        } else {
            Replace.objects(
                obj, convert(def), Door.tile(obj, 1), obj.rotation(if (flip) 1 else 3),
                double, convert(double.def(player)), Door.tile(double, 1), double.rotation(if (flip) 3 else 1),
                ticks,
                collision,
                onRevert,
            )
        }
    }

    /**
     * Close a pair of double doors [obj] and [double]
     */
    fun close(
        player: Player,
        obj: GameObject,
        def: ObjectDefinition,
        double: GameObject,
        ticks: Int,
        collision: Boolean = true,
        onRevert: (() -> Unit)? = null,
        convert: (ObjectDefinition) -> String = { it.closed },
    ) {
        val delta = obj.tile.delta(double.tile)
        val dir = Direction.cardinal[obj.rotation]
        val flip = dir.delta.equals(delta.x.coerceIn(-1, 1), delta.y.coerceIn(-1, 1))
        if (def.isGate()) {
            Gate.replace(player, obj, double, flip, ticks, collision, convert, 1, 2, 3, onRevert)
        } else {
            val mirror = def.mirrored
            Replace.objects(
                obj,
                convert(def),
                Door.tile(obj, if (mirror) 2 else 0),
                obj.rotation(if (flip || mirror) 1 else 3),
                double,
                convert(double.def),
                Door.tile(double, if (mirror) 0 else 2),
                double.rotation(if (flip || mirror) 3 else 1),
                ticks,
                collision,
                onRevert,
            )
        }
    }

    private fun GameObject.rotation(clockwise: Int) = rotate(rotation, clockwise)

    private fun rotate(rotation: Int, clockwise: Int) = (rotation + clockwise) and 0x3
}
