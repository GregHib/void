package content.skill.constitution.drink

import content.area.wilderness.inWilderness
import content.entity.combat.hit.directHit
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.*
import java.util.concurrent.TimeUnit

class Overload : Script {

    val skills = listOf(
        Skill.Attack,
        Skill.Strength,
        Skill.Defence,
        Skill.Magic,
        Skill.Ranged,
    )

    init {
        playerSpawn {
            if (get("overload_refreshes_remaining", 0) > 0) {
                timers.restart("overload")
            }
        }

        playerDeath {
            set("overload_refreshes_remaining", 0)
        }

        timerStart("overload", ::start)
        timerTick("overload", ::tick)
        timerStop("overload", ::stop)

        timerStart("overload_hits") { 2 }
        timerTick("overload_hits", ::hitTick)
        timerStop("overload_hits") { clear("overload_hits_remaining") }

        consumable("overload*") {
            if (inWilderness) {
                message("You cannot drink an overload potion while you're in the wilderness.", ChatType.Game)
                false
            } else if (timers.contains("overload")) {
                message("You may only use this potion every five minutes.")
                false
            } else if (levels.get(Skill.Constitution) < 500) {
                message("You need more than 500 life points to survive the power of overload.")
                false
            } else {
                true
            }
        }

        entered("wilderness") {
            // Instances of the wilderness, such as the classic clan wars arena, aren't dangerous
            if (!inWilderness || !timers.contains("overload")) {
                return@entered
            }
            for (skill in skills) {
                val max = levels.get(skill)
                val offset = levels.getOffset(skill)
                val superBoost = (max * if (skill == Skill.Ranged) 0.1 else 0.15).toInt() + (if (skill == Skill.Ranged) 4 else 5)
                if (offset > superBoost) {
                    levels.drain(skill, offset - superBoost)
                }
            }
        }
    }

    fun start(player: Player, restart: Boolean): Int {
        if (restart) {
            return TimeUnit.SECONDS.toTicks(15)
        }
        applyBoost(player)
        hit(player)
        player["overload_hits_remaining"] = 4
        player.softTimers.start("overload_hits")
        return TimeUnit.SECONDS.toTicks(15)
    }

    fun hit(player: Player) {
        player.directHit(100)
        player.anim("overload")
        player.gfx("overload")
    }

    fun hitTick(player: Player): Int {
        hit(player)
        return if (player.dec("overload_hits_remaining") <= 0) Timer.CANCEL else Timer.CONTINUE
    }

    fun tick(player: Player): Int {
        if (player.dec("overload_refreshes_remaining") <= 0) {
            return Timer.CANCEL
        }
        if (!player.inWilderness) {
            applyBoost(player)
        }
        return Timer.CONTINUE
    }

    fun stop(player: Player, logout: Boolean) {
        if (logout) {
            return
        }
        removeBoost(player)
        player.levels.restore(Skill.Constitution, 500)
        player.message("<dark_red>The effects of overload have worn off and you feel normal again.")
        player["overload_refreshes_remaining"] = 0
    }

    fun applyBoost(player: Player) {
        for (skill in skills) {
            player.extremeBoost(skill)
        }
    }

    fun removeBoost(player: Player) {
        for (skill in skills) {
            reset(player, skill)
        }
    }

    fun reset(player: Player, skill: Skill) {
        if (player.levels.getOffset(skill) > 0) {
            player.levels.clear(skill)
        }
    }
}
