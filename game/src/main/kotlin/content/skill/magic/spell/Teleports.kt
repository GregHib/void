package content.skill.magic.spell

import content.area.wilderness.daemonheim.DungeoneeringParty
import content.quest.quest
import content.quest.questCompleted
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit

class Teleports : Script {

    init {
        interfaceOption("Cast", "*_spellbook:*_teleport") {
            val component = it.component
            if (!component.endsWith("home_teleport")) {
                cast(it.id, it.component)
                return@interfaceOption
            }
            val book = it.id.removeSuffix("_spellbook")
            if (!Teleport.takeOff(this, book, component)) {
                return@interfaceOption
            }
            if (!Teleport.removeItems(this, book, component)) {
                return@interfaceOption
            }
            var total = 0
            for (i in 1 until 18) {
                val delay = AnimationDefinitions.get("home_tele_$i")["ticks", 0]
                weakQueue("home_teleport", total) {
                    start("teleport_delay", 1)
                    gfx("home_tele_$i")
                    anim("home_tele_$i")
                }
                total += delay
            }
            weakQueue("home_teleport", total) {
                start("teleport_delay", 1)
                if (component == "lumbridge_home_teleport") {
                    tele(Areas["lumbridge_teleport"].random())
                    set("click_your_heels_three_times_task", true)
                    startHomeTeleportCooldown()
                } else if (component == "edgeville_home_teleport") {
                    tele(Areas["edgeville_home_teleport"].random())
                    set("living_on_the_edge_task", true)
                    startHomeTeleportCooldown()
                } else if (component == "lunar_home_teleport") {
                    tele(Areas["lunar_home_teleport"].random())
                    startHomeTeleportCooldown()
                } else if (component == "home_teleport") {
                    val map = dungeonMap
                    if (map == null) {
                        // Failsafe in-case someone gets stuck outside dungeoneering
                        set("in_dungeoneering", true)
                        DungeoneeringParty.leave(this)
                    } else {
                        tele(map.startTile())
                    }
                }
            }
        }

        // Registered under the book's type ("modern") because takeOff is keyed by type, not spell.
        teleportTakeOff("modern") {
            if (it != "lumbridge_home_teleport") {
                return@teleportTakeOff true
            }
            canUseHomeTeleport()
        }

        teleportTakeOff("ancient") {
            if (it != "edgeville_home_teleport") {
                return@teleportTakeOff true
            }
            canUseHomeTeleport()
        }

        teleportTakeOff("lunar") {
            if (it != "lunar_home_teleport") {
                return@teleportTakeOff true
            }
            canUseHomeTeleport()
        }

        itemOption("Read", "*_teleport", handler = ::teleport)
        itemOption("Break", "*_teleport", handler = ::teleport)

        teleportRemoveItems("modern", ::castSpell)
        teleportRemoveItems("ancient") { removeSpellItems(it) }
        teleportRemoveItems("lunar", ::castSpell)
        teleportRemoveItems("dungeoneering") { removeSpellItems(it) }

        teleportTakeOff("modern") {
            when (it) {
                "ardougne_teleport" if (quest("plague_city") != "completed_with_spell") -> {
                    message("You haven't learnt how to cast this spell yet.")
                    false
                }
                "ape_atoll_teleport" -> questCompleted("recipe_for_disaster")
                else -> true
            }
        }

        teleportRemoveItems("scroll", ::removeItem)
        teleportRemoveItems("tablet", ::removeItem)
    }

    private fun castSpell(player: Player, spell: String): Boolean {
        if (!player.removeSpellItems(spell)) {
            return false
        }
        when (spell) {
            "ardougne_teleport" -> player["ardougne_express_task"] = true
            "watchtower_teleport" -> player["who_wants_to_watch_the_watchtower_task"] = true
            "ourania_teleport" -> player["ourania_mania_task"] = true
        }
        return true
    }

    private fun Player.canUseHomeTeleport(): Boolean {
        val seconds = remaining("home_teleport_timeout", epochSeconds())
        if (seconds > 0) {
            val remaining = TimeUnit.SECONDS.toMinutes(seconds.toLong())
            message("You have to wait $remaining ${"minute".plural(remaining)} before trying this again.")
            return false
        }
        return !hasClock("teleport_delay")
    }

    private fun Player.startHomeTeleportCooldown() {
        start("home_teleport_timeout", TimeUnit.MINUTES.toSeconds(30).toInt(), epochSeconds())
    }

    fun removeItem(player: Player, item: String): Boolean = player.inventory.remove(item)

    fun teleport(player: Player, option: ItemOption) {
        val definition = Areas.getOrNull(player.destination(option.item.id)) ?: return
        val type = if (Areas.getOrNull(option.item.id)?.tags?.contains("scroll") == true) "scroll" else "tablet"
        Teleport.teleport(player, definition.area.random(player)!!, type, spell = option.item.id)
    }

    /**
     * Some teleports can be changed by finishing tasks
     */
    private fun Player.destination(teleport: String) = if (get("${teleport}_toggled", false)) Tables.string("task_toggles.$teleport.area") else teleport

    fun Player.cast(id: String, component: String) {
        val xp = Tables.intOrNull("spells.$component.xp") ?: 0
        val book = id.removeSuffix("_spellbook")
        Teleport.teleport(this, area = destination(component), type = book, xp = xp / 10.0, spell = component)
    }
}
