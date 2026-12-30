package content.skill.summoning.familiar

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.random

class Hydra : Script {
    init {
        // Regrowth - the hydra regrows a felled tree from its stump. Object-target special through
        // the scroll + points gate, so it only charges on a real regrow. Farming-patch trees are
        // player-side variables rather than world stumps.
        FamiliarSpecialMoves.obj("hydra_familiar") { stump ->
            val patch: String? = if (stump.id.startsWith("farming_")) get<String>(stump.id) else null
            if (patch?.endsWith("_stump") == false || patch == null && !stump.id.endsWith("_stump")) {
                message("Your familiar can only regrow the stumps of felled trees.")
                return@obj false
            }
            val hydra = follower ?: return@obj false
            hydra.anim("regrowth")
            hydra.gfx("regrowth")
            if (patch != null) {
                set(stump.id, patch.replace("_stump", "_life1"))
                if (stump.id == "farming_tree_patch_falador") {
                    set("ive_changed_my_mind_task", true)
                }
                return@obj true
            }
            // Fire the stump's pending regrow timer to bring the tree back at once; a stump with no
            // timer is itself a replacement, so removing it restores the original tree.
            if (!GameObjects.timers.execute(stump)) {
                GameObjects.remove(stump)
            }
            true
        }

        npcOperate("Interact", "hydra_familiar") {
            when (random.nextInt(4)) {
                0 -> {
                    npc<Neutral>("Raaaspraaasp? (Isn't it hard to get things done with just one head?)")
                    player<Happy>("Not really!")
                    npc<Neutral>("Raaasp raaaaap raaaasp? (Well I suppose you work with what you got, right?")
                    npc<Neutral>("Raaaaaasp raaaasp raaaasp. (At least he doesn't have someone whittering in their ear all the time.)")
                    npc<Neutral>("Raaaaaaasp! (Quiet, you!)")
                }
                1 -> {
                    npc<Neutral>("Raaaasp raaaasp! (Man, I feel good!)")
                    npc<Neutral>("Raaasp ssssss raaaasp. (That's easy for you to say.)")
                    player<Happy>("What's up?")
                    npc<Neutral>("Raaa.... (well...)")
                    npc<Neutral>("Raaaaasp sss rassssp. (Don't pay any attention, they are just feeling whiny.)")
                    player<Happy>("But they're you, aren't they?")
                    npc<Neutral>("Raaaasp raasp rasssp! (Don't remind me!)")
                }
                2 -> {
                    npc<Neutral>("Rassssp rasssssp! (You know, two heads are better than one!)")
                    npc<Neutral>("Raaaasp rassssp sssssp.... (Unless you're the one doing all the heavy thinking....)")
                    player<Happy>("I think I'll stick to one for now, thanks.")
                }
                3 -> {
                    npc<Neutral>("Raaaaaaasp. (Siiiigh.)")
                    npc<Neutral>("Raasp raasp raaaaasp? (What's up this time?)")
                    player<Happy>("Can I help?")
                    npc<Neutral>("Rasssp ssssssp? raaaaasp raaaasp. (Do you mind? This is a private conversation.)")
                    player<Happy>("Well, excu-u-use me.")
                }
            }
        }
    }
}
