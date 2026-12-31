package content.area.asgarnia.burthorpe.warriors_guild

import content.skill.melee.attackAnimation
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * A dummy pops out of its hole and has to be hit with the attack style or type it asks for.
 * Ajjat is the room's controller: his timer raises and lowers the dummies.
 */
class DummyRoom : Script {

    // Each hole only ever holds its own type of dummy; controlled has two
    private val holes = mapOf(
        "accurate" to listOf(Tile(2856, 3554)),
        "slash" to listOf(Tile(2858, 3554)),
        "aggressive" to listOf(Tile(2860, 3553)),
        "controlled" to listOf(Tile(2855, 3552), Tile(2860, 3551)),
        "crush" to listOf(Tile(2859, 3549)),
        "stab" to listOf(Tile(2857, 3549)),
        "defensive" to listOf(Tile(2855, 3550)),
    )
    private val raised = mutableListOf<GameObject>()
    private var popped = false
    private var round = 0

    init {
        npcSpawn("ajjat") {
            softTimers.start("warriors_guild_dummies")
        }

        npcTimerStart("warriors_guild_dummies") { DOWN_TICKS }

        npcTimerTick("warriors_guild_dummies") {
            if (raised.isNotEmpty() && !popped) {
                popped = true
                for (dummy in raised) {
                    dummy.anim("warriors_guild_dummy_pop")
                }
                return@npcTimerTick DOWN_TICKS
            }
            // The next dummy is up as soon as the last one is gone
            popped = false
            for (dummy in raised) {
                if (GameObjects.findOrNull(dummy.tile, dummy.id) != null) {
                    GameObjects.remove(dummy)
                }
            }
            raised.clear()
            if (Players.none { it.tile in Areas["warriors_guild_dummy_room"] }) {
                return@npcTimerTick Timer.CONTINUE
            }
            round++
            val type = holes.keys.random(random)
            for (tile in holes.getValue(type)) {
                val hole = GameObjects.findOrNull(tile, "warriors_guild_hole_$type") ?: continue
                val dummy = hole.replace("warriors_guild_dummy_$type")
                dummy.anim("warriors_guild_dummy_rise")
                areaSound("warguild_dummies_up", tile)
                raised.add(dummy)
            }
            UP_TICKS
        }

        objectOperate("Hit", "warriors_guild_dummy_*") { (target) ->
            if (get("warriors_guild_dummy_round", -1) == round) {
                message("You have already hit a dummy this turn.")
                return@objectOperate
            }
            set("warriors_guild_dummy_round", round)
            val wanted = target.id.removePrefix("warriors_guild_dummy_")
            anim(attackAnimation())
            if (get("attack_style", "") != wanted && get("combat_style", "") != wanted) {
                gfx("warriors_guild_stunned")
                sound("stunned")
                message("You whack the dummy while using the wrong attack style.")
                delay(3)
                return@objectOperate
            }
            exp(Skill.Attack, 15.0)
            inc("warriors_guild_attack_tokens", 5, max = 65535)
            message("You whack the dummy successfully!")
        }
    }

    companion object {
        private const val UP_TICKS = 7
        private const val DOWN_TICKS = 1
    }
}
