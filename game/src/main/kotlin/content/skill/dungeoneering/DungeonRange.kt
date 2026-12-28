package content.skill.dungeoneering

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * Cooking ranges are filled with branches and then lit with a tinderbox.
 * The recordings do both by clicking the range, in this revision ranges have no options.
 */
class DungeonRange : Script {

    init {
        itemOnObjectOperate("*_branches", "rand_range_empty_*") { (target, item) ->
            fill(target, item.id)
        }

        itemOnObjectOperate("tinderbox_dungeoneering", "rand_range_logs_*") { (target) ->
            light(target)
        }
    }

    private suspend fun Player.fill(target: GameObject, branches: String) {
        val row = Rows.getOrNull("firemaking.$branches") ?: return
        // TODO is the level needed to fill the range or only to light it? And proper message
        if (!has(Skill.Firemaking, row.int("level"), true)) {
            return
        }
        val tier = row.int("fire_tier")
        face(target)
        anim("dungeon_range_logs_$tier")
        pause(1)
        // Another party member could have filled it
        if (!GameObjects.contains(target) || !inventory.remove(branches)) {
            return
        }
        message("You place the logs inside the range, ready to be lit.", ChatType.Filter)
        target.replace("rand_range_logs_${tier}_${target.id.removePrefix("rand_range_empty_")}")
    }

    private fun Player.light(target: GameObject) {
        val (tier, theme) = target.id.removePrefix("rand_range_logs_").split("_")
        val row = Tables.get("firemaking").rows().firstOrNull { it.intOrNull("fire_tier") == tier.toInt() } ?: return
        if (!has(Skill.Firemaking, row.int("level"), true)) { // TODO proper message
            return
        }
        face(target)
        anim("dungeon_range_light")
        // TODO can lighting fail? All 9 recorded attempts succeeded
        message("The fire catches and the range begins to heat up.", ChatType.Filter)
        // TODO the first two recordings gave the full experience and the later seven gave none, why?
        exp(Skill.Firemaking, row.int("xp") / 10.0)
        // TODO confirm how long ranges stay lit, five recordings lasted 85 to 247 ticks longer than the shortest fire of the same tier
        val ticks = row.intRange("fire_ticks").random(random) + random.nextInt(MIN_EXTRA_TICKS, MAX_EXTRA_TICKS + 1)
        // Emptied first so the range is empty again once it burns out, instead of being refilled
        val empty = target.replace("rand_range_empty_$theme")
        empty.replace("rand_range_lit_${tier}_$theme", ticks = ticks)
    }

    companion object {
        private const val MIN_EXTRA_TICKS = 80
        private const val MAX_EXTRA_TICKS = 240
    }
}
