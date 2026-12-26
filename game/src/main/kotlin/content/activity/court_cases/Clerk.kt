package content.activity.court_cases

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.addOrDrop
import content.quest.questComplete
import content.quest.questJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds

/**
 * The courthouse clerk hands out cases, takes them back, and pays out for the ones won.
 */
class Clerk : Script {

    init {
        npcOperate("Talk-to", "court_clerk") {
            if (!CourtCases.unlocked(this)) {
                npc<Neutral>("Court is not in session today.") // TODO proper message
                return@npcOperate
            }
            if (get("court_reward", 0) != 0) {
                npc<Happy>("Well, hello. I'm glad you stopped by, I have a reward for you from the last case you completed. You'll need to collect it before you can do any more cases.")
                player<Happy>("Great!")
                reward()
                return@npcOperate
            }
            val completed = CourtCases.completed(this)
            if (completed >= 5 && !get("court_wig_given", false)) {
                milestone("court_wig_given", "barrister_wig", "Now you've done 5 cases, the courthouse would like to give you a barrister wig!", "I'm glad you stopped by. I just realised")
            }
            // The barrister top was added for ten cases on 27 October 2010; its dialogue isn't recorded.
            if (completed >= 10 && !get("court_top_given", false)) {
                milestone("court_top_given", "barrister_top", "Now you've done 10 cases, the courthouse would like to give you a barrister top!", "I'm glad you stopped by. I just realised")
            }
            if (completed >= CourtCases.CASES && !get("court_gavel_given", false)) {
                milestone("court_gavel_given", "gavel", "Now you've done 16 cases, the courthouse would like to give you a gavel!", "I'm glad you stopped by, I just realised")
            }
            if (completed == 0 && get("court_case", 0) == 0 || CourtCases.active(this)) {
                summons()
                return@npcOperate
            }
            menu()
        }
    }

    private suspend fun Player.milestone(variable: String, item: String, gift: String, opening: String) {
        npc<Happy>("Oh, hello $name. $opening I missed out one of your rewards. $gift")
        addOrDrop(item)
        set(variable, true)
        npc<Happy>("There you go! Now you'll look the part.")
        player<Happy>("Thanks!")
        npc<Quiz>("Now, what was it you wanted to talk to me about?")
    }

    private suspend fun Player.menu() {
        val lost = lostRewards()
        choice("What do you want to talk about?") {
            option("Court summons.") {
                summons()
            }
            if (lost.isNotEmpty() || earnedRewards().isNotEmpty()) {
                option("Rewards.") {
                    lostAndFound()
                }
            }
            option("Court procedures.") {
                procedures()
            }
            option("Check cases.") {
                player<Quiz>("I'd like to see which cases I've completed.")
                npc<Neutral>("Hmm, let's take a look.")
                history()
            }
            option("Nothing.")
        }
    }

    private suspend fun Player.summons() {
        if (CourtCases.active(this)) {
            npc<Quiz>("How's the current case going?")
            choice {
                option<Happy>("It's going fine.") {
                    npc<Happy>("That's good to hear.")
                }
                option<Sad>("It's not going so well.") {
                    npc<Neutral>("Well, make sure to research your case. Check the filing cabinet for details of your case.")
                }
                option<Quiz>("I'd like some more information.") {
                    procedures(asked = true)
                }
                option<Sad>("I'd like to give up the case.") {
                    npc<Sad>("Hmm, too bad. Well, I'll take all those files off you. You can try again later, if you like.")
                    CourtCases.clear(this)
                }
            }
            return
        }
        if (get("court_case", 0) != 0) {
            npc<Neutral>("Ah, so you have a case, but haven't picked a side.")
            pickSide()
            return
        }
        if (CourtCases.completed(this) == 0) {
            set("court_case", 1)
            pickSide()
            return
        }
        if (CourtDocuments.summoned(this) != 0) {
            pickSide()
            return
        }
        npc<Neutral>("Sorry, I can't give you any more cases. If we have need of you we'll get in touch by sending a court summons.")
        player<Quiz>("How will I get the summons?")
        npc<Neutral>("We have ways. You might find one while fishing, completing treasure trails, fighting monsters, or pickpocketing. Although, if you're pickpocketing, I don't want to know about it!")
        player<Neutral>("Okay, I'll keep an eye out.")
    }

