package content.skill.dungeoneering

import content.entity.player.dialogue.type.statement
import content.entity.world.music.MusicTracks
import content.entity.world.music.autoplay
import content.entity.world.music.playTrack
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactObject
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class DungeonDoors(val tracks: MusicTracks) : Script {
    init {
        objectOperate("Enter", "*door_frozen,*door_abandoned,*door_furnished,*door_occult,*door_warped", handler = ::handleDoor)
        objectApproach("Enter", "*door_frozen,*door_abandoned,*door_furnished,*door_occult,*door_warped", handler = ::handleDoor)
        objectOperate("Open", "*door_frozen,*door_abandoned,*door_furnished,*door_occult,*door_warped", handler = ::handleDoor)
        objectApproach("Open", "*door_frozen,*door_abandoned,*door_furnished,*door_occult,*door_warped", handler = ::handleDoor)

        /*
            Locked doors
         */

        objectOperate("Unlock", "orange_*_door,silver_*_door,yellow_*_door,green_*_door,blue_*_door,purple_*_door,crimson_*_door,gold_*_door") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(tile) ?: return@objectOperate
            val door = room.doors[target.rotation] ?: return@objectOperate
            if (door !is DungeonDoor.Locked) {
                return@objectOperate
            }
            if (!inventory.remove(door.key)) {
                if (get("dungeoneering_guide_mode", false)) {
                    statement("You need to find a key that matches the symbol on the door. Keep your eyes open for it in each room of the dungeon.")
                }
                message("You don't have the correct key.")
                return@objectOperate
            }
            target.remove()
            anim("unlock_dung_door")
            message("You unlock the door.")
        }

        objectOperate("Open", "orange_*_door_*,silver_*_door_*,yellow_*_door_*,green_*_door_*,blue_*_door_*,purple_*_door_*,crimson_*_door_*,gold_*_door_*", handler = ::handleDoor)
        objectApproach("Open", "orange_*_door_*,silver_*_door_*,yellow_*_door_*,green_*_door_*,blue_*_door_*,purple_*_door_*,crimson_*_door_*,gold_*_door_*", handler = ::handleDoor)

        /*
            Skill doors
         */

        objectOperate("Force-bar", "barred_door_*") { (target) ->
            // The bar is two tiles wide and lifted from whichever end the player is stood at
            val first = tile.x == target.tile.x || tile.y == target.tile.y
            val side = if (first == target.rotation < 2) "left" else "right"
            if (clearDoor(target, "force_barred_door_$side", 8, "barred_door_unlock")) {
                target.replace(target.id.replace("barred_door", "unbarred_door"))
                message("You pull the plank off of the door.")
            }
        }

        objectOperate("Imbue-energy", "runed_door_*") { (target) ->
            if (clearDoor(target, "bind_runes", gfx = "bind_runes")) {
                target.remove()
            }
        }

        objectOperate("Repair", "collapsing_doorframe_*") { (target) ->
            if (clearDoor(target, "repair_collapsing_doorframe")) {
                target.replace(target.id.replace("collapsing_doorframe", "repaired_door"))
                message("You reforge the key and use it to unlock the door.")
            }
        }

        objectOperate("Disarm", "locked_door_*") { (target) ->
            if (clearDoor(target, "disarm_locked_door")) {
                target.replace(target.id.replace("locked_door", "unlocked_door"))
            }
        }

        objectOperate("Pick-lock", "padlocked_door_*") { (target) ->
            if (clearDoor(target, "pick_padlocked_door")) {
                target.replace(target.id.replace("padlocked_door", "picked_door"))
            }
        }

        objectOperate("Fix-pulley", "broken_pulley_door_*") { (target) ->
            if (clearDoor(target, "disarm_locked_door")) {
                target.replace(target.id.replace("broken_pulley", "fixed_pulley"))
                // https://youtu.be/ntOjjRjAh-s?t=495
                message("You repair the pulley rope, allowing the door to be raised.")
            }
        }

        objectOperate("Mine", "pile_of_rocks_*") { (target) ->
            val pickaxe = tool("pickaxe", Skill.Mining) ?: return@objectOperate
            if (clearDoor(target, "${pickaxe}_smash", 4, "pile_of_rocks_remove")) {
                target.remove()
                message("You mine the obstruction, clearing the path.")
            }
        }

        objectOperate("Repair-key", "broken_key_door_*") { (target) ->
            if (clearDoor(target, "fix_broken_key_door")) {
                target.replace(target.id.replace("broken_key_door", "fixed_key_door"))
            }
        }

        objectOperate("Burn", "flammable_debris_*") { (target) ->
            // https://youtu.be/C5G4sXKrVSI?t=141
            if (clearDoor(target, "light_fire", 6, "flammable_debris_burn")) {
                clearAnim()
                target.remove()
                message("You burn the pile of debris, clearing the path.")
            }
        }

        objectOperate("Chop-down", "wooden_barricade_*") { (target) ->
            val hatchet = tool("hatchet", Skill.Woodcutting) ?: return@objectOperate
            if (clearDoor(target, "${hatchet}_barricade", 4, "wooden_barricade_clear")) {
                target.replace(target.id.replace("wooden_barricade", "cleared_barricade_door"))
            }
        }

        objectOperate("Prune-vines", "vine_covered_door_*") { (target) ->
            if (clearDoor(target, "pruning_mid_high")) {
                target.remove()
                clearAnim()
            }
        }

        objectOperate("Dismiss", "ramokee_exile_*") { (target) ->
            if (clearDoor(target, "superheat_item")) {
                target.remove()
            }
        }

        objectOperate("Dispel", "magical_barrier_*") { (target) ->
            if (clearDoor(target, "lunar_cast")) {
                // obj anim 13551, 13550
                target.remove()
            }
        }

        objectOperate("Exorcise", "dark_spirit_*") { (target) ->
            if (clearDoor(target, "altar_pray")) {
                target.remove() // obj anim 13557/13556
            }
        }

        objectOperate("Add-compound", "liquid_lock_door_*") { (target) ->
            if (clearDoor(target, "open_liquid_lock_door")) {
                target.replace(target.id.replace("liquid_lock_door", "exploded_liquid_door"))
            }
        }
    }

    /**
     * Requirements and experience from https://runescape.wiki/w/Dungeoneering/Doors?oldid=3817171
     * TODO attempts can also fail and deal damage, the chance and amount are unknown
     * @return if the door was cleared by this player
     */
    private suspend fun Player.clearDoor(target: GameObject, anim: String, ticks: Int = 2, objectAnim: String? = null, gfx: String? = null): Boolean {
        val door = dungeonMap?.room(target.tile)?.doors?.get(target.rotation) as? DungeonDoor.Blocked ?: return false
        // Prayer and summoning points used up don't stop a door from being cleared
        val points = door.skill == Skill.Prayer || door.skill == Skill.Summoning
        if ((if (points) levels.getMax(door.skill) else levels.get(door.skill)) < door.level) {
            // Wording from https://runescape.wiki/w/Dungeoneering/Doors?oldid=37041084
            message("You need${door.skill.name.an()} ${door.skill.name} level of ${door.level} to do that.")
            return false
        }
        anim(anim)
        if (gfx != null) {
            gfx(gfx)
        }
        if (objectAnim != null) {
            target.anim(objectAnim)
        }
        delay(ticks)
        if (!GameObjects.contains(target)) {
            // Another party member got there first
            return false
        }
        exp(door.skill, door.level * 5.0)
        return true
    }

    /**
     * The best dungeoneering tool of [type] the player can use, one tier every ten levels
     * https://runescape.wiki/w/Dungeoneering/Mining?oldid=3431276
     */
    private fun Player.tool(type: String, skill: Skill): String? {
        for ((tier, name) in Tables.stringList("dungeoneering_tiers.melee.names").withIndex().reversed()) {
            val tool = "${name}_$type"
            if (levels.get(skill) >= (tier * 10).coerceAtMost(99) && (carriesItem(tool) || carriesItem("${tool}_bound"))) {
                return tool
            }
        }
        // TODO proper message
        message("You need a $type which you have the ${skill.name} level to use.")
        return null
    }

    private suspend fun handleDoor(player: Player, interact: PlayerOnObjectInteract) {
        val target = interact.target
        val dir = direction(target) ?: return
        val under = GameObjects.getLayer(target.tile.add(dir.inverse()), ObjectLayer.GROUND)
        if (under == null) {
            player.approachRange(1)
            if (target.id.startsWith("guardian") && DungeonRoom.hasGuardian(player.tile)) {
                player.message("The door won't unlock until all of the guardians in the room have been slain.")
                return
            }
            player.openDoor(target)
            return
        }
        // TODO handle in method with delay and then can open after?
        if (under.id.endsWith("_door")) {
            player.interactObject(under, "Unlock")
        } else if (under.id.startsWith("runed_door_")) {
            player.interactObject(under, "Imbue-energy")
        } else if (under.id.startsWith("pile_of_rocks_")) {
            player.interactObject(under, "Mine")
        } else if (under.id.startsWith("flammable_debris_")) {
            player.interactObject(under, "Burn")
        } else if (under.id.startsWith("vine_covered_door_")) {
            player.interactObject(under, "Prune-vines")
        } else if (under.id.startsWith("ramokee_exile_")) {
            player.interactObject(under, "Dismiss")
        } else if (under.id.startsWith("magical_barrier_")) {
            player.interactObject(under, "Dispel")
        } else if (under.id.startsWith("dark_spirit_")) {
            player.interactObject(under, "Exorcise")
        } else {
            player.noInterest()
        }
    }

    private suspend fun Player.openDoor(target: GameObject) {
        val dungeon = dungeonMap ?: return
        val direction = direction(target) ?: return
        val room = dungeon.room(target.tile) ?: return
        val adj = room.adjacentRooms[target.rotation] ?: return
        if (!adj.open) {
            adj.open(this, dungeon)
            return
        }
        if (adj.type == DungeonRoomType.Boss && get("dungeoneering_guide_mode", false)) {
            statement("You are about to enter a boss room. Make sure you are prepared for a challenge.")
        }
        if (direction.isHorizontal()) {
            tele(Tile(x = target.tile.x + direction.delta.x * 2, y = tile.y.coerceIn(target.tile.y, target.tile.y + 1)))
        } else {
            tele(Tile(x = tile.x.coerceIn(target.tile.x, target.tile.x + 1), y = target.tile.y + direction.delta.y * 2))
        }
        // Switch songs when going between combat and ambient rooms
        if (!autoplay) {
            val currentTrack = get("current_track", -1)
            val track = tracks.tracks.firstOrNull { it?.indexes?.contains(currentTrack) ?: false }
            val prefix = track?.name?.substringBefore("_") ?: "null"
            val expected = if (adj.monsters > 0) DungeonMusic.combatPrefix(dungeon.theme) else DungeonMusic.ambientPrefix(dungeon.theme)
            val name = when {
                prefix == expected -> null
                adj.type == DungeonRoomType.Boss && adj.monsters > 0 -> adj.name
                adj.monsters > 0 -> DungeonMusic.combatTrack(dungeon.theme)
                else -> DungeonMusic.ambientTrack(dungeon.theme)
            }
            playTrack(name)
        }
    }

    private fun direction(target: GameObject): Direction? = when (target.rotation) {
        0 -> Direction.WEST
        1 -> Direction.NORTH
        2 -> Direction.EAST
        3 -> Direction.SOUTH
        else -> null
    }
}
