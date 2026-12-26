package content.minigame.herblore_habitat

import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Looks after every habitat patch except for the flowers and the island herbs.
 * https://runescape.wiki/w/Zombie_farmer?oldid=3901752
 */
class ZombieFarmer : Script {

    init {
        npcOperate("Talk-to", "zombie_farmer_kharazi_jungle") {
            // https://runescape.wiki/w/Transcript:Zombie_farmer
            choice {
                option<Quiz>("Would you look after my patches for me?") {
                    npc<Neutral>("Urrrrg?")
                    choice("Which patch do you want looking after?") {
                        option("The fruit tree patch.") {
                            protect("farming_fruit_tree_patch_herblore_habitat")
                        }
                        option("The vine bush patch.") {
                            protect("farming_vine_bush_patch_herblore_habitat")
                        }
                        option("The vine herb patch.") {
                            protect("farming_vine_herb_patch_herblore_habitat")
                        }
                    }
                }
                option<Quiz>("Can you sell me something?") {
                    npc<Neutral>("Urrr? ... Braaaiiinnns? Urrrr...")
                    npc<Laugh>("papa_mambo_kharazi_jungle", "Heh heh heh. No use talking to de dead, dem has nuttin' you be wantin'. If you want to buy someting, come an' talk to me.")
                }
                option<Neutral>("That's all, thanks.")
            }
        }

        npcOperate("Pay (tree patch)", "zombie_farmer_kharazi_jungle") {
            protect("farming_fruit_tree_patch_herblore_habitat")
        }

        npcOperate("Pay (bush patch)", "zombie_farmer_kharazi_jungle") {
            protect("farming_vine_bush_patch_herblore_habitat")
        }

        npcOperate("Pay (herb patch)", "zombie_farmer_kharazi_jungle") {
            protect("farming_vine_herb_patch_herblore_habitat")
        }
    }

    private suspend fun Player.protect(patch: String) {
        val crop = growing(patch)
        if (crop == null) {
            npc<Neutral>("Nothing growing in patch. No need help.") // TODO proper messages for grown, diseased and dead crops
            return
        }
        if (get("${patch}_protect", false)) {
            npc<Neutral>("Urrrrrr? Me look after patch already.") // TODO proper message
            return
        }
        val produce = produce(crop) ?: return
        val described = if (produce.startsWith("grimy_")) produce.replace("grimy_", "clean_") else produce
        val payment = EnumDefinitions.get("farming_protection").string(ItemDefinitions.get(described).id).substringAfter(": ").removeSuffix(".")
        npc<Neutral>("Help if you give me $payment.")
        val def = ItemDefinitions.get(produce)
        val item: String = def.getOrNull("farming_protect_id") ?: return
        val amount = def["farming_protect_amount", 1]
        if (!inventory.contains(item, amount) && !(ItemDefinitions.contains("${item}_noted") && inventory.contains("${item}_noted", amount))) {
            player<Sad>("I'm afraid I don't have any of those at the moment.")
            npc<Neutral>("No payment, no help.")
            return
        }
        player<Neutral>("Okay, it's a deal.")
        // Crops carry on growing while the dialogue is open
        if (growing(patch) != crop) {
            npc<Neutral>("Nothing growing in patch. No need help.") // TODO proper message
            return
        }
        if (!inventory.remove(item, amount) && !inventory.remove("${item}_noted", amount)) {
            return
        }
        set("${patch}_protect", true)
        npc<Neutral>("Urrrr, goood. Me look after patch now.")
    }

    /**
     * Only healthy crops which are still growing end in a stage number
     */
    private fun Player.growing(patch: String): String? {
        val value = get(patch, "weeds_3")
        if (value.startsWith("weeds") || value.contains("diseased") || value.contains("dead") || value.substringAfterLast("_").toIntOrNull() == null) {
            return null
        }
        return value.substringBeforeLast("_")
    }

    private fun produce(crop: String): String? = ObjectDefinitions.getOrNull("${crop}_tree_fruit_1")?.getOrNull("harvest")
        ?: ObjectDefinitions.getOrNull("${crop}_bush_berry_1")?.getOrNull("harvest")
        ?: "grimy_$crop".takeIf { ItemDefinitions.contains(it) }
}