    private suspend fun Player.pickSide() {
        val days = CourtCases.daysLeft(this)
        if (days > 0) {
            // https://runescape.wiki/w/Court_Cases?oldid=3823739 "you can only complete one court case every 2 weeks"
            npc<Neutral>("The court can't hear that case for another $days ${if (days == 1) "day" else "days"}. Come back then.") // TODO proper message
            return
        }
        npc<Quiz>("Would you like to defend or prosecute?")
        choice {
            option("Defend.") {
                defend()
            }
            option("Prosecute.") {
                if (has(Skill.Attack, 65)) {
                    npc<Neutral>("You choose to prosecute.")
                    activate("prosecute")
                    return@option
                }
                npc<Sad>("Ah, sorry. You can only prosecute if you have an Attack level of 65 or more. You could always defend them, instead. Would you like to do that?")
                choice {
                    option<Neutral>("Yes, I'll defend.") {
                        defend()
                    }
                    option<Neutral>("No, I'd rather not.")
                }
            }
        }
    }

    private suspend fun Player.defend() {
        // https://runescape.wiki/w/Court_Cases?oldid=3823739 "defend their client (requires 65 Defence)"
        if (!has(Skill.Defence, 65)) {
            npc<Sad>("Ah, sorry. You can only defend if you have a Defence level of 65 or more.") // TODO proper message
            return
        }
        npc<Neutral>("You choose to defend.")
        activate("defend")
    }

    private suspend fun Player.activate(side: String) {
        val case = get("court_case", 0)
        if (Tables.boolOrNull("court_cases.$case.orb") == true && !get("court_orb_explained", false)) {
            set("court_orb_explained", true)
            npc<Happy>("Ah, a viewing orb! This case has a crime scene that needs investigating. I see from your record that this is your first case with a viewing orb. I'll take you through the procedure.")
            player<Neutral>("Okay.")
            npc<Neutral>("The viewing orb has a recording of the crime scene on it which you can step into and explore. Once you are in the recording of the crime scene, the orb will provide you with a magnifying glass. Use this on items in the scene to investigate them thoroughly, and whatever you find can be used in court to support your case. You won't be able to take anything from the crime scene, since it doesn't really exist. You can return at any time during the case to investigate further.")
            npc<Neutral>("Look in the filing cabinet by my desk for more details on your case. When you feel prepared, use the stairs to enter the courtroom.")
        }
        set("court_side", side)
    }

