package content.quest.member.tree_gnome_village

import content.entity.combat.Combat
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.questStage
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class KhazardChest : Script {

    init {
        objectOperate("Open", "tree_gnome_village_chest") { (target) ->
            if (questStage("tree_gnome_village") < questStage("tree_gnome_village", "stronghold_open")) {
                message("You have no reason to search this chest.") // TODO proper message
                return@objectOperate
            }
            anim("open_chest")
            target.replace("tree_gnome_village_chest_open", ticks = 100)
            val commander = commander() ?: return@objectOperate
            commander.say("Oi! You! Get out of there.")
            Combat.combat(commander, this)
        }

        objectOperate("Search", "tree_gnome_village_chest_open") { (target) ->
            // The same object is also used by a chest near the warlord
            if (target.tile != Tile(2506, 3259, 1) || quest("tree_gnome_village") !in setOf("stronghold_open", "orb_recovered") || ownsItem("orb_of_protection")) {
                message("You search the chest, but find nothing.")
                return@objectOperate
            }
            if (!inventory.add("orb_of_protection")) {
                inventoryFull() // TODO proper message
                return@objectOperate
            }
            set("tree_gnome_village", "orb_recovered")
            refreshQuestJournal()
            commander()?.say("Oi! You! Hands off the property of General Khazard.")
            statement("You search the chest. Inside you find the gnomes' stolen orb of protection.")
        }

        objectOperate("Close", "tree_gnome_village_chest_open") { (target) ->
            if (target.tile == Tile(2506, 3259, 1)) {
                target.replace("tree_gnome_village_chest")
            }
        }
    }

    private fun Player.commander(): NPC? = NPCs.at(tile.regionLevel).firstOrNull { it.id == "khazard_commander_battlefield" && it.tile.level == 1 && !it.dead }
}
