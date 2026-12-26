package content.minigame.barbarian_assault

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.Cutscene
import content.quest.setInstanceLogout
import content.quest.startCutscene
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * The ten parts of Captain Cain's training, all of which have to be sat through before joining a team
 */
class AssaultTutorial : Script {
    init {
        interfaceOption("Close", "barbarian_assault_tutorial:close") {
            close("barbarian_assault_tutorial")
        }

        for (section in 1..SECTIONS) {
            interfaceOption("Select", "barbarian_assault_tutorial:section_$section") {
                select(section)
            }
        }
    }

    private suspend fun Player.select(section: Int) {
        val stage = get("barbarian_assault_tutorial", 0)
        if (section > stage) {
            message("You need to finish the parts before that first.") // TODO proper message
            return
        }
        closeMenu()
        val row = Rows.get("barbarian_assault_tutorial.section_$section")
        statement("-- ${row.string("title")} --") // https://youtu.be/7TQprvnmWNA?t=95
        val origin = tile
        val region = row.int("region")
        val lines = row.stringList("lines")
        if (region == 0) {
            narrate(lines, null)
        } else {
            val hall = lines.takeWhile { !it.startsWith("look: ") }
            narrate(hall, null)
            val cutscene = show(region, origin)
            narrate(lines.drop(hall.size), cutscene)
            cutscene.end()
        }
        if (get("logged_out", false)) {
            return
        }
        if (section == QUEEN_SECTION) {
            CaptainCain.offerBook(this)
        }
        if (section == stage) {
            set("barbarian_assault_tutorial", section + 1)
        }
        open("barbarian_assault_tutorial")
    }

    private suspend fun Player.show(region: Int, origin: Tile): Cutscene {
        open("fade_out")
        delay(2)
        val cutscene = startCutscene("barbarian_assault_tutorial", Region(region))
        setInstanceLogout(origin)
        val npcs = mutableListOf<NPC>()
        cutscene.onEnd {
            for (npc in npcs) {
                NPCs.remove(npc)
            }
            clearCamera()
            appearance.hidden = false
            flagAppearance()
            tele(origin)
        }
        // In the middle, so everyone being shown is close enough to be seen
        tele(cutscene.instance.tile.add(31, 32))
        appearance.hidden = true
        flagAppearance()
        val cast = Rows.getOrNull("barbarian_assault_tutorial_npcs.region_$region")
        if (cast != null) {
            for ((index, id) in cast.npcList("npcs").withIndex()) {
                npcs.add(NPCs.add(id, cutscene.instance.tile.add(cast.tileList("tiles")[index])))
            }
        }
        delay(2)
        open("fade_in")
        return cutscene
    }

    private suspend fun Player.narrate(lines: List<String>, cutscene: Cutscene?) {
        for (line in lines) {
            val (type, text) = line.split(": ", limit = 2)
            when (type) {
                "look" -> look(text, cutscene ?: continue)
                "cain" -> npc<Angry>("captain_cain_barbarian_outpost", text)
                "player" -> player<Neutral>(text)
                "item" -> item(text.substringBefore(": "), text.substringAfter(": "))
            }
        }
    }

    private fun Player.look(scene: String, cutscene: Cutscene) {
        val row = Rows.getOrNull("barbarian_assault_scenes.$scene") ?: return
        val focus = cutscene.instance.tile.add(row.tile("focus"))
        moveCamera(focus.addY(-row.int("distance")), row.int("height"))
        turnCamera(focus, 200)
    }

    companion object {
        const val SECTIONS = 10
        private const val QUEEN_SECTION = 9
    }
}
