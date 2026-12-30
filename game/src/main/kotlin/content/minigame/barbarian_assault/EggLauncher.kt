package content.minigame.barbarian_assault

import content.entity.combat.hit.directHit
import content.entity.effect.stunned
import content.entity.player.dialogue.type.statement
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * "Click on it then select a type of Penance creature and a type of egg to fire"
 * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
 */
class EggLauncher : Script {
    init {
        interfaceOption("Close", "egg_launcher:close") {
            close("egg_launcher")
        }

        objectOperate("Shoot", "egg_launcher_barbarian_assault") { (target) ->
            val wave = penanceWave ?: return@objectOperate
            if (wave.eggs.values.sum() == 0) {
                // https://youtu.be/6r_1oR4SFFY?t=1268
                statement("There are no eggs in the hopper.")
                return@objectOperate
            }
            set("egg_launcher_tile", target.tile.id)
            open("egg_launcher")
        }

        interfaceOpened("egg_launcher") {
            refresh(this, penanceWave ?: return@interfaceOpened)
        }

        interfaceOption("Select", "egg_launcher:*") {
            val (target, egg) = it.component.split("_", limit = 2)
            val type = EGGS[egg] ?: return@interfaceOption
            fire(this, target, type)
        }

        objectOperate("Load", "egg_hopper*") {
            load(this, LOADED)
        }

        itemOnObjectOperate("green_egg,red_egg,blue_egg,omega_egg", "egg_hopper*") { (_, item) ->
            load(this, listOf(item.id))
        }

        objectOperate("Look-in", "egg_hopper*") {
            val wave = penanceWave ?: return@objectOperate
            // TODO proper messages
            val held = LOADED.filter { wave.eggs.getOrDefault(it, 0) > 0 }
            if (held.isEmpty()) {
                message("There are no eggs in the hopper.")
                return@objectOperate
            }
            message("The hopper holds ${held.joinToString { "${wave.eggs[it]} ${it.removeSuffix("_egg")}" }} ${"egg".plural(held.sumOf { wave.eggs.getValue(it) })}.")
        }
    }

    /**
     * Both launchers share the same eggs, no more than five of each https://oldschool.runescape.wiki/w/Egg_launcher
     */
    private fun load(player: Player, types: List<String>) {
        val wave = player.penanceWave ?: return
        if (wave.role(player) != "collector") {
            player.message("You need to be a Collector to load eggs.") // https://youtu.be/63MEdRRLojE?t=504
            return
        }
        // https://youtu.be/sa6sO8TDJdA?t=172
        var full = false
        var loaded = 0
        for (type in types) {
            val held = wave.eggs.getOrDefault(type, 0)
            var space = MAXIMUM - held
            val bag = player["collection_bag_$type", 0]
            if (space <= 0) {
                if (bag > 0 || player.inventory.contains(type)) {
                    full = true
                    player.message("You can't load any more ${name(type)} eggs.")
                }
                continue
            }
            val carried = player.inventory.removeToLimit(type, space)
            space -= carried
            val bagged = minOf(bag, space)
            if (bagged > 0) {
                player.dec("collection_bag_$type", bagged)
            }
            wave.eggs[type] = held + carried + bagged
            loaded += carried + bagged
        }
        if (loaded == 0) {
            if (!full) {
                player.message("You don't have any eggs to load.") // TODO proper message
            }
            return
        }
        // https://youtu.be/bMMjy8vOPEk?t=726
        player.message(if (types == listOf("omega_egg")) "The omega egg has been loaded into the hopper." else "You load the hopper.")
        player.anim("egg_hopper_load")
        player.sound("egg_hopper_load")
        update(wave)
    }

    private suspend fun fire(player: Player, kind: String, egg: String) {
        val wave = player.penanceWave ?: return
        val launcher = Tile(player["egg_launcher_tile"] ?: return)
        if (!player.tile.within(launcher, 2)) {
            player.close("egg_launcher")
            return
        }
        if (wave.eggs.getOrDefault(egg, 0) <= 0) {
            player.statement("There are no more ${name(egg)} eggs left.") // https://youtu.be/sa6sO8TDJdA?t=267
            return
        }
        // "It can be fired once every 3-4 seconds depending on how far the egg must fly", but not for omega eggs
        if (egg != "omega_egg" && player.hasClock("egg_launcher")) {
            return
        }
        val target = target(wave, kind, launcher)
        if (target == null) {
            // https://youtu.be/7DARxffD5dk?t=645
            player.statement("There are no targetable Penance ${kind.replaceFirstChar { it.uppercase() }}s within firing range.")
            return
        }
        if (kind == "queen" && !wave.cleared) {
            // "It is required that all other Penance monsters, excluding spawns, are killed" https://runescape.wiki/w/Penance_Queen?oldid=5083451
            // https://youtu.be/Cg4dLFlDTc4?t=718
            player.statement("You can't attack the Queen until you have killed all the other Penance!")
            return
        }
        wave.eggs[egg] = wave.eggs.getValue(egg) - 1
        update(wave)
        val distance = launcher.distanceTo(target.tile)
        val ticks = if (distance > 9) {
            6
        } else if (distance > 3) {
            5
        } else {
            4
        }
        player.start("egg_launcher", ticks)
        // Leans on the cannon wherever it's aimed: https://youtu.be/7DARxffD5dk?t=656. A step taken as they finished loading eggs
        // could have turned them away from it since.
        player.face(launcher)
        player.anim("egg_launcher_shoot")
        val cannon = NPCs.findOrNull(launcher, "egg_launcher_barbarian_assault")
        cannon?.face(target)
        cannon?.anim("egg_launcher_fire")
        areaSound("egg_launcher_fire", launcher, radius = 10)
        launcher.shoot("${name(egg)}_egg_travel", target, delay = LAUNCH_CYCLES, flightTime = ticks * 30 - LAUNCH_CYCLES, height = 80, endHeight = 30, curve = 16)
        // Explosive eggs take a tick longer to do their damage
        target.queue("egg_launcher_impact", if (egg == "red_egg") ticks + 1 else ticks) {
            impact(player, wave, target, egg)
        }
    }

