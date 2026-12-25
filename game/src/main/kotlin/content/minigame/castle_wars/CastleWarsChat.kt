package content.minigame.castle_wars

import content.bot.chat.api.BotChatApi
import content.bot.chat.api.ChatStyle
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * What a bot is up to in Castle Wars, from its role e.g. `castle_wars_zamorak_attacker` -> attacking the Saradomin castle
 */
class CastleWarsChat :
    Script,
    BotChatApi {

    init {
        botChat("ask_activity", "ask_destination") {
            val (team, role) = role(activity?.id ?: return@botChat) ?: return@botChat
            val enemy = if (team == "saradomin") "zamorak" else "saradomin"
            val ours = team.replaceFirstChar { it.uppercase() }
            val theirs = enemy.replaceFirstChar { it.uppercase() }
            sayQuick("I am playing: <MultipleChoice>.", "castle_wars", weight = 2f)
            say("playing castle wars", style = ChatStyle.Slang)
            say("I'm on the $ours team in Castle Wars.", style = ChatStyle.Formal)
            if (bot.equipped(EquipSlot.Weapon).id == "${enemy}_flag") {
                sayQuick("I have their flag!", weight = 6f)
                say("got the $theirs flag, taking it back to the $ours castle!", weight = 3f)
                return@botChat
            }
            when (role) {
                "attacker" -> {
                    sayQuick("Capture their flag!", weight = 2f)
                    sayQuick("Destroy their barricades!")
                    sayQuick("Charge!", style = ChatStyle.Blunt)
                    say("I'm attacking the $theirs castle.", weight = 3f, style = ChatStyle.Formal)
                    say("attacking the $theirs castle", weight = 3f, style = ChatStyle.Slang)
                    say("going for the $theirs flag", style = ChatStyle.Slang)
                    say("Trying to break down the $theirs door and capture their flag.", style = ChatStyle.Formal)
                }
                "hunter" -> {
                    sayQuick("Attack my opponent!", weight = 2f)
                    sayQuick("Take out their mages.")
                    say("I'm hunting $theirs players.", weight = 3f, style = ChatStyle.Formal)
                    say("killing $theirs", weight = 3f, style = ChatStyle.Slang)
                    say("looking for $theirs players to fight", style = ChatStyle.Warm)
                }
                "defender" -> {
                    sayQuick("Defend our flag!", weight = 2f)
                    sayQuick("In our castle!")
                    say("I'm defending the $ours castle.", weight = 3f, style = ChatStyle.Formal)
                    say("defending our castle", weight = 3f, style = ChatStyle.Slang)
                    say("guarding our flag from $theirs", style = ChatStyle.Warm)
                }
                "escort" -> {
                    sayQuick("Defend our flag!")
                    sayQuick("Attack my opponent!")
                    say("I'm escorting our flag carrier back to the $ours castle.", weight = 3f, style = ChatStyle.Formal)
                    say("protecting our flag runner", weight = 3f, style = ChatStyle.Slang)
                    say("helping get the flag home", style = ChatStyle.Warm)
                }
                "archer" -> {
                    sayQuick("Climb up the walls!")
                    sayQuick("Defend our flag!")
                    say("I'm shooting $theirs players from the $ours battlements.", weight = 3f, style = ChatStyle.Formal)
                    say("sniping from the walls", weight = 3f, style = ChatStyle.Slang)
                }
                "mage" -> {
                    sayQuick("Take out their mages.")
                    say("I'm casting spells at $theirs players.", weight = 3f, style = ChatStyle.Formal)
                    say("mage support for $ours", weight = 3f, style = ChatStyle.Slang)
                }
                "catapult" -> {
                    sayQuick("Fire the catapult!", weight = 3f)
                    say("I'm firing the catapult at the $theirs side.", weight = 3f, style = ChatStyle.Formal)
                    say("manning the catapult", weight = 3f, style = ChatStyle.Slang)
                }
            }
        }
    }

    /**
     * Team and role of a Castle Wars activity id, or null for anything else
     */
    private fun role(id: String): Pair<String, String>? {
        val parts = id.removePrefix("castle_wars_").split('_')
        if (!id.startsWith("castle_wars_") || parts.size != 2 || parts[0] !in TEAMS) {
            return null
        }
        return parts[0] to parts[1]
    }

    companion object {
        private val TEAMS = setOf("saradomin", "zamorak")
    }
}
