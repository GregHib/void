package content.area.asgarnia.falador.party_room

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.encode.zone.ObjectAnimation
import world.gregs.voidps.type.Tile

class PartyRoomLever : Script {

    init {
        objectOperate("Pull", "party_room_lever") { (target) ->
            choice {
                option("Balloon Bonanza (1000 coins).") {
                    balloonBonanza(target)
                }
                option("Nightly Dance (500 coins).") {
                    nightlyDance(target)
                }
                option("No reward.")
            }
        }
    }

    private suspend fun Player.balloonBonanza(lever: GameObject) {
        val pete = NPCs.findOrNull(lever.tile.regionLevel, "party_pete") ?: return
        if (pete.softTimers.contains("party_room_drop")) {
            // TODO proper messages
            statement(if (PartyRoomDrop.countdown > 0) "A count down has already begun." else "The floor is too cluttered at the moment.")
            return
        }
        if (!inventory.remove("coins", 1000)) {
            // https://youtu.be/U-9USWLFInM?t=73
            statement("Balloon Bonanza costs 1000 coins.")
            return
        }
        pete.softTimers.start("party_room_drop")
        pull(lever)
    }

    private suspend fun Player.nightlyDance(lever: GameObject) {
        // Knights aren't in the world until the tick after they're added
        if (World.containsQueue("party_room_knights") || NPCs.findOrNull(lever.tile.regionLevel, "party_room_knight") != null) {
            statement("The party room knights are already here!") // TODO proper message
            return
        }
        if (!inventory.remove("coins", 500)) {
            statement("Nightly Dance costs 500 coins.") // TODO proper message
            return
        }
        World.queue("party_room_knights", 1) {}
        val knights = (0 until KNIGHTS).map { NPCs.add("party_room_knight", TABLE.addX(it)) }
        knights[KNIGHTS / 2].softTimers.start("party_room_dance")
        pull(lever)
    }

    private suspend fun Player.pull(lever: GameObject) {
        face(lever)
        anim("party_room_pull_lever")
        delay(2)
        lever.anim("party_room_lever_pull")
        sound("lever")
        // The lever is held down until it's cleared
        World.queue("party_room_lever", 2) {
            ZoneBatchUpdates.add(lever.tile.zone, ObjectAnimation(lever.tile.id, -1, lever.shape, lever.rotation))
        }
    }

    companion object {
        private const val KNIGHTS = 6
        private val TABLE = Tile(3043, 3378)
    }
}