    private suspend fun Player.procedures(asked: Boolean = false) {
        if (!asked) {
            player<Quiz>("I'd like to ask about court procedures.")
        }
        npc<Happy>("Well, ask away. Hopefully I can help.")
        var asking = true
        while (asking) {
            choice("Choose an option:") {
                option<Quiz>("Could you just run me through the whole process again?") {
                    npc<Neutral>("I can, if you pay attention this time!")
                    npc<Neutral>("If you have received a court summons, or would like to do a simple case, speak to me and I'll get you squared away.")
                    npc<Neutral>("Once you have an active case, look in the filing cabinet next to my desk. In there, you'll find all the case reports and extra materials you'll need. Make sure you read through them before you start your investigation.")
                    npc<Neutral>("Some cases will require you to track down witnesses and suspects to conduct interviews. Check your case report to find out if you need to do this.")
                    npc<Neutral>("Finally, some cases will require you to investigate the crime scene. You'll get a viewing orb with your case reports if you need to do this.")
                    player<Neutral>("Wow, that's going to be a lot of work!")
                    npc<Happy>("That's not even the half of it!")
                    npc<Neutral>("Having investigated your case, you'll be ready for the trial. Head downstairs into the courtroom to begin.")
                    npc<Neutral>("Present your physical evidence, call witnesses to make statements, and present your arguments clearly.")
                    npc<Neutral>("Once you feel confident that you have made your case, summarise it to the Jury. I'd recommend trying to find a member of the Jury who looks sympathetic to your case. Then the Jury will pronounce their verdict.")
                    player<Sad>("Yikes, what have I got myself into?")
                    npc<Happy>("Oh, don't worry about it too much. There's no time limit on how long it takes you to complete a case and we'll reward you well for your hard work.")
                }
                option<Quiz>("Where can I find people involved in the case?") {
                    npc<Neutral>("Defendants are held here, in the jail cells. You can speak to them at any time.")
                    npc<Neutral>("Witnesses are quite often still at their places of residence; your case report should indicate where.")
                }
                option<Quiz>("How do I get information about the case?") {
                    npc<Neutral>("I'd start by looking in the filing cabinet next to me. All the case reports are in there. Once you have your reports, read through them to familiarise yourself with the case.")
                    npc<Neutral>("Sometimes a report will recommend interviewing witnesses or suspects. Defendants are held here, in the jail cells. You can speak to them any time.")
                    npc<Neutral>("Witnesses are quite often still at their places of residence; your case report should indicate where.")
                    player<Neutral>("Okay, I'll get started.")
                }
                option<Neutral>("Actually, I don't have any questions.") {
                    npc<Neutral>("Well, I'll speak to you later.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.reward() {
        val case = get("court_reward", 0)
        val side = if (CourtCases.prosecuting(this)) Skill.Attack else Skill.Defence
        val items = Tables.stringListOrNull("court_cases.$case.rewards").orEmpty()
        val amounts = Tables.intListOrNull("court_cases.$case.amounts").orEmpty()
        for ((index, item) in items.withIndex()) {
            addOrDrop(item, amounts[index])
        }
        val xp = Tables.int("court_cases.$case.xp")
        exp(side, xp.toDouble())
        set(CourtCases.completeVariable(case), true)
        // https://runescape.wiki/w/Court_Cases?oldid=3823739 "you may only do one court case every 14 days (2 weeks) from
        // Batch 2 (very rare), while Batch 1 (rare) can all be done with no delays"
        if (Tables.int("court_cases.$case.batch") == 2) {
            set("court_last_case", epochSeconds())
        }
        set("court_reward", 0)
        CourtCases.clear(this)
        // The quest scroll with a gavel on it, reading "You have completed a court case!", "9000 Defence XP" and
        // "Rainbow afro" in a recording of 10 January 2011 (youtu.be/ipHPp2-5IB8 at 214 s). How a stack of items is
        // worded is a guess.
        val lines = items.mapIndexed { index, item ->
            val name = ItemDefinitions.get(item).name
            if (amounts[index] == 1) name else "${amounts[index]} x $name"
        }
        questComplete("a court case", listOf("$xp ${side.name} XP") + lines, Item("gavel"))
    }

    private fun Player.earnedRewards(): List<String> = listOfNotNull(
        "barrister_wig".takeIf { get("court_wig_given", false) },
        "barrister_top".takeIf { get("court_top_given", false) },
        "gavel".takeIf { get("court_gavel_given", false) },
        "rainbow_afro".takeIf { CourtCases.complete(this, PARTY_PETE) },
    )

    private fun Player.lostRewards(): List<String> = earnedRewards().filter { !ownsItem(it) }

    private suspend fun Player.lostAndFound() {
        player<Sad>("I've lost a reward I got from a court case.")
        npc<Neutral>("Really? Well, we cast a spell on them so they always return here if lost. Let's see if there is anything in the lost and found.")
        val lost = lostRewards()
        if (lost.isEmpty()) {
            npc<Neutral>("Hmm your ${earnedRewards().first().replace("_", " ")} isn't here. You must have stored it some where.")
            player<Neutral>("Thanks for taking a look.")
            return
        }
        for (item in lost) {
            if (!inventory.add(item)) {
                message("You don't have enough inventory space.")
                break
            }
            when (item) {
                "barrister_top" -> npc<Happy>("Ah ha! Here's your barrister's top. Try not to lose it this time.")
                "barrister_wig" -> npc<Happy>("Here's your wig. So be more careful with it.")
                "gavel" -> npc<Happy>("Ah ha! Here's your gavel. Try not to lose it this time.")
                else -> npc<Happy>("Well, I'll be, here's your afro. Try to keep track of it.")
            }
        }
        player<Neutral>("Thanks for taking a look.")
    }

    private fun Player.history() {
        // The court history interface isn't identified in the cache; the quest scroll stands in for it.
        val lines = (1..CourtCases.CASES).map { case ->
            val colour = if (CourtCases.complete(this, case)) "<col=00aa00>" else "<col=aa0000>"
            "$colour${Tables.string("court_cases.$case.title")}"
        }
        questJournal("Court Cases", listOf("Cases completed: ${CourtCases.completed(this)} of ${CourtCases.CASES}", "") + lines)
    }

    companion object {
        private const val PARTY_PETE = 11
    }
}
