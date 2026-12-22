package content.area.misthalin.zanaris.puro_puro

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasMenuOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile

/**
 * Entering and leaving Puro-Puro, the temporary crop circles of Gielinor and the Farmer's Affinity bonus
 * https://oldschool.runescape.wiki/w/Crop_circle
 */
class PuroPuro : Script {

    private class Field(val tile: Tile, val hint: String)

    /**
     * Wheat fields in the order the crop circle rotates through them
     */
    private val fields = listOf(
        Field(Tile(2953, 3444), "near Doric's hut"),
        Field(Tile(2583, 3104), "near Yanille"),
        Field(Tile(3119, 3279), "near Draynor Village"),
        Field(Tile(2978, 3216), "near Rimmington"),
        Field(Tile(3141, 3461), "north of the Cooks' Guild"),
        Field(Tile(3810, 2853), "on Harmony Island"),
        Field(Tile(2818, 3471), "near Catherby"),
        Field(Tile(2435, 3472), "in the Tree Gnome Stronghold"),
        Field(Tile(2808, 3200), "near Brimhaven"),
        Field(Tile(3696, 3025), "on Mos Le'Harmless"),
        Field(Tile(3158, 3299), "north of Lumbridge"),
        Field(Tile(2648, 3347), "north of Ardougne"),
        Field(Tile(3216, 3344), "south of Varrock"),
        Field(Tile(2543, 3845), "on Miscellania"),
    )

    private val affinityDuration = 150 // 30 minutes
    private val circleDuration = 1500 // 15 minutes
    private var field = 0
    private val circle = mutableListOf<GameObject>()

    init {
        worldSpawn {
            resetCircle()
        }

        settingsReload {
            resetCircle()
        }

        objectOperate("Enter", "zanaris_crop_circle") {
            if (!canEnter()) {
                return@objectOperate
            }
            walkToDelay(Tile(2427, 4446))
            clear("puro_puro_return_tile")
            Teleport.teleport(this, Tile(2591, 4319), "puro_puro")
        }

        objectOperate("Enter", "puro_puro_crop_circle") { (target) ->
            if (!canEnter()) {
                return@objectOperate
            }
            walkToDelay(target.tile)
            set("puro_puro_return_tile", target.tile.id)
            set("farmers_affinity", affinityDuration)
            softTimers.start("farmers_affinity")
            Teleport.teleport(this, Tile(2591, 4319), "puro_puro")
        }

        objectOperate("Exit", "puro_puro_exit") {
            Teleport.teleport(this, returnTile(), "puro_puro")
        }

        objectOperate("Quick-leave", "puro_puro_exit") {
            tele(returnTile()) // TODO check how this works
        }

        npcOperate("Quick-leave", "immenizz") {
            tele(returnTile()) // TODO check how this works
        }

        npcOperate("Check-gates", "wandering_impling") {
            // TODO proper message
            npc<Happy>("Tee hee! There's a way into our home ${fields[field].hint} right now.")
        }

        entered("puro_puro") {
            open("puro_puro_overlay")
        }

        exited("puro_puro") {
            close("puro_puro_overlay")
        }

        playerSpawn {
            if (tile in Areas["puro_puro"]) {
                open("puro_puro_overlay")
            }
            if (get("farmers_affinity", 0) > 0) {
                sendVariable("farmers_affinity")
                softTimers.start("farmers_affinity")
            }
        }

        // The client counts in units of 20 ticks
        timerStart("farmers_affinity") { 20 }

        timerTick("farmers_affinity") {
            // Time isn't used up while busy with dialogues or interfaces
            if (hasMenuOpen() || dialogue != null) {
                return@timerTick Timer.CONTINUE
            }
            val remaining = get("farmers_affinity", 0) - 1
            if (remaining <= 0) {
                clear("farmers_affinity")
                return@timerTick Timer.CANCEL
            }
            set("farmers_affinity", remaining)
            Timer.CONTINUE
        }
    }

    private fun Player.canEnter(): Boolean {
        if (!has(Skill.Hunter, 17, message = true)) {
            return false
        }
        if (inventory.contains("magic_box")) {
            message("Something prevents you from entering. You think the portal is offended by your imp boxes. They are not popular on imp and impling planes.")
            return false
        }
        return true
    }

    /**
     * The field the player came from, even if the crop circle has since moved
     */
    private fun Player.returnTile(): Tile {
        val id: Int = get("puro_puro_return_tile") ?: return Tile(2426, 4445)
        return Tile(id)
    }

    private fun resetCircle() {
        World.clearQueue("puro_puro_crop_circle")
        removeCircle()
        if (!World.members) {
            return
        }
        field = 0
        spawnCircle()
    }

    private fun spawnCircle() {
        val centre = fields[field].tile
        add("puro_puro_crop_circle", centre, 0)
        add("puro_puro_crop_circle_corner_1", centre.add(-1, -1), 0)
        add("puro_puro_crop_circle_corner_1", centre.add(1, 1), 2)
        add("puro_puro_crop_circle_side_1", centre.add(0, -1), 0)
        add("puro_puro_crop_circle_side_1", centre.add(0, 1), 2)
        add("puro_puro_crop_circle_corner_2", centre.add(-1, 1), 2)
        add("puro_puro_crop_circle_corner_2", centre.add(1, -1), 0)
        add("puro_puro_crop_circle_side_2", centre.add(-1, 0), 2)
        add("puro_puro_crop_circle_side_2", centre.add(1, 0), 0)
        World.queue("puro_puro_crop_circle", circleDuration) {
            removeCircle()
            field = (field + 1) % fields.size
            spawnCircle()
        }
    }

    private fun add(id: String, tile: Tile, rotation: Int) {
        circle.add(GameObjects.add(id, tile, ObjectShape.CENTRE_PIECE_STRAIGHT, rotation))
    }

    private fun removeCircle() {
        for (obj in circle) {
            GameObjects.remove(obj)
        }
        circle.clear()
    }
}
