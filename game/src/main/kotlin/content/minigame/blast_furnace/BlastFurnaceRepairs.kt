package content.minigame.blast_furnace

import content.skill.smithing.Anvil
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace

class BlastFurnaceRepairs : Script {

    init {
        objectOperate("Repair", "blast_furnace_*_broken") { (target) ->
            repair(target)
        }

        itemOnObjectOperate("hammer,blast_fusion_hammer", "blast_furnace_*_broken") { (target) ->
            repair(target)
        }
    }

    private suspend fun Player.repair(target: GameObject) {
        if (!has(Skill.Crafting, 30, message = true)) {
            return
        }
        if (!Anvil.hasHammer(this)) {
            message("You need a hammer to do that.") // TODO proper message
            return
        }
        anim("smith_item")
        areaSound("blast_furnace_repair", target.tile, radius = 3)
        delay(1)
        if (!GameObjects.contains(target)) {
            return // Someone else fixed it first
        }
        target.replace(target.id.removeSuffix("_broken"))
        exp(Skill.Crafting, 50.0)
        BlastFurnace.helped(this)
    }
}
