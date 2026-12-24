package world.gregs.voidps.engine.entity.character.mode.interact

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.Approachable
import world.gregs.voidps.engine.entity.Operation
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.obj.GameObject

data class PlayerOnObjectInteract(
    override val target: GameObject,
    override val option: String,
    val player: Player,
    var approachRange: Int? = null,
) : InteractOption(player, target, approachRange = approachRange ?: Approachable.objectRange(option, target.def(player).stringId)) {
    override fun hasOperate() = Operation.playerObject.containsKey("$option:${target.def(player).stringId}") || Operation.playerObject.containsKey("$option:*") || (!hasApproach() && intercept() != null)

    override fun hasApproach() = Approachable.playerObject.containsKey("$option:${target.def(player).stringId}") || Approachable.playerObject.containsKey("$option:*")

    override fun operate() {
        invoke(Operation.noDelays, Operation.playerObject)
    }

    override fun approach() {
        invoke(emptySet(), Approachable.playerObject)
    }

    private fun intercept() = Operation.objectIntercepts.firstOrNull { (condition, _) -> condition(player, this) }?.second

    private fun invoke(noDelays: Set<String>, map: Map<String, List<suspend Player.(PlayerOnObjectInteract) -> Unit>>) {
        Script.launch {
            val id = target.def(player).stringId
            if (!noDelays.contains("$option:$id") && !noDelays.contains("$option:*")) {
                player.arriveDelay()
            }
            val intercept = intercept()
            if (intercept != null) {
                intercept(player, this@PlayerOnObjectInteract)
                return@launch
            }
            for (block in map["$option:$id"] ?: map["$option:*"] ?: return@launch) {
                block(player, this@PlayerOnObjectInteract)
            }
        }
    }

    override fun toString(): String = "${player.name} ${player.tile} - $option:${target.def(player).stringId} target=$target"
}
