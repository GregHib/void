package content.activity.beacon_network

import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.questCompleted
import content.quest.refreshQuestJournal
import content.skill.firemaking.Firemaking.Companion.firemakingBonus
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds

/**
 * Loading, lighting and burning of the fourteen beacons between the River Salve and the Frozen Waste Plateau.
 *
 * https://web.archive.org/web/20110201/http://www.runescape.com/kbase/viewarticle.ws?article_id=790
 * https://runescape.wiki/w/All_Fired_Up_(minigame)?oldid=3901128
 */
class Beacons : Script {

    init {
        playerSpawn {
            if (burn()) {
                timers.start("beacon_network")
            }
        }

        objectOperate("Add-logs", "beacon_unlit,beacon_snow_unlit,beacon_grass_unlit") { (target) ->
            addLogs(target)
        }

        objectOperate("Add-logs", "beacon_dying,beacon_snow_dying,beacon_grass_dying") { (target) ->
            restoke(target)
        }

        objectOperate("Light", "beacon_loaded,beacon_snow_loaded,beacon_grass_loaded") { (target) ->
            light(target)
        }

        itemOnObjectOperate("tinderbox", "beacon_loaded,beacon_snow_loaded,beacon_grass_loaded") { (target) ->
            light(target)
        }

        for (row in Tables.get("beacon_logs").rows()) {
            itemOnObjectOperate("${row.rowId},${row.rowId}_noted", "beacon_unlit,beacon_snow_unlit,beacon_grass_unlit") { (target, item) ->
                addLogs(target, item.id)
            }

            itemOnObjectOperate("${row.rowId},${row.rowId}_noted", "beacon_dying,beacon_snow_dying,beacon_grass_dying") { (target, item) ->
                restoke(target, item.id)
            }
        }

        timerStart("beacon_network") { 5 }

        timerTick("beacon_network") {
            if (burn()) Timer.CONTINUE else Timer.CANCEL
        }

        // Fires lit while testing the network don't burn down until the quest is over
        variableSet("all_fired_up") { _, _, to ->
            if (to != "completed") {
                set("beacon_keepers", "strangers")
                return@variableSet
            }
            set("beacon_keepers", "allies")
            for (row in Tables.get("beacons").rows()) {
                if (alight(row.rowId)) {
                    set("${row.rowId}_stoked", epochSeconds())
                }
            }
            timers.startIfAbsent("beacon_network")
        }
    }

    private suspend fun Player.addLogs(target: GameObject, item: String? = null) {
        val beacon = target.id
        if (!canUse(beacon)) {
            return
        }
        val logs = chooseLogs(item, LOAD_AMOUNT, "twenty") ?: return
        anim("beacon_add_logs") // TODO unverified animation
        delay(3)
        if (get("${beacon}_state", "empty") != "empty" || !inventory.remove(logs, LOAD_AMOUNT)) {
            return
        }
        set("${beacon}_logs", logs)
        set("${beacon}_state", "loaded")
        refreshQuestJournal()
    }

    private suspend fun Player.restoke(target: GameObject, item: String? = null) {
        val beacon = target.id
        if (!canUse(beacon)) {
            return
        }
        val logs = chooseLogs(item, RESTOKE_AMOUNT, "five") ?: return
        anim("beacon_add_logs") // TODO unverified animation
        delay(3)
        if (get("${beacon}_state", "empty") != "dying" || !inventory.remove(logs, RESTOKE_AMOUNT)) {
            return
        }
        set("${beacon}_logs", logs)
        set("${beacon}_state", "lit")
        message("The beacon blazes back to life.")
        if (quest("all_fired_up") == "restoke_beacon") {
            set("all_fired_up", "beacon_restoked")
            refreshQuestJournal()
            return
        }
        // Burning for as long as a fresh fire of the new logs is a guess
        // TODO how long five logs should add is unknown, sources only say the beacon returns to full strength
        set("${beacon}_stoked", epochSeconds())
    }

