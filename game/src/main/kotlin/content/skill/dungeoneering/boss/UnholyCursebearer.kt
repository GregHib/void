package content.skill.dungeoneering.boss

import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.Timer

/**
 * https://runescape.wiki/w/Unholy_cursebearer
 */
class UnholyCursebearer : Script {
    init {
        npcCombatPrepare("rand_undead_archmage_*") {
            for (player in dungeonRoomPlayers()) {
                player.softTimers.startIfAbsent("undead_rot")
            }
            true
        }

        npcCondition("unholy_cursebearer_distant") { target -> target.tile.distanceTo(tile, size, size) > 1 }

        npcAttack("unholy_cursebearer", "blast") { target ->
            blast(target, delay = 60, height = 47, endHeight = 31, curve = 16)
        }

        npcAttack("unholy_cursebearer", "blasts") { target ->
            blast(target, delay = 30, height = 47, endHeight = 66, curve = 15)
        }

        timerStart("undead_rot") {
            message("An undead rot starts to work at your body.")
            10
        }

        timerTick("undead_rot", ::rot)

        timerStop("undead_rot") {
            clear("undead_rot_stage")
        }

        objectOperate("Recharge-stats", "unholy_font") {
            // https://runescape.wiki/w/Unholy_cursebearer
            // The fonts can only be used after the rot has taken effect
            if (!contains("undead_rot_stage")) {
                message("You have no need to do that.") // TODO proper message
                return@objectOperate
            }
            clear("undead_rot_stage")
            for (skill in combatSkills) {
                levels.restore(skill, levels.getMax(skill))
            }
            message("You recharge your stats at the font.") // TODO proper message and anim
            val boss = cursebearer() ?: return@objectOperate
            boss.directHit(boss.levels.getMax(Skill.Constitution) / 8, "healed")
        }
    }

    /**
     * The players iban blast travels too quickly to be seen from up close
     */
    private fun NPC.blast(target: Character, delay: Int, height: Int, endHeight: Int, curve: Int) {
        val distance = target.tile.distanceTo(tile, size, size)
        shoot("iban_blast", target, delay = delay, flightTime = 20 + 10 * distance, height = height, endHeight = endHeight, curve = curve)
    }

    private fun rot(player: Player): Int {
        if (player.dead || player.cursebearer() == null) {
            return Timer.CANCEL
        }
        val stage = player.inc("undead_rot_stage")
        for (skill in combatSkills) {
            player.levels.drain(skill, stage) // Guess
        }
        // 10, 30, 50, 70..
        player.gfx("undead_rot")
        player.damage(stage * 20 - 10)
        return Timer.CONTINUE
    }

    private fun Player.cursebearer(): NPC? {
        for (zone in dungeonRoomBounds().toZones(tile.level)) {
            return NPCs.at(zone).firstOrNull { it.id.startsWith("rand_undead_archmage_") && !it.dead } ?: continue
        }
        return null
    }

    private val combatSkills = listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)
}
