package content.minigame.fishing_trawler

import content.entity.combat.hit.directHit
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * Where a crew ends up when they let the ship sink, left to float to shore on a barrel
 */
class TrawlerWreck : Script {

    init {
        objectOperate("Climb-on", "fishing_trawler_barrel") {
            statement("You climb onto the floating barrel and begin to kick your way to the shore.")
            // Taken before reaching shore as dying is only safe at sea
            directHit(20)
            if (dead) {
                return@objectOperate
            }
            tele(Areas["fishing_trawler_shore"].let { it.random(this) ?: it.random() })
            // https://youtu.be/sl6i7lK_re0?t=78
            message("You make it to the shore tired and weary.")
        }

        objectOperate("Climb-on", "fishing_trawler_barrel_2,fishing_trawler_barrel_3") {
            statement("I can't get a grip on it!")
        }

        npcSpawn("murphy_fishing_trawler_3") {
            softTimers.start("fishing_trawler_wreck")
        }

        npcTimerStart("fishing_trawler_wreck") { 9 }

        npcTimerTick("fishing_trawler_wreck") {
            if (Players.any { it.tile in Areas["fishing_trawler_wreck_sea"] }) {
                shout()
            }
            random.nextInt(9, 21)
        }
    }

    /**
     * https://oldschool.runescape.wiki/w/Transcript:Murphy?oldid=15281409#When_shipwrecked
     */
    private fun NPC.shout() {
        when (random.nextInt(5)) {
            0 -> queue("fishing_trawler_wreck_shout") {
                say("You'll need all your strength!")
                delay(2)
                say("To make it back to shore.")
            }
            1 -> say("No fishies for you today!")
            2 -> say("Arrrgh! We've sunk!")
            3 -> say("Keep your head above water shipmate.")
            4 -> say("You'll be joining Davey Jones!")
        }
    }

    companion object {
        fun sink(player: Player) {
            player.clear("fishing_trawler_crew")
            FishingTrawler.interrupt(player, "fishing_trawler_sink") {
                close("fishing_trawler_overlay")
                clearCamera()
                tele(Areas["fishing_trawler_wreck"].let { it.random(this) ?: it.random() })
                renderEmote("tread_water")
                set("fishing_trawler_swimming", true)
            }
        }

        fun rescue(player: Player) {
            if (player.remove<Boolean>("fishing_trawler_swimming") == true) {
                player.clearRenderEmote()
            }
        }
    }
}