    /**
     * The logs to put on the fire, [item] when used directly otherwise the first the player has [amount] of
     */
    private suspend fun Player.chooseLogs(item: String?, amount: Int, words: String): String? {
        val logs = if (item == null) burnableLogs(amount) else item.takeIf { canBurn(it, amount) }
        if (logs == null) {
            if (item?.endsWith("_noted") ?: inventory.items.any { it.isNote && Rows.getOrNull("beacon_logs.${it.noted?.id}") != null }) {
                message("Banknotes may be paper, but you can't burn them on the beacon.")
                return null
            }
            message("You must have $amount of the same type of log which you have the Firemaking level to burn.")
            return null
        }
        if (get("beacon_skip_log_warning", false)) {
            return logs
        }
        var confirmed = false
        choice("Do you want to use $words logs on the fire?") {
            option("Yes.") {
                confirmed = true
            }
            option("No.") {
                message("You decide not to add any logs to the fire after all.")
            }
        }
        return if (confirmed) logs else null
    }

    private suspend fun Player.light(target: GameObject) {
        val beacon = target.id
        if (!canUse(beacon)) {
            return
        }
        if (!inventory.contains("tinderbox")) {
            message("You need a tinderbox to light this beacon.") // TODO proper message
            return
        }
        anim("beacon_light")
        delay(3)
        if (get("${beacon}_state", "empty") != "loaded") {
            return
        }
        set("${beacon}_state", "lit")
        when (quest("all_fired_up")) {
            "first_beacon" -> {
                set("all_fired_up", "first_beacon_lit")
                refreshQuestJournal()
                return
            }
            "second_beacon" -> {
                set("beacon_river_salve_state", "dying")
                set("all_fired_up", "second_beacon_lit")
                refreshQuestJournal()
                return
            }
        }
        set("${beacon}_stoked", epochSeconds())
        timers.startIfAbsent("beacon_network")
        val alight = Tables.get("beacons").rows().count { alight(it.rowId) }
        var experience = Tables.int("beacons.$beacon.xp")
        if (!get("${beacon}_bonus", false)) {
            set("${beacon}_bonus", true)
            experience += Tables.intList("beacon_network.beacon_network.bonus_xp")[alight - 1]
        }
        exp(Skill.Firemaking, experience / 10.0 * firemakingBonus())
        earnRewards(alight)
    }

    /**
     * Lets the player know King Roald has something for them, unless they already own it
     */
    private suspend fun Player.earnRewards(alight: Int) {
        val earned = Tables.get("beacon_rewards").rows().filter {
            alight >= it.int("beacons") && !get("${it.rowId}_earned", false) && !ownsItem(it.rowId)
        }
        for (reward in earned) {
            set("${reward.rowId}_earned", true)
        }
        for (reward in earned) {
            // TODO proper message, no recording of it has been found
            item(reward.rowId, "Congratulations! You have kept ${reward.string("count")} beacons alight simultaneously! Why don't you talk to King Roald in Varrock? He has a special reward for you.")
        }
    }

    private suspend fun Player.canUse(beacon: String): Boolean {
        val permitted = when (quest("all_fired_up")) {
            "completed" -> true
            "first_beacon", "restoke_beacon" -> beacon == "beacon_river_salve"
            "second_beacon" -> beacon == "beacon_rag_and_bone_man"
            else -> false
        }
        if (!permitted) {
            message("I don't think I should meddle with this right now.")
            return false
        }
        if (!has(Skill.Firemaking, Tables.int("beacons.$beacon.level"), message = true)) {
            return false
        }
        when (beacon) {
            "beacon_monastery" if !get("edgeville_monastery_order_member", false) -> {
                message("You need to have joined the Monastery to use this beacon.") // TODO proper message
                return false
            }
            "beacon_goblin_village" if !questCompleted("land_of_the_goblins") -> {
                message("You need to have completed Land of the Goblins to use this beacon.") // TODO proper message
                return false
            }
            "beacon_god_wars" if !get("beacon_god_wars_repaired", false) -> {
                brokenWindbreak()
                return false
            }
        }
        return true
    }

