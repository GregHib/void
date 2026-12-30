package content.quest.member.back_to_my_roots

import content.entity.combat.Combat.Companion.combat
import content.entity.combat.killer
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import content.quest.questCompleted
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.util.concurrent.TimeUnit

/**
 * Source: "Jade vine" and "Wild jade vine" pages of the RuneScape Wiki, January 2011
 */
class JadeVine : Script {

    init {
        // A fight which was left has to be started again
        playerSpawn {
            regrow()
        }

        playerDespawn {
            val vine: NPC = remove("wild_jade_vine_fight") ?: return@playerDespawn
            if (vine.index != -1) {
                NPCs.remove(vine)
            }
        }

        npcDespawn("wild_jade_vine") {
            owner?.regrow()
        }

        objectOperate("Prune", "jade_vine_branches_#") { (target) ->
            if (!inventory.contains("secateurs") && !inventory.contains("magic_secateurs")) {
                message("You need a pair of secateurs to prune the vine.") // TODO proper message
                return@objectOperate
            }
            val branches = target.def(this).stringId.removePrefix("jade_vine_branches_").toInt()
            anim("pruning_all_fairy")
            delay(3)
            set("farming_jade_vine_patch_ardougne", "jade_vine_life$branches")
            exp(Skill.Farming, 30.0)
            message("You prune the jade vine.") // TODO proper message
        }

        objectOperate("Attack", "wild_jade_vine_patch") { (target) ->
            fight(target)
        }

        // The patch it grows from blocks line of sight
        npcOperate("Attack", "wild_jade_vine") {
            if (!canWound(it.target.def)) {
                return@npcOperate
            }
            it.replace { combat(this, it.target) }
        }

        npcDeath("wild_jade_vine") {
            val killer = killer as? Player ?: return@npcDeath
            killer["farming_jade_vine_patch_ardougne"] = "weeds_0"
            killer["vine_detta_task"] = true
            killer.exp(Skill.Woodcutting, 202.0)
            killer.addOrDrop("jade_vine_seed")
        }

        canAttack("wild_jade_vine") {
            if (equipped(EquipSlot.Weapon).id.endsWith("hatchet")) {
                return@canAttack true
            }
            message("You need to be wielding a hatchet to hurt the vine.") // TODO proper message
            false
        }

        npcOperate("Talk-to", "horacio") {
            if (!questCompleted("back_to_my_roots")) {
                npc<Neutral>("Hello there! Lovely day for a spot of gardening.") // TODO Back to my Roots
                return@npcOperate
            }
            npc<Happy>("How's the jade vine coming along?") // TODO proper message
            if (get("farming_jade_vine_patch_ardougne", "weeds_3").startsWith("jade_vine") || ownsItem("jade_vine_seed")) {
                return@npcOperate
            }
            if (!inventory.add("jade_vine_seed")) {
                npc<Neutral>("I've got another seed for you, but you've no room for it.") // TODO proper message
                return@npcOperate
            }
            item("jade_vine_seed", "Horacio gives you a jade vine seed.") // TODO proper message
        }
    }

    /**
     * Lets a vine which wasn't killed be fought again
     */
    private fun Player.regrow() {
        if (get("farming_jade_vine_patch_ardougne", "weeds_3") == "jade_vine_fight") {
            set("farming_jade_vine_patch_ardougne", "jade_vine_life7")
        }
    }

    private fun Player.canWound(vine: NPCDefinition): Boolean {
        if (has(Skill.Slayer, vine["slayer_level", 0])) {
            return true
        }
        message("You need a higher slayer level to know how to wound this monster.")
        return false
    }

    private fun Player.fight(patch: GameObject) {
        if (!equipped(EquipSlot.Weapon).id.endsWith("hatchet")) {
            message("You'll need to be wielding a hatchet to fight the vine!")
            return
        }
        if (!inventory.contains("secateurs") && !inventory.contains("magic_secateurs")) {
            message("You need secateurs to help with the vines.")
            return
        }
        if (!canWound(NPCDefinitions.get("wild_jade_vine"))) {
            return
        }
        set("farming_jade_vine_patch_ardougne", "jade_vine_fight")
        val vine = NPCs.add("wild_jade_vine", patch.tile, ticks = TimeUnit.MINUTES.toTicks(10), owner = this)
        set("wild_jade_vine_fight", vine)
        vine.interactPlayer(this, "Attack")
    }
}