    private fun target(wave: PenanceWave, kind: String, launcher: Tile): NPC? {
        if (kind == "queen") {
            return wave.queen?.takeIf { !it.dead }
        }
        return wave.alive(kind)
            .filter { !it.stunned && it.tile.within(launcher, RANGE) }
            .minByOrNull { it.tile.distanceTo(launcher) }
    }

    private fun impact(player: Player, wave: PenanceWave, target: NPC, egg: String) {
        if (wave.over || target.dead || target.stunned) {
            return
        }
        target.gfx("${name(egg)}_egg_impact")
        areaSound("${if (egg == "red_egg") "penance_egg_explode" else "${name(egg)}_egg_impact"}", target.tile, radius = 10)
        when (egg) {
            // https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Egg_Launcher
            "red_egg" -> {
                // Those which are only just coming out can't be hurt until the next tick
                val nearby = wave.penance
                    .filter { it != target && !it.dead && !it.stunned && NPCs.indexed(it.index) == it && it.tile.within(target.tile, SPLASH) }
                    .sortedBy { it.tile.distanceTo(target.tile) }
                target.directHit(player, EXPLOSIVE, "cannon")
                // "Varying splash damage, depending on closeness to target", each is hit for up to as much as the last one was
                // https://oldschool.runescape.wiki/w/Red_egg
                var damage = SPLASH_DAMAGE
                for (npc in nearby) {
                    damage = random.nextInt(damage + 1)
                    npc.directHit(player, damage, "cannon")
                }
            }
            "green_egg" -> PenanceHealers.poison(target, player, POISON)
            "blue_egg" -> {
                target.steps.clear()
                target.mode = EmptyMode
                target.start("stunned", STUN_TICKS)
                target.start("movement_delay", STUN_TICKS)
                // "Will reduce the Penance's combat stats", by how much is a guess
                for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged)) {
                    target.levels.drain(skill, multiplier = 0.1)
                }
                // "Deal 15 damage after the duration of the stun is complete"
                // https://runescape.wiki/w/Barbarian_Assault/Strategies?oldid=5225821
                target.queue("blue_egg_damage", STUN_TICKS) {
                    if (!wave.over && !target.dead) {
                        target.directHit(player, STUN, "cannon")
                    }
                }
            }
            // "Each egg causes 300-400 life points to the Queen" https://runescape.wiki/w/Penance_Queen?oldid=5083451
            "omega_egg" -> target.directHit(player, random.nextInt(300, 401), "cannon")
        }
    }

    private fun update(wave: PenanceWave) {
        for (player in wave.players) {
            if (player.hasOpen("egg_launcher")) {
                refresh(player, wave)
            }
        }
    }

    private fun refresh(player: Player, wave: PenanceWave) {
        for (kind in PenanceWave.KINDS) {
            for ((name, egg) in EGGS) {
                if (egg != "omega_egg") {
                    player.interfaces.sendText("egg_launcher", "${kind}_${name}_count", wave.eggs.getOrDefault(egg, 0).toString())
                }
            }
        }
        player.interfaces.sendText("egg_launcher", "queen_omega_count", wave.eggs.getOrDefault("omega_egg", 0).toString())
    }

    private fun name(egg: String) = EGGS.entries.first { it.value == egg }.key

    companion object {
        private val EGGS = mapOf("poison" to "green_egg", "explosive" to "red_egg", "stun" to "blue_egg", "omega" to "omega_egg")
        private val LOADED = listOf("green_egg", "blue_egg", "red_egg", "omega_egg")
        private const val MAXIMUM = 5
        private const val RANGE = 15
        private const val LAUNCH_CYCLES = 50 // The kick of the cannon's animation
        private const val EXPLOSIVE = 35
        private const val SPLASH = 3
        private const val SPLASH_DAMAGE = 15
        private const val POISON = 18
        private const val STUN = 15
        private const val STUN_TICKS = 10 // "A blue egg will stun its target for 6 seconds" https://oldschool.runescape.wiki/w/Blue_egg
    }
}
