package content.minigame.herblore_habitat

import content.entity.player.dialogue.type.item
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Shadow, diseased and camouflaged jadinkos are followed from a burrow to the bush they are hiding in
 */
class JadinkoTracking(val drops: DropTables) : Script {

    init {
        objectOperate("Inspect", "jadinko_burrow_west,jadinko_burrow_east") { (target) ->
            inspectBurrow(target)
        }

        objectOperate("Inspect", "jadinko_hole_*,jadinko_plant_*") { (target) ->
            if (!follow(target)) {
                nothing()
            }
        }

        objectOperate("Search", "jadinko_bush") { (target) ->
            if (isHiding(target)) {
                message("It looks like something is moving around in there.") // TODO proper message
            } else {
                nothing()
            }
        }

        objectOperate("Attack", "jadinko_bush") { (target) ->
            attack(target)
        }
    }

    // https://youtu.be/jNkDysQ6cj8?t=137
    private fun Player.nothing() = message("Nothing seems out of place here.")

    private fun Player.inspectBurrow(target: GameObject) {
        val jadinko = attracted()
        if (jadinko == null) {
            nothing()
            return
        }
        if (!has(Skill.Hunter, jadinko.int("level"), message = true)) {
            return
        }
        val trail = Rows.getOrNull("jadinko_trails.${get("jadinko_trail", "")}")
        if (trail != null && trail.rowId.substringBefore("_") == target.id.removePrefix("jadinko_burrow_")) {
            return
        }
        clearTrail()
        val start = Tables.get("jadinko_trails").rows().filter { it.objOrNull("burrow") == target.id }.random(random)
        uncover(start)
        set("jadinko_trail", start.rowId)
    }

    /**
     * Clues further along the trail can be gone straight to, uncovering everything on the way
     */
    private fun Player.follow(target: GameObject): Boolean {
        var clue = Rows.getOrNull("jadinko_trails.${get("jadinko_trail", "")}") ?: return false
        val passed = mutableListOf<RowDefinition>()
        while (true) {
            clue = Rows.get("jadinko_trails.${clue.stringOrNull("next") ?: return false}")
            passed.add(clue)
            if (target.tile in clue.tileList("clues")) {
                break
            }
        }
        for (row in passed) {
            uncover(row)
        }
        set("jadinko_trail", clue.rowId)
        return true
    }

    private fun Player.uncover(clue: RowDefinition) {
        val tracks = clue.stringListOrNull("tracks") ?: return
        val values = clue.intList("values")
        for (index in tracks.indices) {
            set(tracks[index], values[index])
        }
    }

    private fun Player.clearTrail() {
        clear("jadinko_trail")
        for (row in Tables.get("jadinko_trails").rows()) {
            for (track in row.stringListOrNull("tracks") ?: continue) {
                clear(track)
            }
        }
    }

    private fun Player.attracted(): RowDefinition? = Tables.get("jadinkos").rows().firstOrNull { it.bool("tracked") && containsVarbit("jadinkos_attracted", it.rowId) }

    private fun Player.isHiding(bush: GameObject): Boolean {
        var clue = Rows.getOrNull("jadinko_trails.${get("jadinko_trail", "")}") ?: return false
        // The bush is the end of the trail, all that can be left is one last set of tracks to it
        clue = Rows.get("jadinko_trails.${clue.stringOrNull("next") ?: return false}")
        return clue.stringOrNull("next") == null && bush.tile in clue.tileList("clues")
    }

    private suspend fun Player.attack(bush: GameObject) {
        if (!inventory.contains("noose_wand") && equipped(EquipSlot.Weapon).id != "noose_wand") {
            message("You need a noose wand to catch a jadinko.") // TODO proper message
            return
        }
        val jadinko = attracted()
        // What hides at the end of the trail can have changed since the burrow was inspected
        if (jadinko != null && isHiding(bush) && !has(Skill.Hunter, jadinko.int("level"), message = true)) {
            return
        }
        sound("hunting_noose")
        if (jadinko == null || !isHiding(bush)) {
            anim("noose_fail")
            delay(2)
            nothing()
            return
        }
        // https://youtu.be/jNkDysQ6cj8?t=62
        if (!Level.success(levels.get(Skill.Hunter), jadinko.intRange("chance"))) {
            anim("noose_fail")
            delay(2)
            clearTrail()
            message("A creature runs out of the bush before you can catch it.")
            return
        }
        anim("noose_catch_jadinko")
        delay(2)
        val vine = jadinko.item("vine")
        val seeds = drops.getValue(jadinko.string("seeds")).roll(player = this).map { it.toItem() }.filter { it.isNotEmpty() }
        val added = inventory.transaction {
            add(vine)
            for (seed in seeds) {
                add(seed.id, seed.amount)
            }
        }
        if (!added) {
            message("You don't have enough inventory space.")
            return
        }
        clearTrail()
        // https://youtu.be/QYKl41457hU?t=160
        message("You manage to noose a ${jadinko.rowId} jadinko hiding in the bush. You pull a ${vine.replace('_', ' ')} from it.")
        exp(Skill.Hunter, jadinko.int("xp") / 10.0)
        recordJadinko(jadinko.rowId)
        for (seed in seeds) {
            // https://youtu.be/-z0Es9bMqeM?t=149
            item("${seed.id}_5", "You find a ${seed.def.name.lowercase().replace("blossom", "vine blossom")} when searching the bush.")
        }
    }
}
