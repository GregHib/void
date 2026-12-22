package world.gregs.voidps.engine.entity.character.mode.interact

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.Approachable
import world.gregs.voidps.engine.entity.Operation
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

data class PlayerOnNPCInteract(
    override val target: NPC,
    override val option: String,
    val player: Player,
) : InteractOption(player, target) {
    // A transformed npc (e.g. a familiar's wilderness "<id>_combat" form) falls back to its base
    // id's handlers when the transform has none of its own for the option.
    override fun hasOperate() = Operation.playerNpc.containsKey("$option:${target.def(player).stringId}") || Operation.playerNpc.containsKey("$option:${target.id}") || Operation.playerNpc.containsKey("$option:*") || (!hasApproach() && intercept() != null)

    override fun hasApproach() = Approachable.playerNpc.containsKey("$option:${target.def(player).stringId}") || Approachable.playerNpc.containsKey("$option:${target.id}") || Approachable.playerNpc.containsKey("$option:*")

    override fun operate() {
        invoke(Operation.playerNpc)
    }

    override fun approach() {
        invoke(Approachable.playerNpc)
    }

    private fun intercept() = Operation.npcIntercepts.firstOrNull { (condition, _) -> condition(player, this) }?.second

    private fun invoke(map: Map<String, List<suspend Player.(PlayerOnNPCInteract) -> Unit>>) {
        Script.launch {
            val intercept = intercept()
            if (intercept != null) {
                intercept(player, this@PlayerOnNPCInteract)
                return@launch
            }
            for (block in map["$option:${target.def(player).stringId}"] ?: map["$option:${target.id}"] ?: map["$option:*"] ?: return@launch) {
                block(player, this@PlayerOnNPCInteract)
            }
        }
    }

    override fun toString(): String = "${player.name} ${player.tile} - $option:${target.def(player).stringId} target=$target"
}
