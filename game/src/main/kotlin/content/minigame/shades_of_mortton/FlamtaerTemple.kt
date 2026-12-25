package content.minigame.shades_of_mortton

import content.area.morytania.mort_ton.Shades
import content.entity.combat.inCombat
import content.entity.combat.killer
import content.entity.gfx.areaGfx
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Repairing the temple of Flamtaer whilst loar shades knock it back down.
 * An unseen npc on the altar controls the temple; it holds how repaired each wall is and its timer directs the shades.
 * https://runescape.wiki/w/Shades_of_Mort'ton_(minigame)?oldid=3940664
 */
class FlamtaerTemple : Script {

    init {
        npcSpawn("flamtaer_temple") {
            hide = true
            mode = PauseMode
            softTimers.start("flamtaer_temple")
        }

        npcTimerStart("flamtaer_temple") { SHADE_ATTACK_TICKS }

        npcTimerTick("flamtaer_temple") {
            attackWalls(this)
            burnOut()
            Timer.CONTINUE
        }

        entered("flamtaer_temple") {
            set("flamtaer_repair_state", controller()?.let(::repairState) ?: 0)
            open("flamtaer_temple_overlay")
        }

        exited("flamtaer_temple") {
            close("flamtaer_temple_overlay")
        }

        objectOperate("Repair", "flamtaer_wall_*,flamtaer_corner_*") { (target) ->
            repair(target)
        }

        objectOperate("Reinforce", "flamtaer_wall_*,flamtaer_corner_*") { (target) ->
            repair(target)
        }

        npcDeath("loar_shadow") {
            var killer = killer
            if (killer is NPC && killer.ownerIndex != -1) {
                killer = Players.indexed(killer.ownerIndex)
            }
            if (killer is Player && tile in Areas["flamtaer_temple"]) {
                killer["flamtaer_sanctity"] = (killer["flamtaer_sanctity", 0] + KILL_SANCTITY).coerceAtMost(MAX_SANCTITY)
            }
        }

        variableSet("flamtaer_sanctity") { _, _, to ->
            val sanctity = to as? Int ?: 0
            set("flamtaer_sanctity_percent", sanctity / 10)
            if (sanctity > 0 && !softTimers.contains("flamtaer_sanctity")) {
                softTimers.start("flamtaer_sanctity")
            }
        }

        timerStart("flamtaer_sanctity") { SANCTITY_DRAIN_TICKS }

        timerTick("flamtaer_sanctity") {
            set("flamtaer_sanctity", (get("flamtaer_sanctity", 0) - 10).coerceAtLeast(0))
            if (get("flamtaer_sanctity", 0) == 0) Timer.CANCEL else Timer.CONTINUE
        }
    }

    private suspend fun Player.repair(target: GameObject) {
        if (!questCompleted("shades_of_mortton")) {
            message("You need to complete the Shades of Mort'ton quest to do that.") // TODO proper message
            return
        }
        if (!has(Skill.Crafting, 20, message = true)) {
            return
        }
        if (get("flamtaer_resources", 0) >= 100) {
            message("Your temple repair resource pool is full.")
        }
        while (awaitDialogues() && tile.distanceTo(target.tile) <= 1) {
            val flamtaer = inventory.contains("flamtaer_hammer")
            if (!flamtaer && !inventory.contains("hammer")) {
                message("You need a hammer to do that.") // TODO proper message
                break
            }
            depositMaterials()
            if (get("flamtaer_resources", 0) <= 0) {
                message("You don't have enough resources to repair the temple.") // TODO proper message
                break
            }
            val remaining = remaining("action_delay")
            if (remaining > 0) {
                pause(remaining)
                continue
            }
            face(target)
            anim("repair_temple")
            start("action_delay", REPAIR_TICKS)
            pause(REPAIR_TICKS)
            if (random.nextInt(100) >= if (flamtaer) FLAMTAER_HAMMER_CHANCE else HAMMER_CHANCE) {
                continue
            }
            // Three repairs for each 1% of resources
            if (inc("flamtaer_repairs") % 3 == 0) {
                dec("flamtaer_resources")
            }
            set("flamtaer_sanctity", (get("flamtaer_sanctity", 0) + REPAIR_SANCTITY).coerceAtMost(MAX_SANCTITY))
            exp(Skill.Crafting, 25.0)
            changeWall(controller() ?: break, target.tile, REPAIR_PROGRESS)
        }
        clearAnim()
    }

    /**
     * Each set of materials held is turned into 5% resources until the pool is full
     */
    private fun Player.depositMaterials() {
        while (get("flamtaer_resources", 0) < 100) {
            val beam = if (inventory.contains("timber_beam")) "timber_beam" else "plank"
            inventory.transaction {
                remove(beam)
                remove("limestone_brick")
                remove("swamp_paste", 5)
            }
            if (inventory.transaction.failed) {
                return
            }
            inc("flamtaer_resources", RESOURCES)
        }
    }

