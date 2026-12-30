package content.minigame.mobilising_armies

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.title
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * The four officers of A.R.M.S. in the officer tower: Serjeant Cole, Commander Loman, War-chief Reeves and
 * Lord Marshal Brogan. Each opens his reward shop and Spoils of War, imbues rings and grants rank prefixes, which
 * only show inside the command centre.
 */
class Officers : Script {

    init {
        npcOperate("Talk-to", "serjeant_cole*") {
            if (training()) {
                return@npcOperate
            }
            player<Neutral>("Excuse me, sir.")
            npc<Quiz>("Yes?")
            choice("Choose an option:") {
                option<Quiz>("Who are you?") {
                    npc<Neutral>("I am Serjeant Cole, an officer of A.R.M.S. for 4 years, I'll have you know.")
                    player<Quiz>("What's 'arms', except for handy limbs?")
                    npc<Neutral>("The Army Recruitment and Mobilisation Society. We're here to make sure that all war heroes and warriors can earn a living through honourable combat.")
                    npc<Neutral>("It's a job of great responsibility that you could learn from.")
                    player<Neutral>("You seem very proud.")
                    npc<Happy>("Naturally. There is no higher honour.")
                }
                option<Quiz>("Can I exchange my reward credits?") {
                    // TODO proper message: the line for female players is unknown
                    npc<Neutral>("So, you're a ${if (male) "man" else "woman"} of combat, are you? I've a selection of reward items and spoils of war. I can also imbue rings.")
                    rewards("serjeant_cole", "Imbue rings.", "I've changed my mind.")
                }
                option<Quiz>("Can I change my rank prefix please?") {
                    changePrefix("serjeant_cole")
                }
                option<Neutral>("Sorry, I thought you were someone else.")
            }
        }

        npcOperate("Talk-to", "commander_loman*") {
            if (training()) {
                return@npcOperate
            }
            player<Quiz>("Sir - erm, permission to speak?")
            npc<Neutral>("Yes.")
            choice("Choose an option:") {
                option<Quiz>("What rank are you?") {
                    npc<Neutral>("I am a commander. As you ask, I have been here nine years and am third-in-command of A.R.M.S.")
                    npc<Quiz>("Now, you didn't salute, did you?")
                    player<Sad>("Oh, sorry sir.")
                    anim("emote_salute")
                    npc<Neutral>("Better now than never, but try not to forget - especially if you speak to higher officers.")
                    player<Quiz>("What are they like?")
                    npc<Neutral>("Remember your place, young commander. You should not be asking such questions.")
                    player<Sad>("Sorry, sir.")
                }
                option<Quiz>("Can I exchange my reward credits?") {
                    npc<Neutral>("Well, you must be getting proficient to have reached my office. What are you looking for?")
                    if (rewards("commander_loman", "Imbued rings.", "I've changed my mind, sir.")) {
                        npc<Neutral>("Then be on your way.")
                    }
                }
                option<Quiz>("Can I change my rank prefix please?") {
                    changePrefix("commander_loman")
                }
                option<Quiz>("May I leave, sir?") {
                    npc<Neutral>("By all means.")
                }
            }
        }

        npcOperate("Talk-to", "war_chief_reeves*") {
            if (training()) {
                return@npcOperate
            }
            anim("emote_salute")
            player<Neutral>("Permission to speak, sir.")
            npc<Neutral>("Granted.")
            choice("Choose an option:") {
                option<Neutral>("My compliments on your office.") {
                    npc<Neutral>("Yes, well, after 16 years of hard work as war-chief here at A.R.M.S., it's to be expected.")
                    player<Neutral>("If you don't mind me saying, sir, I'd guess that you've seen a few interesting battles.")
                    npc<Neutral>("Most definitely. I remember running into battle with nothing but my fists as weapons.")
                    player<Neutral>("Must have been a long fight.")
                    npc<Neutral>("Indeed. Word has spread of some of your victories - congratulations are in order.")
                    player<Happy>("Thank you, sir. That means a lot.")
                    npc<Neutral>("Just keep an eye on your surroundings and be aware of your enemy and I'm sure you'll do fine.")
                }
                option<Quiz>("May I exchange my reward credits?") {
                    npc<Neutral>("I suppose I can grant you this. What are you after?")
                    rewards("war_chief_reeves", "Imbued rings.", "Actually, nothing.")
                }
                option<Quiz>("Can I change my rank prefix please?") {
                    changePrefix("war_chief_reeves")
                }
                option<Quiz>("Excuse me, may I leave?") {
                    npc<Neutral>("Dismissed.")
                }
            }
        }

        npcOperate("Talk-to", "lord_marshal_brogan*") {
            if (training()) {
                return@npcOperate
            }
            anim("emote_salute")
            player<Neutral>("P-p-permission to speak freely, sir.")
            npc<Neutral>("Go ahead.")
            choice("Choose an option:") {
                option<Quiz>("May I ask: how long have you worked here?") {
                    npc<Neutral>("It seems you have earned it. I've been here 41 years; A.R.M.S. is my life and all I know.")
                    player<Quiz>("Sir, do you mind me asking questions?")
                    npc<Neutral>("That's fine. I do rather enjoy sharing my knowledge and experience.")
                    player<Quiz>("That's most kind, sir. Did you found the organisation?")
                    npc<Neutral>("That I did. I fought in many battles years ago, when things were a lot less stable than today. When the battles ended, I asked my fellow war veterans if they'd fancy using their expertise to explore distant lands.")
                    npc<Neutral>("The problem was that it was hard to find a leader and few had any money. So, A.R.M.S. was the natural solution, where anyone could command and be given enough resources to fund an expedition.")
                    player<Quiz>("And it was popular, Lord Marshal?")
                    npc<Happy>("Far too popular! So many people were interested that it quickly changed from non-violent expeditions to funded battles but, as veterans of war, nobody minded.")
                    player<Happy>("Very interesting. Thank you sir.")
                }
                option<Quiz>("Please may I exchange my reward credits?") {
                    npc<Neutral>("That you may. What are you looking for in particular?")
                    if (rewards("lord_marshal_brogan", "Imbue rings.", "Sorry, permission to leave, sir.")) {
                        npc<Neutral>("You may.")
                    }
                }
                option<Quiz>("Can I change my rank prefix please?") {
                    changePrefix("lord_marshal_brogan")
                }
                option<Neutral>("Sorry, permission to leave, sir.") {
                    npc<Neutral>("You may.")
                }
            }
        }

        npcOperate("Rewards-shop", "serjeant_cole*,commander_loman*,war_chief_reeves*,lord_marshal_brogan*") { (target) ->
            if (training()) {
                return@npcOperate
            }
            openRewards(target.def(this).stringId, "mobilising_armies_reward_shop")
        }

        npcOperate("Rewards-spoils", "serjeant_cole*,commander_loman*,war_chief_reeves*,lord_marshal_brogan*") { (target) ->
            if (training()) {
                return@npcOperate
            }
            openRewards(target.def(this).stringId, "mobilising_armies_reward_spoils")
        }

        npcOperate("Rewards-enchant", "serjeant_cole*,commander_loman*,war_chief_reeves*,lord_marshal_brogan*") { (target) ->
            if (training()) {
                return@npcOperate
            }
            val officer = target.def(this).stringId
            if (outranked(officer)) {
                return@npcOperate
            }
            imbueRings(officer)
        }

        entered("mobilising_armies_camp") {
            showPrefix()
        }

        exited("mobilising_armies_camp") {
            showPrefix()
        }

        entered("mobilising_armies_tower_basement") {
            showPrefix()
        }

        exited("mobilising_armies_tower_basement") {
            showPrefix()
        }
    }

