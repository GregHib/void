package content.skill.smithing

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * The three shards of the godsword are joined at an anvil, two pieces at a time, to make the blade.
 * Any hilt can be attached to the blade and taken off again.
 * https://runescape.wiki/w/Godsword_blade?oldid=3878257
 */
class GodswordForging : Script {

    // Joined pieces are first so the blade is finished before another pair is started
    private val pieces = listOf(
        "godsword_shards_1_and_2",
        "godsword_shards_1_and_3",
        "godsword_shards_2_and_3",
        "godsword_shard_1",
        "godsword_shard_2",
        "godsword_shard_3",
    )
    private val smithingLevel = 80

    init {
        itemOnObjectOperate(pieces.joinToString(","), "anvil*") { (_, item) ->
            join(item.id)
        }

        itemOnItem(pieces.joinToString(","), pieces.joinToString(","), bidirectional = false) { _, _ ->
            message("Those pieces of the godsword can't be joined together like that - try forging them.")
        }

        itemOnItem("armadyl_hilt,bandos_hilt,saradomin_hilt,zamorak_hilt", pieces.joinToString(",")) { _, _ ->
            message("The hilt of the godsword can only be connected to a completely reforged blade.")
        }

        itemOption("Dismantle", "armadyl_godsword,bandos_godsword,saradomin_godsword,zamorak_godsword", handler = ::dismantle)
    }

    private suspend fun Player.join(piece: String) {
        val other = pieces.firstOrNull { inventory.contains(it) && shards(it).none { shard -> shard in shards(piece) } }
        if (other == null) {
            statement("You don't have another piece of the godsword to join it to.") // TODO proper message
            return
        }
        if (!inventory.contains("hammer")) {
            if (inventory.contains("blast_fusion_hammer")) {
                // https://runescape.wiki/w/Blast_fusion_hammer?oldid=3807417
                statement("You'll need a hammer if you wish to repair the godsword.")
            } else {
                statement("You need a hammer to work the metal with.")
            }
            return
        }
        if (!has(Skill.Smithing, smithingLevel)) {
            statement("You need to have a Smithing level of at least $smithingLevel to do this.")
            return
        }
        statement("You set to work, trying to fix the ancient sword.")
        anim("smith_item")
        delay(4)
        val joined = (shards(piece) + shards(other)).toList().sorted()
        val success = inventory.transaction {
            remove(piece)
            remove(other)
            add(if (joined.size == 3) "godsword_blade" else "godsword_shards_${joined.joinToString("_and_")}")
        }
        if (!success) {
            return
        }
        exp(Skill.Smithing, 100.0)
        statement(
            """
            Even for an experienced smith it is not an easy task, but
            eventually it is done.
        """,
        )
    }

    /**
     * Numbers of the shards which [piece] is made of
     */
    private fun shards(piece: String) = piece.filter { it.isDigit() }

    private suspend fun dismantle(player: Player, option: ItemOption) {
        val godsword = option.item.id
        // The confirmation was added by January 2011: https://runescape.wiki/w/Godsword?oldid=3800745
        // TODO proper message
        player.choice("Dismantle the ${option.item.def.name}?") {
            option("Yes.") {
                detach(godsword, option.slot)
            }
            option("No.")
        }
    }

    private fun Player.detach(godsword: String, slot: Int) {
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        val success = inventory.transaction {
            replace(slot, godsword, godsword.replace("_godsword", "_hilt"))
            add("godsword_blade")
        }
        if (success) {
            message("You detach the hilt from the blade.")
        }
    }
}