    private fun attackWalls(temple: NPC) {
        for (shade in NPCs.at(temple.tile.regionLevel)) {
            if (shade.id != "loar_shadow" || shade.dead || shade.hide || shade.inCombat || shade.tile.distanceTo(ALTAR) > SHADE_RANGE) {
                continue
            }
            val walls = WALLS.filter { temple[key(it), 0] > 0 }
            val wall = walls.firstOrNull { it.distanceTo(shade.tile) <= 1 }
            if (wall != null) {
                Shades.rise(shade)
                shade.face(wall)
                shade.anim("shade_attack_wall")
                changeWall(temple, wall, -SHADE_DAMAGE)
            } else if (walls.isNotEmpty()) {
                val target = walls.random(random)
                shade.walkTo(target.add((target.x - ALTAR.x) / 2, (target.y - ALTAR.y) / 2))
            }
        }
    }

    private fun changeWall(temple: NPC, tile: Tile, change: Int) {
        val progress = (temple[key(tile), 0] + change).coerceIn(0, 100)
        temple[key(tile)] = progress
        val wall = wall(tile) ?: return
        show(wall, "${wall.id.substringBeforeLast("_")}_${progress / 10}")
        update(temple)
    }

    private fun update(temple: NPC) {
        val state = repairState(temple)
        val altar = GameObjects.findOrNull(ALTAR) { it.id.startsWith("flamtaer_altar") } ?: return
        val players = Players.filter { it.tile in Areas["flamtaer_temple"] }
        for (player in players) {
            player["flamtaer_repair_state"] = state
        }
        if (state == 100 && altar.id == "flamtaer_altar_broken") {
            GameObjects.add("flamtaer_altar", ALTAR, altar.shape, altar.rotation)
            areaGfx("flamtaer_puff", ALTAR)
            for (player in players) {
                player.message("The holy fire altar appears sanctified, it can now be lit!")
                player.jingle("shades_of_mortton_temple_built")
            }
        } else if (state < 99 && altar.id != "flamtaer_altar_broken") {
            altar.remove()
            areaGfx("flamtaer_puff", ALTAR)
        }
    }

    /**
     * The fire has to be relit every so often
     */
    private fun burnOut() {
        // TODO how long the fire lasts is a guess, a minute on average
        if (random.nextInt(100 / SHADE_ATTACK_TICKS) != 0) {
            return
        }
        val altar = GameObjects.findOrNull(ALTAR, "flamtaer_altar_lit") ?: return
        GameObjects.add("flamtaer_altar", ALTAR, altar.shape, altar.rotation)
        areaGfx("flamtaer_puff", ALTAR)
    }

    private fun show(wall: GameObject, id: String) {
        if (wall.id == id) {
            return
        }
        if (id.endsWith("_0")) {
            wall.remove() // Shows the original rubble again
        } else {
            GameObjects.add(id, wall.tile, wall.shape, wall.rotation)
        }
    }

    private fun wall(tile: Tile) = GameObjects.findOrNull(tile) { it.id.startsWith("flamtaer_wall_") || it.id.startsWith("flamtaer_corner_") }

    private fun repairState(temple: NPC): Int = WALLS.sumOf { temple[key(it), 0] } / WALLS.size

    private fun controller(): NPC? = NPCs.findOrNull(ALTAR, "flamtaer_temple")

    private fun key(wall: Tile) = "flamtaer_wall_${wall.id}"

    companion object {
        private val ALTAR = Tile(3506, 3316)

        // Every tile around the altar except the doorway on the south side
        private val WALLS = (-2..2).flatMap { x -> (-2..2).map { y -> ALTAR.add(x, y) } }
            .filter { it.distanceTo(ALTAR) == 2 && it != ALTAR.addY(-2) }

        // The animation is just over 3 ticks long. Successful ones give 1.7% sanctity, use a third of 1% of resources
        // and build up the wall a stage https://youtu.be/YjFjAm0NepE?t=334
        // 76 xp for each 1% of resources https://web.archive.org/web/20111112152556/http://www.tip.it/runescape/?page=shades_of_mortton.htm
        // and around 12 xp per second with a flamtaer hammer https://runescape.wiki/w/Shades_of_Mort'ton_(minigame)?oldid=3940664
        // which is "approximately 75% faster" https://runescape.wiki/w/Flamtaer_hammer?oldid=3881398
        private const val FLAMTAER_HAMMER_CHANCE = 95
        private const val HAMMER_CHANCE = 54
        private const val REPAIR_TICKS = 4
        private const val REPAIR_PROGRESS = 10
        private const val REPAIR_SANCTITY = 17

        // Drains 1% every 30-50 seconds
        private const val SANCTITY_DRAIN_TICKS = 66
        private const val MAX_SANCTITY = 1000
        private const val KILL_SANCTITY = 20
        private const val RESOURCES = 5

        // TODO how often and how much shades damage the walls and from how far away they come are guesses
        private const val SHADE_ATTACK_TICKS = 6
        private const val SHADE_DAMAGE = 3
        private const val SHADE_RANGE = 12
    }
}
