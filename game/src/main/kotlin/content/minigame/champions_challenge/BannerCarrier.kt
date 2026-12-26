package content.minigame.champions_challenge

import content.entity.gfx.areaGfx
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Imp which follows the player with a banner showing off the champions they've defeated
 * https://runescape.wiki/w/Transcript:Banner_carrier
 */
class BannerCarrier : Script {

    init {
        itemOption("Summon", "calling_beads") {
            val blocked: String? = get("no_summoning_message")
            if (blocked != null) {
                message(blocked)
                return@itemOption
            }
            if (follower != null || pet != null) {
                message("You already have a follower.")
                return@itemOption
            }
            anim("throw_calling_beads")
            delay(1)
            summon()
        }

        npcOperate("Talk-to", "banner_carrier*") { (target) ->
            if (!owns(target)) {
                return@npcOperate
            }
            npc<Happy>("Hello, guv'! What can I do for you?")
            menu(target)
        }

        npcOperate("Change-banner", "banner_carrier*") { (target) ->
            if (owns(target)) {
                changeBanner()
            }
        }

        npcOperate("Dismiss", "banner_carrier*") { (target) ->
            if (owns(target)) {
                dismiss(target)
            }
        }

        interfaceOption("Select", "champions_banner_select:banners") { (_, itemSlot) ->
            // Every banner in the list is made of three components
            set("champions_banner_choice", banners().getOrNull(itemSlot / 3) ?: return@interfaceOption)
        }

        interfaceOption("Confirm", "champions_banner_select:confirm") {
            val choice: Int? = remove("champions_banner_choice")
            close("champions_banner_select")
            val carrier = follower ?: return@interfaceOption
            if (choice == null || choice == get("champions_banner", 0) || !owns(carrier)) {
                return@interfaceOption
            }
            set("champions_banner", choice)
            carrier.anim("banner_carrier_despawn")
            delay(DESPAWN_TICKS)
            dismissFamiliar()
            summon()
        }

        interfaceClosed("champions_banner_select") {
            clear("champions_banner_choice")
            // The client changes its copy of the banner as soon as one is clicked
            sendVariable("champions_banner")
        }

        playerDespawn {
            val carrier = follower ?: return@playerDespawn
            if (carrier.id.startsWith("banner_carrier") && carrier.ownerIndex == index) {
                NPCs.remove(carrier)
            }
        }
    }

    private suspend fun Player.menu(carrier: NPC) {
        choice {
            option<Neutral>("I'd like to change the banner.") {
                npc<Happy>("Sure thing! Which one would you like?")
                changeBanner()
            }
            option<Quiz>("Aren't you tired of carrying this banner around?") {
                npc<Happy>("Nah. Besides, if I was, I'd just get replaced by one of me colleagues. You'd never notice! At least, you didn't last time. Anything else?")
                menu(carrier)
            }
            option<Quiz>("Can you leave me for now?") {
                npc<Happy>("Sure thing! Just use a bead if you need me again.")
                dismiss(carrier)
            }
            option<Neutral>("Nothing, thanks.") {
                npc<Happy>("I'll be here if you need anything.")
            }
        }
    }

    private fun Player.owns(carrier: NPC): Boolean {
        if (carrier.ownerIndex == index) {
            return true
        }
        message("This is not your banner carrier.") // TODO proper message
        return false
    }

    private fun Player.changeBanner() {
        if (open("champions_banner_select")) {
            interfaceOptions.unlockAll("champions_banner_select", "banners", 0..banners().size * 3)
        }
    }

    /**
     * Banners in the order they're listed, starting with the number of champions defeated
     */
    private fun Player.banners(): List<Int> = listOf(0) + Tables.get("champions").rows()
        .filter { it.int("index") > 0 && get("champion_defeated_${it.rowId}", false) }
        .map { it.int("index") }

    private fun Player.summon() {
        val banner = get("champions_banner", 0)
        val id = if (banner == 0) {
            "banner_carrier_${get("completed_champions_challenges", 0).coerceIn(1, MAX_CHAMPIONS)}"
        } else {
            Tables.get("champions").rows().first { it.int("index") == banner }.npc("carrier")
        }
        val carrier = NPCs.add(id, tile)
        carrier.ownerIndex = index
        carrier.mode = Follow(carrier, this)
        carrier.anim("banner_carrier_spawn")
        follower = carrier
    }

    private suspend fun Player.dismiss(carrier: NPC) {
        carrier.anim("banner_carrier_despawn")
        delay(DESPAWN_TICKS)
        areaGfx("imp_puff", carrier.tile)
        dismissFamiliar()
        message("Your imp teleports away.")
    }

    private companion object {
        private const val MAX_CHAMPIONS = 15
        private const val DESPAWN_TICKS = 2
    }
}