    /**
     * The officers have no time for anyone still in Junior Cadet Mal's training
     * @return whether the player was turned away
     */
    private suspend fun Player.training(): Boolean {
        if (get("mobilising_armies_tutorial", 0) >= MobilisingArmiesTutorial.FINISHED) {
            return false
        }
        statement("You should continue working with Junior Cadet Mal first.") // TODO proper message
        return true
    }

    private fun Player.outranked(officer: String): Boolean {
        val rank = Rows.get("mobilising_armies_officers.$officer").int("rank")
        if (get("mobilising_armies_rank", 0) >= rank) {
            return false
        }
        message("You need a Rank of $rank to trade with this officer.") // TODO proper message
        return true
    }

    /**
     * The reward shop and Spoils of War read whose stock to show from the officer variable when they open
     */
    private fun Player.openRewards(officer: String, id: String) {
        if (outranked(officer)) {
            return
        }
        set("mobilising_armies_officer", officer)
        open(id)
    }

    /**
     * @return true if the player changed their mind
     */
    private suspend fun Player.rewards(officer: String, imbue: String, leave: String): Boolean {
        when (choice(listOf("Reward items.", "Spoils of war.", imbue, leave))) {
            1 -> openRewards(officer, "mobilising_armies_reward_shop")
            2 -> openRewards(officer, "mobilising_armies_reward_spoils")
            3 -> imbueRings(officer)
            4 -> {
                player<Neutral>(leave)
                return true
            }
        }
        return false
    }

