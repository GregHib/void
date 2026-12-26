package content.activity.beacon_network

import content.activity.beacon_network.Beacons.Companion.RESTOKE_AMOUNT
import content.activity.beacon_network.Beacons.Companion.burnableLogs
import content.activity.beacon_network.Beacons.Companion.canBurn
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import content.quest.questStarted
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.equips
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Requests every beacon keeper answers: tending the fire, showing the network map and taking in macaws.
 *
 * https://runescape.wiki/w/Beacon_Keeper?oldid=3843692
 */
class BeaconKeepers : Script {

    init {
        for (row in Tables.get("beacon_keepers").rows()) {
            val keeper = row.rowId
            val ids = if (keeper == "stubthumb") "stubthumb_3,stubthumb_4" else "${keeper}_3"

            npcOperate("Information", ids) {
                if (helpful(keeper)) {
                    showMap(keeper)
                }
            }

            for (logs in Tables.get("beacon_logs").rows()) {
                itemOnNPCOperate(logs.rowId, ids) { (_, item) ->
                    if (helpful(keeper)) {
                        useLogs(row, item.id)
                    }
                }
            }

            itemOnNPCOperate("macaw_pouch", ids) { (target) ->
                talkWith(target)
                when {
                    keeper == "doronbol" && !catspeak() -> feedDoronbol(target, row)
                    !helpful(keeper) -> return@itemOnNPCOperate
                    get("${beacon(keeper)}_macaw", false) -> player<Neutral>(row.string("macaw_owned"))
                    else -> offerMacaw(target, row)
                }
            }
        }
    }

    private fun Player.helpful(keeper: String): Boolean {
        if (helps(keeper)) {
            return true
        }
        message("The fire tender isn't willing to help you yet.") // TODO proper message
        return false
    }

    private suspend fun Player.useLogs(row: RowDefinition, logs: String) {
        val beacon = beacon(row.rowId)
        when (get("${beacon}_state", "empty")) {
            "empty", "loaded" -> message("There's no fire here for the fire tender to tend.")
            "dying" -> player<Neutral>("Since I'm here and the beacon's fire is dying down, I might as well tend the fire myself.")
            else -> {
                if (get("${beacon}_spare_logs", "") != "") {
                    message("You've already left logs with this fire tender.")
                    return
                }
                if (get("beacon_skip_keeper_warning", false)) {
                    leaveLogs(row, logs)
                    return
                }
                choice("Do you want to give five logs to the fire tender?") {
                    option("Yes.") {
                        leaveLogs(row, logs)
                    }
                    option("No.") {
                        player<Neutral>("I think I'll hang on to my logs after all.")
                    }
                    option("Yes. Please don't ask me for confirmation again.") {
                        set("beacon_skip_keeper_warning", true)
                        leaveLogs(row, logs)
                    }
                }
            }
        }
    }

    private fun Player.leaveLogs(row: RowDefinition, logs: String) {
        if (!canBurn(logs, RESTOKE_AMOUNT) || !stock(row, logs)) {
            message("The fire tender needs five of the same type of log to maintain this fire.")
            return
        }
        message("You give the fire tender 5 ${logs.toLowerSpaceCase()}.")
    }

    /**
     * Without the amulet there's no telling him it isn't a snack
     */
    private suspend fun Player.feedDoronbol(target: NPC, row: RowDefinition) {
        if (get("${beacon(row.rowId)}_macaw", false)) {
            player<Neutral>(row.string("macaw_owned"))
            return
        }
        if (giveMacaw(target, row)) {
            npc<Happy>("Mioaw. Miaow miaow miaow meeeeooow!")
        }
    }

