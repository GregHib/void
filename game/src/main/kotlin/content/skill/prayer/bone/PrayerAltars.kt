package content.skill.prayer.bone

import content.achievement.hasTaskReward
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.skill.prayer.PrayerConfigs.PRAYERS
import content.skill.prayer.PrayerConfigs.USING_QUICK_PRAYERS
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.isCurses
import content.skill.prayer.praying
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

class PrayerAltars : Script {

    init {
        itemOnObjectOperate("ancient_hymnal", "prayer_altar_falador_castle,prayer_altar_normal") { (target) ->
            if (target.id != "prayer_altar_falador_castle") {
                message("Nothing interesting happens.")
                return@itemOnObjectOperate
            }
            convert(target)
        }

        objectOperate("Pray-at", "prayer_altar_zaros") {
            prayAtZaros()
        }

        objectOperate("Convert", "prayer_altar_zaros") {
            set("falador_castle_altar_zaros", false)
        }

        itemOnObjectOperate("ancient_hymnal", "prayer_altar_zaros") {
            prayAtZaros()
        }

        objectOperate("Pray", "prayer_altar_zaros_senntisten") {
            prayAtZaros()
        }

        objectOperate("Pray-at", "prayer_altar_zaros_senntisten") {
            prayAtZaros()
        }

        objectOperate("Convert", "prayer_altar_zaros_senntisten") {
            prayAtZaros()
        }

        objectOperate("Pray", "prayer_altar_*") { (target) ->
            completeTasks(target)
            pray()
            altarBoost(target)
            if (target.id == "prayer_altar_falador_castle" && !get("falador_castle_altar_zaros", false)) {
                offerSwitch()
            }
        }

        objectOperate("Pray-at", "prayer_altar_*") { (target) ->
            completeTasks(target)
            pray()
            altarBoost(target)
            if (target.id == "prayer_altar_falador_castle" && !get("falador_castle_altar_zaros", false)) {
                offerSwitch()
            }
        }

        objectOperate("Check", "prayer_altar_chaos_varrock") {
            message("An altar to the evil god Zamorak.")
        }
    }

    /**
     * Source: "Ancient hymnal" page of the RuneScape Wiki, January 2011
     */
    private fun Player.convert(altar: GameObject) {
        if (!hasTaskReward("falador_elite")) {
            message("Nothing interesting happens.")
            return
        }
        if (NPCs.at(tile.regionLevel).any { it.id.startsWith("white_knight") && !it.dead && it.tile.within(altar.tile, 8) }) {
            message("The White Knights wouldn't stand for that.") // TODO proper message
            return
        }
        set("falador_castle_altar_zaros", true)
        message("You convert the altar to Zaros.") // TODO proper message
    }

    /**
     * Two more points than normal at the altars of areas which the player has finished tasks for
     */
    private fun Player.altarBoost(altar: GameObject) {
        val boosted = when (altar.id) {
            "prayer_altar_falador_castle" -> hasTaskReward("falador_elite")
            "prayer_altar_normal" -> altar.tile == Tile(2694, 3462) && hasTaskReward("seers_village_hard")
            else -> false
        }
        if (boosted) {
            levels.boost(Skill.Prayer, 2)
        }
    }

    /**
     * Source: "Falador achievements" page of the RuneScape Wiki, January 2011
     */
    private suspend fun Player.offerSwitch() {
        if (!isCurses()) {
            return
        }
        choice("Would you like to switch to the normal Prayer book?") {
            // TODO proper message, and the option at Senntisten to enable this
            option("Yes.") {
                if (praying("turmoil")) {
                    set("altar_ed_state_task", true)
                }
                switchBook()
            }
            option("No.")
        }
    }

    private fun Player.completeTasks(altar: GameObject) {
        when {
            altar.id == "prayer_altar_lumbridge" && praying("mystic_might") -> set("gods_give_me_strength_task", true)
            altar.id == "prayer_altar_ardougne" -> set("preaching_to_the_infected_task", true)
            altar.id == "prayer_altar_port_sarim_church" && altar.tile in Areas["port_sarim_prayer_altar"] -> set("mudskip_the_light_fantastic_task", true)
            altar.tile in Areas["seers_village"] -> set("a_seer_ing_light_task", true)
        }
    }

    private fun Player.pray() {
        if (levels.getOffset(Skill.Prayer) >= 0) {
            message("You already have full Prayer points.")
        } else {
            levels.set(Skill.Prayer, levels.getMax(Skill.Prayer))
            anim("altar_pray")
            message("You recharge your Prayer points.")
            set("prayer_point_power_task", true)
        }
    }

    private suspend fun Player.prayAtZaros() {
        if (praying("soul_split")) {
            set("splitting_headache_task", true)
        }
        if (levels.getOffset(Skill.Prayer) < 0) {
            levels.set(Skill.Prayer, levels.getMax(Skill.Prayer))
            set("prayer_point_power_task", true)
            message("You recharge your Prayer points.")
        }
        switchBook()
    }

    private suspend fun Player.switchBook() {
        clear(getActivePrayerVarKey())
        this[USING_QUICK_PRAYERS] = false
        val curses = !isCurses()
        set(PRAYERS, if (curses) "curses" else "normal")
        anim("mah4_reward_stand_and_pray")
        statement(if (curses) "You switch to the Ancient Curses." else "You switch to the normal Prayer book.") // https://youtu.be/qXRRQresxCs?t=92
    }
}
