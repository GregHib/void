package content.activity.court_cases

import content.area.wilderness.inWilderness
import content.entity.player.inv.item.addOrDrop
import content.quest.clearInstance
import content.quest.instanceOffset
import content.quest.setInstanceLogout
import content.quest.smallInstance
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Region

/**
 * The crime scene viewing orb steps into a recording of the scene: a private copy of the place as it was, to be
 * looked over with a magnifying glass. https://runescape.wiki/w/Crime_scene_viewing_orb?oldid=3556983
 */
class CrimeScene : Script {

    init {
        itemOption("View", "crime_scene_viewing_orb") {
            val case = get("court_case", 0)
            val scene = Rows.getOrNull("court_scenes.$case")
            if (scene == null || !CourtCases.active(this)) {
                message("The orb is cloudy.") // TODO proper message
                return@itemOption
            }
            if (get("court_viewing_scene", false) || get("court_in_trial", false)) {
                return@itemOption
            }
            if (follower != null) {
                message("You can't take a follower into the crime scene.") // TODO proper message
                return@itemOption
            }
            // Guess: the orb is no way out of a fight.
            if (inWilderness || hasClock("under_attack")) {
                message("You can't view the crime scene from here.") // TODO proper message
                return@itemOption
            }
            enter(case)
        }

        itemOption("End-viewing", "crime_scene_viewing_orb") {
            if (!get("court_viewing_scene", false)) {
                message("You are not viewing a crime scene.") // TODO proper message
                return@itemOption
            }
            open("fade_out")
            delay(2)
            leave()
            open("fade_in")
        }

        // "If you destroy this you will leave the crime scene."
        destroyed("magnifying_glass_court_cases,bat_in_a_box") {
            if (get("court_viewing_scene", false)) {
                leave()
            }
        }

        // TODO proper message
        blockTeleports("You can't teleport out of the crime scene.") { get("court_viewing_scene", false) }

        // The case was dropped while viewing its scene.
        variableSet("court_case") { _, _, to ->
            if (to == null && get("court_viewing_scene", false)) {
                leave()
            }
        }

        playerSpawn {
            removeTools()
        }
    }

    private suspend fun Player.enter(case: Int) {
        val origin = tile
        open("fade_out")
        delay(2)
        val level = Tables.int("court_scenes.$case.level")
        smallInstance(Region(Tables.int("court_scenes.$case.region")), levels = level + 1)
        setInstanceLogout(origin)
        val offset = instanceOffset()
        for (row in Tables.get("court_scene_objects").rows()) {
            if (row.int("case") != case) {
                continue
            }
            val tile = row.tile("tile").add(offset)
            val shape = row.int("shape")
            GameObjects.at(tile).firstOrNull { it.shape == shape }?.let { GameObjects.remove(it) }
            GameObjects.add(row.obj("obj"), tile, shape, row.int("rotation"))
        }
        for (row in Tables.get("court_scene_npcs").rows()) {
            if (row.int("case") == case) {
                NPCs.add(row.npc("npc"), row.tile("tile").add(offset), row.dir("direction"))
            }
        }
        set("court_viewing_scene", true)
        tele(Tables.tile("court_scenes.$case.start").add(offset))
        if (!inventory.contains("magnifying_glass_court_cases")) {
            addOrDrop("magnifying_glass_court_cases")
        }
        open("fade_in")
        if (case == PARTY_PETE) {
            if (!inventory.contains("bat_in_a_box")) {
                addOrDrop("bat_in_a_box")
            }
            message("You received a bat-in-a-box for this investigation. Use it to determine if the noise levels were over the legal limits.")
            return
        }
        message("You won't be able to pick anything up in here, since you can't disturb the crime scene.")
        message("Use your magnifying glass around the crime scene to investigate.")
    }

    private fun Player.leave() {
        val origin = get("instance_logout_tile", -1)
        set("court_viewing_scene", false)
        removeTools()
        if (clearInstance() && origin != -1) {
            tele(world.gregs.voidps.type.Tile(origin))
        }
    }

    private fun Player.removeTools() {
        for (item in listOf("magnifying_glass_court_cases", "bat_in_a_box")) {
            inventory.remove(item, inventory.count(item))
        }
    }

    companion object {
        private const val PARTY_PETE = 11
    }
}