    /**
     * https://runescape.wiki/w/Transcript:Nanuq
     */
    private suspend fun Player.brokenWindbreak() {
        if (!hasMax(Skill.Summoning, 81)) {
            statement("The beacon won't stay alight until the windbreak has been repaired.") // TODO proper message
            return
        }
        npc<Neutral>("nanuq_3", "Grrrrrrrrrrr. Groooowliowlioooo!<br>(I wouldn't bother. That beacon won't stay alight until that windbreak gets repaired.)")
        npc<Neutral>("nanuq_3", "Rawwrrr grrrrowl.<br>(I've been trying to chew the fibres together with my teeth, but for some reason, that just seems to make it worse.)")
        player<Quiz>("Hmm. Could you use a little help with that?")
        npc<Neutral>("nanuq_3", "Grrrrrrrrrrumph...grr.<br>(Perhaps a more pedestrian approach would suffice. I suspect someone with opposable thumbs could fix it with a needle and several pieces of jute fibre.)")
        npc<Quiz>("nanuq_3", "Grrrah?<br>(You wouldn't have time for a little DIY, would you?)")
        player<Neutral>("I'll see what I can do.")
        npc<Neutral>("nanuq_3", "Grrroooorrgh.<br>(Much obliged.)")
    }

    /**
     * Burns down each fire by how long ago it was last stoked, so time spent offline counts too.
     * TODO offline burning is inferred from a variable Jagex named "firedup_last_logout"
     * @return whether any beacons are still alight
     */
    private fun Player.burn(): Boolean {
        val now = epochSeconds()
        var alight = false
        for (row in Tables.get("beacons").rows()) {
            val beacon = row.rowId
            if (!alight(beacon)) {
                continue
            }
            var stoked = get("${beacon}_stoked", 0)
            if (stoked == 0) {
                continue
            }
            var dies = stoked + blazeSeconds(beacon)
            val spare = get("${beacon}_spare_logs", "")
            if (now >= dies && spare != "") {
                stoked = dies
                set("${beacon}_stoked", stoked)
                set("${beacon}_logs", spare)
                clear("${beacon}_spare_logs")
                dies = stoked + blazeSeconds(beacon)
            }
            if (now >= dies + DYING_SECONDS) {
                set("${beacon}_state", "empty")
                clear("${beacon}_stoked")
                clear("${beacon}_logs")
                continue
            }
            alight = true
            val state = if (now >= dies) "dying" else "lit"
            if (get("${beacon}_state", "empty") != state) {
                set("${beacon}_state", state)
            }
        }
        if (!alight) {
            // Bonus experience can only be earned again once the whole network has gone out
            for (row in Tables.get("beacons").rows()) {
                clear("${row.rowId}_bonus")
            }
        }
        return alight
    }

    private fun Player.blazeSeconds(beacon: String): Int = Tables.int("beacon_logs.${get("${beacon}_logs", "logs")}.blaze") * 3 / 5

    companion object {
        private const val LOAD_AMOUNT = 20
        const val RESTOKE_AMOUNT = 5

        /**
         * 710 ticks whichever logs are used https://runescape.wiki/w/All_Fired_Up_(minigame)?oldid=37325619
         */
        private const val DYING_SECONDS = 426

        fun Player.alight(beacon: String): Boolean {
            val state = get("${beacon}_state", "empty")
            return state == "lit" || state == "dying"
        }

        /**
         * First type of logs the player is carrying [amount] of and has the level to burn
         */
        fun Player.burnableLogs(amount: Int): String? = Tables.get("beacon_logs").rows().firstOrNull { canBurn(it.rowId, amount) }?.rowId

        fun Player.canBurn(logs: String, amount: Int): Boolean = inventory.contains(logs, amount) && Rows.getOrNull("beacon_logs.$logs") != null && has(Skill.Firemaking, Tables.int("firemaking.$logs.level"))
    }
}