    companion object {
        private fun beacon(keeper: String): String = Tables.get("beacons").rows().first { it.npcOrNull("keeper") == keeper }.rowId

        /**
         * Whether [keeper] has had whatever they want before they'll look after a beacon
         */
        fun Player.helps(keeper: String): Boolean = when (keeper) {
            "orry_wilderness" -> questStarted("family_crest")
            "ube_wilderness" -> get("beacon_ube_fruit", false)
            "waldo_wilderness" -> !Settings["grandExchange.tutorial.required", false] || questCompleted("grand_exchange_tutorial")
            "gjalp" -> get("unlocked_emote_stomp", false)
            "brother_fintan" -> get("edgeville_monastery_order_member", false) && hasMax(Skill.Prayer, 53)
            "stubthumb" -> get("beacon_stubthumb_hat", false)
            "doronbol" -> catspeak() && questCompleted("a_tail_of_two_cats")
            "crate_wilderness" -> get("beacon_crate_eel", false)
            "egg" -> questCompleted("troll_romance") && questCompleted("my_arms_big_adventure")
            "nanuq" -> hasMax(Skill.Summoning, 81)
            else -> true
        }

        fun Player.catspeak(): Boolean = equips("catspeak_amulet") || equips("catspeak_amulet_e")

        /**
         * Greets the player and offers everything [target] can help with
         * @param farAway explanation of why a macaw is needed to see distant beacons
         * @param chatter options particular to this keeper
         */
        suspend fun Player.beaconKeeper(target: NPC, greet: Boolean = true, farAway: suspend Player.() -> Unit = { sharpEyes() }, chatter: ChoiceOption.() -> Unit) {
            val row = Rows.get("beacon_keepers.${target.id}")
            if (greet) {
                npc<Happy>(line(row, "greeting"))
            }
            choice {
                option<Quiz>("Could you look after this beacon for me?") {
                    tend(row)
                }
                option<Quiz>("Can you tell me about other beacons?") {
                    npc<Happy>(line(row, "map"))
                    showMap(target.id)
                }
                if (!get("${beacon(target.id)}_macaw", false)) {
                    option<Quiz>("Is it possible to get information about beacons that are further away?") {
                        farAway()
                        if (inventory.contains("macaw_pouch")) {
                            if (target.id != "doronbol") {
                                npc<Happy>(line(row, "macaw_seen"))
                            }
                            offerMacaw(target, row)
                        }
                    }
                }
                chatter()
                option<Neutral>("I'm done talking to you, now!") {
                    npc<Neutral>(line(row, "bye"))
                }
            }
        }

        private suspend fun Player.sharpEyes() {
            npc<Neutral>("I can tell you about the state of the beacons in either direction, up to the last fires that are lit.")
            npc<Neutral>("I could probably tell you about the other beacons as well, but I'd need the help of a macaw.")
            player<Quiz>("A macaw?")
            npc<Neutral>("Yes. Macaws have the ability to fly high into the air and see things that are much further away.")
            npc<Neutral>("They are also highly intelligent and can be trained to provide the exact information I'd need for a complete overview of the beacon network.")
        }

        private suspend fun Player.tend(row: RowDefinition) {
            val beacon = beacon(row.rowId)
            when (get("${beacon}_state", "empty")) {
                "empty", "loaded" -> npc<Neutral>(line(row, "unlit"))
                "dying" -> npc<Neutral>(line(row, "dying"))
                else -> {
                    if (get("${beacon}_spare_logs", "") != "") {
                        npc<Happy>(line(row, "stocked"))
                        return
                    }
                    if (burnableLogs(RESTOKE_AMOUNT) == null) {
                        message("You must give the fire tender five of the same type of log for the beacon.")
                        npc<Neutral>(line(row, "short"))
                        return
                    }
                    if (get("beacon_skip_keeper_warning", false)) {
                        handOverLogs(row)
                        return
                    }
                    npc<Quiz>(line(row, "ask"))
                    choice("Do you want to give five logs to the fire tender?") {
                        option("Yes.") {
                            handOverLogs(row)
                        }
                        option("No.") {
                            player<Neutral>("I think I'll keep hold of my logs for now.")
                            npc<Neutral>(line(row, "refused"))
                        }
                        option("Yes. Please don't ask me for confirmation in future.") {
                            set("beacon_skip_keeper_warning", true)
                            handOverLogs(row)
                        }
                    }
                }
            }
        }

        private suspend fun Player.handOverLogs(row: RowDefinition) {
            val logs = burnableLogs(RESTOKE_AMOUNT) ?: return
            if (stock(row, logs)) {
                player<Happy>("Here are five logs for you.")
                npc<Happy>(line(row, "thanks"))
            }
        }

        /**
         * Leaves [logs] with a keeper to put on the fire once it starts to die down
         */
        private fun Player.stock(row: RowDefinition, logs: String): Boolean {
            val beacon = beacon(row.rowId)
            if (get("${beacon}_state", "empty") != "lit" || get("${beacon}_spare_logs", "") != "" || !inventory.remove(logs, RESTOKE_AMOUNT)) {
                return false
            }
            set("${beacon}_spare_logs", logs)
            return true
        }

        private suspend fun Player.offerMacaw(target: NPC, row: RowDefinition) {
            choice("Do you want to give the fire tender your macaw?") {
                option("Yes.") {
                    if (giveMacaw(target, row)) {
                        if (target.id == "doronbol") {
                            npc<Happy>("Thank you very much; what a delightful snack! You're so very considerate.")
                            player<Neutral>("Hey, wait! That's not why I brought you a macaw.")
                            npc<Neutral>("Oh, fine, whatever. Lucky for you, I've just had a big breakfast. I suppose I can use the macaw to give you more detailed information about the fire network, at least until I'm hungry again.")
                        } else {
                            npc<Happy>(line(row, "macaw"))
                        }
                    }
                }
                option("No.") {
                    player<Neutral>("I think I'll keep my macaw for now.")
                    if (target.id == "doronbol") {
                        npc<Neutral>("Shame. I could have used a snack.")
                        player<Quiz>("What was that?")
                        npc<Neutral>("Oh, nothing.")
                    } else {
                        npc<Neutral>(line(row, "macaw_refused"))
                    }
                }
            }
        }

        private fun Player.giveMacaw(target: NPC, row: RowDefinition): Boolean {
            if (!inventory.remove("macaw_pouch")) {
                return false
            }
            set("${beacon(row.rowId)}_macaw", true)
            target.anim("beacon_${row.string("kind")}_release_macaw")
            target.gfx("beacon_macaw_fly_away")
            return true
        }

        private fun Player.showMap(keeper: String) {
            set("beacon_map_location", Tables.int("beacons.${beacon(keeper)}.index"))
            open("beacon_map")
            sendScript("beacon_map_refresh")
        }

        private fun Player.line(row: RowDefinition, column: String): String = row.string(column)
            .replace("{name}", name)
            .replace("{man}", if (male) "man" else "woman")
            .replace("{dude}", if (male) "dude" else "dudette")
            .replace("{Dude}", if (male) "Dude" else "Dudette")
    }
}
