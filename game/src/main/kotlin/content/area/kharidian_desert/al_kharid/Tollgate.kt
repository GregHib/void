package content.area.kharidian_desert.al_kharid

import content.entity.obj.door.DoubleDoor
import content.entity.obj.door.doorTarget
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
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Distance.nearestTo
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle

class Tollgate : Script {

    private val gates = Rectangle(Tile(3268, 3227), 1, 2)

    init {
        objectOperate("Pay-toll(10gp)", "toll_gate_al_kharid*") { (target) ->
            val double = getDoubleGate(target) ?: return@objectOperate
            if (questCompleted("prince_ali_rescue")) {
                cross(target, double)
                return@objectOperate
            }
            if (!inventory.remove("coins", 10)) {
                notEnough("coins")
                dialogue()
                return@objectOperate
            }
            message("You pay the guard.")
            cross(target, double)
        }

        objectOperate("Open", "toll_gate_al_kharid*") { (target) ->
            if (questCompleted("prince_ali_rescue")) {
                cross(target)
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
            pass(this)
            return
        }
        npc<Neutral>("You must pay a toll of 10 gold coins to pass.")
        choice {
            option<Quiz>("Okay, I'll pay.") {
                if (!inventory.contains("coins", 10)) {
                    player<Sad>("Oh dear I don't actually seem to have enough money.")
                } else {
                    pass(this)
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

    fun getGate(player: Player) = GameObjects.find(gates.nearestTo(player.tile)) { it.id.startsWith("toll_gate_al_kharid") }

    fun pass(player: Player) {
        val gate = getGate(player)
        player.interactObject(gate, "Pay-toll(10gp)")
        player["passing_out_task"] = true
    }

    private suspend fun Player.cross(gate: GameObject, double: GameObject? = getDoubleGate(gate)) {
        if (double == null) {
            return
        }
        val destination = doorTarget(this, gate) ?: return
        DoubleDoor.open(this, gate, gate.def, double, ticks = 3, collision = false, onRevert = {
            areaSound("door_close", gate.tile)
        })
        sound("door_open")
        walkTo(destination, noCollision = true, forceWalk = true)
        delay(2)
    }

    private fun Player.getDoubleGate(gate: GameObject) = DoubleDoor.get(this, gate, gate.def, 0)
}
