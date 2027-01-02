package content.quest.free.vampire_slayer

import content.quest.closeTabs
import content.quest.openTabs
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.Minimap
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.minimap
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class DraynorCoffin : Script {
    init {
        objectOperate("Open", "coffin") { (target) -> open(target) }
    }

    // TODO proper messages
    private suspend fun Player.open(target: GameObject) {
        // Object 158 is also used elsewhere; only this coffin belongs to the quest.
        if (target.tile != Tile(3080, 9785)) {
            message("There is nothing of interest inside.")
            return
        }
        when (quest("vampire_slayer")) {
            "completed" -> message("The coffin is empty apart from a pillow.")
            "armed" -> {
                if (get("vampire_slayer_slain", false)) {
                    message("The coffin is empty apart from a pillow.")
                    return
                }
                val existing = get<NPC>("vampire_slayer_count")
                if (existing != null && existing.index != -1 && !existing.hide) {
                    message("Count Draynor is already out of his coffin!")
                    return
                }
                wake(target)
            }
            else -> message("You should learn how to defeat the vampyre before disturbing his coffin.")
        }
    }

    // Sequence: https://runescape.wiki/w/Transcript:Vampyre_Slayer#Opening_the_coffin
    // Tiles, camera angles and timings are guessed
    private suspend fun Player.wake(coffin: GameObject) {
        closeTabs()
        minimap(Minimap.HideMap)
        walkOverDelay(Tile(3079, 9786), forceWalk = false)
        face(coffin)
        moveCamera(Tile(3076, 9782), height = 400)
        turnCamera(Tile(3080, 9786), height = 150)
        coffin.anim("vampire_coffin_being_slid_off")
        delay(5)
        coffin.anim("vampire_stabbed_and_pushes_player")
        anim("vampire_slayer_player_pushed")
        delay(13)
        coffin.anim("vampire_coffin_empty")
        if (carriesItem("stake")) {
            message("You stab the vampire with the stake, but it does not go deep enough.")
        }
        val count = NPCs.add("count_draynor_normal", Tile(3079, 9777), Direction.NORTH, ticks = -1, owner = this)
        count.mode = PauseMode
        set("vampire_slayer_count", count)
        moveCamera(Tile(3079, 9784), height = 400)
        turnCamera(count.tile, height = 150)
        count.anim("vampire_spinning_cape")
        delay(6)
        walkOverDelay(Tile(3079, 9779), forceWalk = false)
        clearCamera()
        clearMinimap()
        openTabs()
        // Died or teleported away part way through
        if (dead || tile.distanceTo(count.tile) > 16) {
            NPCs.remove(count)
            clear("vampire_slayer_count")
            return
        }
        stop("vampire_slayer_garlic")
        count.mode = EmptyMode
        count.softTimers.start("vampire_slayer_count")
        count.interactPlayer(this, "Attack")
    }
}