    private suspend fun Player.changePrefix(officer: String) {
        npc<Neutral>("Of course. What rank prefix would you like?")
        val tier = Rows.get("mobilising_armies_officers.$officer").int("tier")
        val prefixes = Tables.get("mobilising_armies_prefixes").rows().filter { it.int("id") <= tier }
        val choice = choice(listOf("No prefix.") + prefixes.map { "${it.string("name")}." }, "Choose an option:")
        if (choice == -1) {
            return
        }
        val prefix = prefixes.getOrNull(choice - 2)
        player<Neutral>(if (prefix == null) "No prefix." else "${prefix.string("name")}.")
        npc<Neutral>("As you wish. Remember that this will only be applicable in the Mobilising Armies area.")
        set("mobilising_armies_prefix", prefix?.int("id") ?: 0)
        showPrefix()
        if (prefix == null) {
            message("Your prefix has been removed.") // TODO proper message
            return
        }
        message("Your prefix has been changed to: <col=AA44AA>${prefix.string("name")} </col>.")
    }

    /**
     * Prefixes are entries of the player title enum 1093 and only apply in the Mobilising Armies area
     */
    private fun Player.showPrefix() {
        val prefix = get("mobilising_armies_prefix", 0)
        val shown = prefix > 0 && (tile in Areas["mobilising_armies_camp"] || tile in Areas["mobilising_armies_tower_basement"])
        val value = if (shown) prefix else -1
        if (title != value) {
            title = value
        }
    }

    private suspend fun Player.imbueRings(officer: String) {
        val rings = Tables.get("mobilising_armies_imbues").rows().filter { it.string("officer") == officer }
        val imbued = Tables.get("mobilising_armies_imbues").rows().firstOrNull { inventory.contains(it.item("imbued")) }
        val lines = mutableListOf<String>()
        if (officer == "serjeant_cole") {
            npc<Neutral>("I can imbue gold rings for you, giving you additional combat boosts. It'll cost ${cost(rings.first()).toDigitGroupString()} reward credits.")
            lines.add("Yes, please.")
        } else {
            npc<Neutral>("I can imbue a few rings to give ${if (officer == "commander_loman") "you " else ""}additional combat boosts. Which would you like?")
            lines.addAll(rings.map { "${it.string("name")} (${cost(it).toDigitGroupString()} reward credits)" })
        }
        if (imbued != null) {
            lines.add("Can you remove the enchantment from my item?")
        }
        // Lord Marshal Brogan's five rings leave no room to decline
        if (officer != "lord_marshal_brogan") {
            lines.add("No, thanks.")
        }
        val choice = pagedChoice(lines)
        when {
            choice == -1 -> return
            choice < rings.size -> imbue(rings[choice], if (officer == "serjeant_cole") "Yes, please." else "${rings[choice].string("name")}, please.")
            lines[choice] == "No, thanks." -> player<Neutral>("No, thanks.")
            imbued != null -> removeImbue(imbued)
        }
    }

    /**
     * Menus of more than five lines are split in two with "More" and "Previous"
     * @return index of the line picked, -1 if the menu was closed
     */
    private suspend fun Player.pagedChoice(lines: List<String>): Int {
        if (lines.size <= 5) {
            val choice = choice(lines)
            return if (choice == -1) -1 else choice - 1
        }
        while (true) {
            val first = choice(lines.take(4) + "More")
            if (first != 5) {
                return first - 1
            }
            val second = choice(listOf("Previous") + lines.drop(4))
            if (second != 1) {
                return if (second == -1) -1 else second + 2
            }
        }
    }

    private fun cost(row: RowDefinition): Int = EnumDefinitions.int("mobilising_armies_imbue_costs", row.item("ring"))

    private suspend fun Player.imbue(row: RowDefinition, request: String) {
        player<Neutral>(request)
        if (!inventory.contains(row.item("ring"))) {
            player<Sad>("Actually, I don't have any of those rings with me.")
            return
        }
        val cost = cost(row)
        if (get("mobilising_armies_reward_credits", 0) < cost) {
            npc<Neutral>("You don't have enough reward credits for that.") // TODO proper message
            return
        }
        if (!inventory.replace(row.item("ring"), row.item("imbued"))) {
            return
        }
        dec("mobilising_armies_reward_credits", cost)
        npc<Happy>("There you go! If you want to remove the effect, come back and I'll do it for free.")
    }

    private suspend fun Player.removeImbue(row: RowDefinition) {
        player<Quiz>("Can you remove the enchantment from my item?")
        if (!inventory.replace(row.item("imbued"), row.item("ring"))) {
            return
        }
        npc<Neutral>("There you go, the enchantment is gone.") // TODO proper message
    }
}
