package content.quest.member.tree_gnome_village

import content.entity.combat.Combat
import content.entity.player.dialogue.type.statement
import content.quest.questStage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Direction

class CrumbledWall : Script {

    init {
        objectOperate("Climb-over", "tree_gnome_village_crumbled_wall") { (target) ->
            val entering = tile.y <= target.tile.y
            if (entering && questStage("tree_gnome_village") < questStage("tree_gnome_village", "stronghold_open")) {
                message("You need to break through the wall with the ballista first.") // TODO proper message
                return@objectOperate
            }
            if (entering) {
                statement("The wall has been reduced to rubble. It should be possible to climb over the remains.")
            }
            climb(target, entering)
            if (entering && !get("tree_gnome_village_commander_met", false)) {
                confrontCommander()
            }
        }
    }

    private suspend fun Player.climb(target: GameObject, entering: Boolean) {
        val direction = if (entering) Direction.NORTH else Direction.SOUTH
        walkOverDelay(if (entering) target.tile else target.tile.add(Direction.NORTH))
        face(direction)
        delay()
        anim("climb_over_wall", delay = 30)
        exactMoveDelay(if (entering) target.tile.add(Direction.NORTH) else target.tile, 100, direction = direction, startDelay = 30)
    }

    private suspend fun Player.confrontCommander() {
        val commander = NPCs.at(tile.regionLevel).firstOrNull { it.id == "khazard_commander_battlefield" && it.tile.level == 0 && !it.dead } ?: return
        commander.say("What? How did you manage to get in here.")
        delay(2)
        say("I've come for the orb.")
        delay(2)
        commander.say("I'll never let you take it.")
        delay(2)
        set("tree_gnome_village_commander_met", true)
        Combat.combat(commander, this)
    }
}
