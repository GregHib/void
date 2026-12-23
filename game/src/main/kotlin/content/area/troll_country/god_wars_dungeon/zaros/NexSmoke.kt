package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.busy
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.clear
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.drainCombat
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.shout
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.voice
import content.entity.combat.hit.directHit
import content.entity.effect.stun
import content.entity.effect.toxin.poison
import content.skill.prayer.isCurses
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class NexSmoke : Script {

    private val centre = Tile(2924, 5202)

    init {
        npcAttack("nex", "smoke") { target ->
            cast(this, target, "nex_smoke", "nex_smoke_travel", "nex_smoke_impact")
        }

        npcCombatAttack("nex") { (target, damage, _, _, spell) ->
            if (spell == "nex_smoke" && damage > 0) {
                poison(target, 88)
            }
        }

        npcAttack("nex", "virus") { target ->
            voice("nex_virus")
            infect(target as Player)
        }

        timerStart("nex_virus") { 3 }

        timerTick("nex_virus") {
            if (inc("nex_virus_pulses") > 5) {
                message("The smoke clouds around you dissipate.")
                return@timerTick Timer.CANCEL
            }
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            drainCombat(this)
            levels.drain(Skill.Prayer, 2) // 20 out of 990 at the time
            for (other in players()) {
                if (other != this && other.tile.within(tile, 1)) {
                    infect(other)
                }
            }
            Timer.CONTINUE
        }

        npcAttack("nex", "no_escape") {
            voice("nex_there_is")
            noEscape(this)
        }

        npcAttack("nex", "drag") {
            drag(this)
        }
    }

    /**
     * One cough, then drains and spreads every three ticks until it clears after eighteen. It doesn't deal any damage
     * and can be caught again straight away: https://youtu.be/K4wxNdm3NK8?t=40 and https://youtu.be/K4wxNdm3NK8?t=403
     */
    private fun infect(player: Player) {
        if (player.softTimers.contains("nex_virus")) {
            return
        }
        player.say("*Cough*")
        player["nex_virus_pulses"] = 0
        player.softTimers.start("nex_virus")
    }

    /**
     * Crouches for five ticks, disappears and flies back in down one of the four walkways
     * https://youtu.be/K4wxNdm3NK8?t=82
     */
    private fun noEscape(nex: NPC) {
        busy(nex, 8)
        val direction = Direction.cardinal.random(random)
        nex.queue("nex_vanish", 5) {
            nex.tele(centre.add(direction.delta.x * 10, direction.delta.y * 10))
            shout(nex, "NO ESCAPE!", "nex_no_escape")
            nex.queue("nex_no_escape", 1) {
                nex.anim("nex_fly")
                nex.exactMove(centre, delay = 30, direction = direction.inverse())
                for (player in players()) {
                    if (onWalkway(player.tile, direction)) {
                        throwBack(nex, player, direction)
                    }
                }
            }
        }
    }

    private fun onWalkway(tile: Tile, direction: Direction): Boolean {
        val x = tile.x - centre.x - 1
        val y = tile.y - centre.y - 1
        val along = x * direction.delta.x + y * direction.delta.y
        val across = if (direction.isHorizontal()) y else x
        return along in -1..12 && across in -1..1
    }

    private fun throwBack(nex: NPC, player: Player, direction: Direction) {
        // Hits of 394 to 686 were taken from one dash
        player.directHit(nex, random.nextInt(300, 701))
        val sideways = if (direction.isHorizontal()) player.tile.y - centre.y else player.tile.x - centre.x
        val landing = when (direction) {
            Direction.NORTH -> centre.add(sideways, -2)
            Direction.SOUTH -> centre.add(sideways, 4)
            Direction.EAST -> centre.add(-2, sideways)
            else -> centre.add(4, sideways)
        }
        player.steps.clear()
        player.anim("nex_thrown_back", override = true)
        player.exactMove(landing, delay = 45, direction = direction)
        disablePrayers(player, 8)
    }

    /**
     * Pulls whoever is furthest away in to land next to her
     * https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
     */
    private fun drag(nex: NPC) {
        val player = players().maxByOrNull { it.tile.distanceTo(nex.tile) } ?: return
        val landing = nex.tile.add(-1, -1).toCuboid(5, 5).filter { it !in nex.tile.toCuboid(3, 3) && clear(it) }.minByOrNull { it.distanceTo(player.tile) } ?: return
        player.message("Nex draws you in...")
        player.steps.clear()
        player.gfx("nex_drag")
        player.anim("nex_drag")
        player.exactMove(landing, delay = 60)
        // The chat box doesn't say they're stunned: https://youtu.be/K4wxNdm3NK8?t=53
        nex.stun(player, STUN_TICKS, delay = false, message = false)
        disablePrayers(player, 8)
    }

    companion object {
        // https://runescape.wiki/w/Stun?oldid=37016437
        const val STUN_TICKS = 6

        fun disablePrayers(player: Player, ticks: Int) {
            player["sever_ticks"] = ticks
            player.softTimers.start("sever")
            player.message("You've been injured and can't use ${if (player.isCurses()) "deflect curses" else "protection prayers"}!")
        }
    }
}
