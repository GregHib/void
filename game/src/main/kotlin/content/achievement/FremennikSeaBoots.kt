package content.achievement

import content.area.fremennik_province.rellekka.FremennikName
import content.entity.player.dialogue.Drunk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class FremennikSeaBoots : Script {

    init {
        objectApproach("Step", "miscellania_broken_pier") {
            approachRange(4)
            if (taskRewardWorn("fremennik_sea_boots", EquipSlot.Feet) < 2) {
                message("You need to be wearing Fremennik sea boots 2 to jump that far.") // TODO proper message
                return@objectApproach
            }
            val east = tile.x < 2575
            walkToDelay(Tile(if (east) 2573 else 2576, 3862))
            anim("agilty_shortcut_jump")
            exactMoveDelay(Tile(if (east) 2576 else 2573, 3862), 30, if (east) Direction.EAST else Direction.WEST)
        }

        objectOperate("Walk-on", "jatizso_mine_slippery_log") {
            val inside = tile.y < 10183
            if (!inside && taskRewardWorn("fremennik_sea_boots", EquipSlot.Feet) < 4) {
                message("You'll need some special boots to cross that log.")
                return@objectOperate
            }
            walkOverDelay(tile.copy(y = if (inside) 10185 else 10181))
        }

        npcOperate("Talk-to", "hallvar_jatizso_troll_cave") {
            npc<Happy>("Hello there! Would you like me to turn your ores into certificates?") // TODO proper message
            player<Quiz>("Certificates?") // TODO proper message
            npc<Neutral>("Paper, then. Hand them over.") // TODO proper message
            certOres()
        }

        npcOperate("Cert-ore", "hallvar_jatizso_troll_cave") {
            certOres()
        }

        npcOperate("Talk-to", "peer_the_seer_rellekka") {
            if (!questCompleted("fremennik_trials")) {
                npc<Neutral>("What do you want from me, outlander?") // TODO The Fremennik Trials
                return@npcOperate
            }
            npc<Drunk>("Uuuh... what was that dark presence I felt?")
            npc<Shock>("!")
            npc<Neutral>("Ahem, sorry about that.")
            npc<Neutral>("Is there something I can do for you, ${FremennikName.of(this)}?") // TODO proper message
            choice {
                if (hasTaskReward("fremennik_easy")) {
                    option<Quiz>("Can you deposit some things for me?") {
                        // TODO proper message
                        open("bank_deposit_box")
                    }
                }
                option<Neutral>("No, I was just passing by.") // TODO proper message
            }
        }

        npcOperate("Deposit", "peer_the_seer_rellekka") {
            if (!hasTaskReward("fremennik_easy")) {
                npc<Neutral>("I only do that for those who have proved themselves in the Fremennik Province.") // TODO proper message
                return@npcOperate
            }
            open("bank_deposit_box")
        }
    }

    private fun Player.certOres() {
        inventory.transaction {
            for (index in inventory.indices) {
                val ore = inventory[index].id
                if ((ore == "coal" || ore.endsWith("_ore")) && ItemDefinitions.getOrNull("${ore}_noted") != null) {
                    clear(index)
                    add("${ore}_noted")
                }
            }
        }
    }
}
