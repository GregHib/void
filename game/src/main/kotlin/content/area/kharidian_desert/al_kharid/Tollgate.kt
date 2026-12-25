package content.area.kharidian_desert.al_kharid

import content.entity.obj.door.DoubleDoor
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactObject
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.notEnough
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

class Tollgate : Script {

    init {
        objectOperate("Pay-toll(10gp)", "toll_gate_al_kharid*") {
            payToll()
        }

        objectOperate("Open", "toll_gate_al_kharid*") {
            if (questCompleted("prince_ali_rescue")) {
                cross()
                return@objectOperate
            }
            dialogue()
        }

        npcOperate("Talk-to", "border_guard_al_kharid*") { (target) ->
            dialogue(target)
        }
    }

    fun getGuard(player: Player) = NPCs.find(player.tile.regionLevel) { it.id.startsWith("border_guard_al_kharid") }

    suspend fun Player.dialogue(npc: NPC? = getGuard(this)) {
        if (npc == null) {
            return
        }
        talkWith(npc)
        player<Quiz>("Can I come through this gate?")
        if (questCompleted("prince_ali_rescue")) {
            npc<Neutral>("You may pass for free! You are a friend of Al Kharid.")
            pass()
            return
        }
        npc<Neutral>("You must pay a toll of 10 gold coins to pass.")
        choice {
            option<Quiz>("Okay, I'll pay.") {
                if (!inventory.contains("coins", 10)) {
                    player<Sad>("Oh dear I don't actually seem to have enough money.")
                } else {
                    pass()
                }
            }
            option<Confused>("Who does my money go to?") {
                npc<Neutral>("The money goes to the city of Al-Kharid.")
            }
            option<Quiz>("No thank you, I'll walk around.") {
                npc<Neutral>("Ok suit yourself.")
            }
        }
    }

    private suspend fun Player.pass() {
        set("passing_out_task", true)
        val gate = closedGate()
        if (gate != null) {
            interactObject(gate, "Pay-toll(10gp)")
            return
        }
        // Someone else is passing through, so there's no closed gate to click on
        val tile = gateTile()
        walkToDelay(if (this.tile.x < tile.x) tile.addX(-1) else tile)
        payToll()
    }

    private suspend fun Player.payToll() {
        if (!questCompleted("prince_ali_rescue")) {
            if (!inventory.remove("coins", 10)) {
                notEnough("coins")
                dialogue()
                return
            }
            message("You pay the guard.")
        }
        cross()
    }

    private suspend fun Player.cross() {
        val gate = gateTile()
        val destination = if (tile.x < gate.x) gate else gate.addX(-1)
        openGate()
        sound("door_open")
        walkTo(destination, noCollision = true, forceWalk = true)
        delay(2)
    }

    /**
     * Swing both halves of the gate open, unless someone else already has
     */
    private fun Player.openGate() {
        val gate = closedGate() ?: return
        val double = DoubleDoor.get(this, gate, gate.def, 0) ?: return
        DoubleDoor.open(this, gate, gate.def, double, ticks = 3, collision = false, onRevert = {
            areaSound("door_close", gate.tile)
        })
    }

    private fun Player.gateTile() = Tile(3268, tile.y.coerceIn(3227, 3228))

    private fun Player.closedGate() = GameObjects.findOrNull(gateTile()) { it.id.startsWith("toll_gate_al_kharid") && !it.id.endsWith("_opened") }
}
