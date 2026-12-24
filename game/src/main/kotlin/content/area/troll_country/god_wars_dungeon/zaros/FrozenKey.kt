package content.area.troll_country.god_wars_dungeon.zaros

import content.entity.combat.killer
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.charge
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * https://runescape.wiki/w/Frozen_key?oldid=3892968
 * https://runescape.wiki/w/Update:Game_update_FAQ_(10_January_2011)
 */
class FrozenKey : Script {

    private val pieces = listOf("frozen_key_piece_armadyl", "frozen_key_piece_bandos", "frozen_key_piece_zamorak", "frozen_key_piece_saradomin")

    init {
        npcDeath {
            var killer = killer
            if (killer is NPC && killer.ownerIndex != -1) {
                killer = Players.indexed(killer.ownerIndex)
            }
            dropPiece(this, killer as? Player ?: return@npcDeath)
        }

        takeable("frozen_key_piece_*") { item, _ ->
            if (ownsItem(item.id)) {
                message("You already have that part of the key.")
                null
            } else {
                item.id
            }
        }

        itemOption("Assemble", "frozen_key_piece_*") {
            assemble(this)
        }

        itemOnItem("frozen_key_piece_*", "frozen_key_piece_*") { _, _ ->
            assemble(this)
        }

        itemOption("Check-uses", "frozen_key") { (_, slot) ->
            val uses = inventory.charges(this, slot)
            message("Your key has $uses ${if (uses == 1) "use" else "uses"} left.")
        }

        itemOnNPCOperate("frozen_key", "bob") { (_, item, slot) ->
            repair(slot, item.def["charges", 0] - inventory.charges(this, slot))
        }
    }

    private fun dropPiece(npc: NPC, player: Player) {
        val god = npc.def["god", ""]
        val piece = "frozen_key_piece_$god"
        if (piece !in pieces || !inStronghold(god, npc.tile)) {
            return
        }
        if (player.ownsItem(piece) || player.ownsItem("frozen_key")) {
            return
        }
        // Two players' kill counters show eight pieces in 169 kills, or more as leaving the dungeon resets them
        // https://youtu.be/2tuXAhfZ6rg?t=5 and https://youtu.be/xZaqc2Vuv4c?t=12
        if (random.nextInt(25) != 0) {
            return
        }
        val tile = npc.tile
        World.queue("${piece}_${player.index}", 4) {
            FloorItems.add(tile, piece, revealTicks = FloorItems.NEVER, disappearTicks = 300, owner = player)
        }
    }

    private fun inStronghold(god: String, tile: Tile) = tile in Areas["${god}_stronghold"] || god == "saradomin" && tile in Areas["saradomin_stronghold_lower"]

    private fun assemble(player: Player) {
        val assembled = player.inventory.transaction {
            for (piece in pieces) {
                remove(piece)
            }
            val slot = add("frozen_key")
            charge(player, slot, 5)
        }
        // https://runescape.wiki/w/Transcript:Frozen_key_piece_(Bandos)?oldid=36507367
        player.message(if (assembled) "You line up all four parts of the key and they magically snap together." else "You need all four parts of the key to assemble it.")
    }

    private suspend fun Player.repair(slot: Int, missing: Int) {
        if (missing <= 0) {
            npc<Quiz>("bob", "Sorry friend, but I can't do anything with that.")
            return
        }
        // A flat price per charge, unlike other repairs it isn't reduced by the Smithing level
        val cost = 50_000 * missing
        npc<Neutral>("bob", "That'll cost you $cost gold coins to fix, are you sure?")
        choice {
            option("Yes I'm sure!") {
                val repaired = inventory.transaction {
                    remove("coins", cost)
                    charge(this@repair, slot, missing)
                }
                if (repaired) {
                    npc<Happy>("bob", "There you go. It's a pleasure doing business with you!")
                } else {
                    player<Sad>("Oh dear, I don't seem to have enough money.")
                }
            }
            option("On second thoughts, no thanks.")
        }
    }
}
