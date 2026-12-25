package content.minigame.blast_furnace

import content.entity.combat.hit.directHit
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * The pedals which power the conveyor belt and the pump which heats the furnace, each used by one player at a time.
 */
class BlastFurnaceStations : Script {

    init {
        objectOperate("Pedal", "blast_furnace_pedals") { (target) ->
            if (!mount(target, Skill.Agility, "blast_furnace_pedalling")) {
                return@objectOperate
            }
            work("blast_furnace_pedalling", "blast_furnace_pedal") { pedal() }
        }

        objectOperate("Operate", "blast_furnace_pump") { (target) ->
            if (!mount(target, Skill.Strength, "blast_furnace_pumping")) {
                return@objectOperate
            }
            work("blast_furnace_pumping", "blast_furnace_pump") { pump(it) }
        }
    }

    private suspend fun Player.mount(target: GameObject, skill: Skill, clock: String): Boolean {
        if (!has(skill, 30, message = true)) {
            return false
        }
        if (Players.any { it !== this && it.hasClock(clock) }) {
            message("Someone else is already doing that.") // TODO proper message
            return false
        }
        start(clock, 3)
        target.remove()
        exactMoveDelay(target.tile, delay = 30, direction = Direction.WEST)
        return true
    }

    /**
     * Repeats [action] until it returns false or the player does something else.
     * The furnace only counts players with a running [clock], so nothing has to be undone when they leave.
     */
    private suspend fun Player.work(clock: String, animation: String, action: Player.(NPC) -> Boolean) {
        walkTrigger { clearAnim() }
        val station = tile
        var ticks = 0
        // Home teleports don't cancel the pause
        while (tile == station) {
            val foreman = BlastFurnace.foreman() ?: return
            if (!action(foreman)) {
                clearWalkTrigger()
                clearAnim()
                return
            }
            start(clock, 2)
            if (ticks++ % 10 == 0) {
                anim(animation)
            }
            pause(1)
        }
    }

    private fun Player.pedal(): Boolean {
        if (runEnergy == 0) {
            // https://runescape.wiki/w/Blast_Furnace?oldid=4005632#Trivia
            exactMove(Tile(1948, 4966), direction = Direction.WEST)
            message("You don't have enough energy left to pedal.") // TODO proper message
            return false
        }
        if (BlastFurnace.broken()) {
            return true
        }
        // Stops energy restoring at the same time
        set("last_energy_drain", GameLoop.tick)
        runEnergy -= 50 // https://oldschool.runescape.wiki/w/Pedals
        exp(Skill.Agility, 1.0)
        sound("blast_furnace_pedal")
        BlastFurnace.helped(this)
        return true
    }

    private fun Player.pump(foreman: NPC): Boolean {
        if (BlastFurnace.temperature(foreman) >= BlastFurnace.MAX_TEMPERATURE) {
            // https://web.archive.org/web/20110925152744/http://www.tip.it/runescape/?page=blast_furnace.htm
            foreman.say("You fools, you let it overheat!")
            message("A blast of hot air cooks you a bit.") // TODO proper message
            sound("blast_furnace_overheat")
            // Safe activity, https://web.archive.org/web/20091026181756/http://www.runescape.com/kbase/guid/blast_furnace
            directHit((levels.getMax(Skill.Constitution) / 5).coerceAtMost(levels.get(Skill.Constitution) - 1))
            return false
        }
        if (BlastFurnace.broken() || BlastFurnace.coke(foreman) == 0) {
            return true
        }
        exp(Skill.Strength, 2.0)
        sound("blast_furnace_pump")
        BlastFurnace.helped(this)
        return true
    }
}
