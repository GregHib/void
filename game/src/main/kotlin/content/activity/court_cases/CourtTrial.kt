package content.activity.court_cases

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.clearInstance
import content.quest.instanceOffset
import content.quest.setInstanceLogout
import content.quest.smallInstance
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * A trial in a private copy of the courtroom: the judge lists the evidence and witnesses, the jury reacts to each
 * argument, and a summary aimed at one juror ends it. Leaving the courtroom starts the trial over.
 */
class CourtTrial : Script {

    init {
        // The bench is walled in on three sides, so the judge is spoken to from the floor of the court.
        objectApproach("Talk-to", "court_judge_bench") {
            approachRange(JUDGE_RANGE)
            steps.clear()
            if (!get("court_in_trial", false)) {
                return@objectApproach
            }
            if (get("court_verdict_given", false)) {
                leave(this)
                return@objectApproach
            }
            if (get("court_reward", 0) != 0) {
                npc<Happy>("court_judge", "That was a well-presented case. You may leave when you like.")
                return@objectApproach
            }
            judge()
        }

        npcApproach("Talk-to", "court_prosecutor,court_defender") { (target) ->
            approachRange(DESK_RANGE)
            steps.clear()
            if (!get("court_in_trial", false)) {
                return@npcApproach
            }
            if (get("court_reward", 0) != 0) {
                player<Happy>("You presented a good case!")
                npc<Happy>(target.id, "Thank you.")
                player<Quiz>("What's with the balloons?")
                npc<Neutral>(target.id, "Ah, the courthouse was built over the old Party Room.")
                npc<Neutral>(target.id, "Balloons we can handle; it's when the dancing knights show up that it gets troublesome.")
                return@npcApproach
            }
            val number = get("court_case", 0)
            val case = cases[number] ?: return@npcApproach
            player<Quiz>("Could you state your case for me?")
            // Only the second batch of cases have a summary.
            val summary = Tables.stringListOrNull("court_cases.$number.${if (target.id == "court_prosecutor") "prosecution" else "defence"}_summary")?.joinToString(" ")
            if (summary.isNullOrEmpty()) {
                npc<Neutral>(target.id, "Sure.")
                with(case) {
                    opposition()
                }
                return@npcApproach
            }
            npc<Quiz>(target.id, "Sure. Would you like a summary or the full case?")
            choice("What would you like?") {
                option("Summary") {
                    npc<Neutral>(target.id, summary)
                }
                option("Full case") {
                    with(case) {
                        opposition()
                    }
                }
            }
        }

        objectApproach("Exit", "court_gate") {
            approachRange(DESK_RANGE)
            steps.clear()
            if (!get("court_in_trial", false)) {
                return@objectApproach
            }
            open("fade_out")
            delay(2)
            leave(this)
            open("fade_in")
        }

        // https://runescape.wiki/w/Court_Cases?oldid=5098513 "If one lands on either of these squares you can click on it to
        // pop it... All other balloons cannot be popped." "You can't reach that." follows the verdict in a recording of
        // 9 June 2010 (youtu.be/OGLuuNsiPzQ at 597 s).
        objectApproach("Burst", "party_balloon_*") { interact ->
            val target = interact.target
            // Balloons anywhere else are walked up to as usual
            if (!get("court_in_trial", false)) {
                approachRange(1)
                interact.operate()
                return@objectApproach
            }
            approachRange(DESK_RANGE)
            steps.clear()
            val reach: List<Int> = get("no_movement_tiles") ?: listOf(tile.id)
            if (target.tile.id !in reach || !GameObjects.contains(target)) {
                message("You can't reach that.")
                return@objectApproach
            }
            anim("prison_pete_stomp")
            sound("prison_pete_balloon_pop")
            target.remove(collision = false)
            GameObjects.add("${target.id}_popped", target.tile, target.shape, target.rotation, ticks = 2, collision = false)
        }

        // TODO proper message
        blockTeleports("You can't teleport out of the courtroom.") { get("court_in_trial", false) }

        // The case was dropped in the middle of its trial.
        variableSet("court_case") { _, _, to ->
            if (to == null && get("court_in_trial", false)) {
                leave(this)
            }
        }
    }

    private suspend fun Player.judge() {
        npc<Quiz>("court_judge", "What can I do for you?")
        choice("What would you like to ask?") {
            option("Your Honour, could you explain what I need to do?") {
                player<Quiz>("Your Honour, could you remind me of what I need to do?")
                advice()
            }
            option("Your Honour, I'd like to present evidence.") {
                evidence(this)
            }
            option("Your Honour, I'd like to call a witness.") {
                player<Neutral>("Your Honour, I would like to call a witness.")
                witnesses(this)
            }
            option("Your Honour, I'd like to summarise my case.") {
                player<Neutral>("Your Honour, I would like to finish by summarising my case to the Jury.")
                appeal(this)
            }
        }
    }

    private suspend fun Player.advice() {
        val other = if (CourtCases.prosecuting(this)) "Defence" else "Prosecution"
        npc<Neutral>("court_judge", "Of course.")
        npc<Neutral>("court_judge", "You may leave at any time through the gate behind you. You'll have to start the trial from the beginning when you return. You may call witnesses by speaking to me and, when you are finished with a witness, simply talk to me and call the next one.")
        npc<Neutral>("court_judge", "Your job is to disprove the evidence presented by the $other by cross-examining your witnesses and presenting evidence of your own. If you need to hear the $other's case again, just speak to them.")
    }

    companion object {
        /**
         * Each case's trial, registered by its script under the case's number.
         */
        val cases = arrayOfNulls<CourtCase>(CourtCases.CASES + 1)

        private const val EVIDENCE_TOPICS = 5
        private const val JUDGE_RANGE = 5
        private const val DESK_RANGE = 6
        private const val BALLOONS = 20
        private const val BALLOON_TICKS = 200
        private val balloons = listOf("yellow", "red", "blue", "green", "purple", "white", "pair", "trio")
        private const val REACTION_TICKS = 4

        // The verdict's arithmetic is a guess: the wiki only says choices are "good, inconsequential or severely damage"
        // a case and that a failed case is usually returned undecided.
        private const val MENU_SIZE = 5

        private val courtroom = Region(7234)
        private val courthouse = Tile(2736, 3469)

        // Prosecution at the west desk, Defence at the east desk and witnesses in the box east of the bench, as in
        // a recording of 10 January 2011 (youtu.be/ipHPp2-5IB8 at 104 s and 154 s); the exact tiles are read off it.
        private val prosecutionDesk = Tile(1817, 4242)
        private val defenceDesk = Tile(1821, 4242)
        private val stand = Tile(1822, 4245)

        // The view cuts to the jury while it reacts (same recording, 126 s); where the camera sits is a guess.
        private val juryCamera = Tile(1820, 4242)
        private val juryCentre = Tile(1815, 4242)
        private const val JURY_CAMERA_HEIGHT = 400
        private const val JURY_HEIGHT = 150
        private val juryVoice = Tile(1815, 4243)
        private val jury = listOf(Tile(1815, 4241), Tile(1814, 4241), Tile(1815, 4243), Tile(1814, 4243))

        private val agreeing = listOf("Hmmm. Yes, that seems logical.", "*Whispers* That seems very likely.", "Why, that's a very good argument.", "By Jove, that's right!")
        private val bored = listOf("I'm bored.", "So, what did you have for lunch?", "*Whispers* Guthix, my back hurts.", "Zzz zzz zzzz.")

        suspend fun begin(player: Player) {
            val case = player["court_case", 0]
            val trial = cases[case] ?: return
            player.open("fade_out")
            player.delay(2)
            reset(player)
            player.smallInstance(courtroom, levels = 1)
            player.setInstanceLogout(courthouse)
            val offset = player.instanceOffset()
            val prosecuting = CourtCases.prosecuting(player)
            NPCs.add(if (prosecuting) "court_defender" else "court_prosecutor", (if (prosecuting) defenceDesk else prosecutionDesk).add(offset), Direction.NORTH)
            NPCs.add("court_stand_$case", stand.add(offset), Direction.SOUTH)
            NPCs.add("court_jury", juryVoice.add(offset), Direction.EAST)
            // https://runescape.wiki/w/Court_Cases?oldid=3823739 "As prosecutor, you are only able to move between the two
            // squares behind your table... As defender, you cannot move at all". The desk is two tiles wide.
            player.tele((if (prosecuting) prosecutionDesk else defenceDesk).add(offset))
            player.face(Direction.NORTH)
            player["no_movement_message"] = "You can't leave your desk during a trial." // TODO proper message
            if (prosecuting) {
                player["no_movement_tiles"] = listOf(prosecutionDesk.add(offset).id, prosecutionDesk.addX(1).add(offset).id)
            }
            player["court_in_trial"] = true
            player.open("fade_in")
            player.delay(2)
            commence(player, case)
            if (prosecuting) {
                with(trial) {
                    player.opening()
                }
                evidence(player, opening = true)
                return
            }
            if (player["court_judge_explained", 0] == 0) {
                player["court_judge_explained"] = 1
                explain(player)
            }
            with(trial) {
                player.opposition()
            }
        }

        /**
         * The jury is won over by the argument about the evidence or witness in front of them.
         */
        suspend fun juryAgrees(player: Player) {
            val topic = player["court_topic", 0]
            val agreed = player["court_topics_agreed", 0]
            val bit = 1 shl topic
            if (player[decided(topic), false] && agreed and bit == 0) {
                return
            }
            if (!player[decided(topic), false]) {
                player[decided(topic)] = true
                player["court_topics_agreed"] = agreed or bit
                player.inc("court_jury_agreed")
            }
            react(player, "nod", agreeing.random(random))
            player.message("The jury agrees with your argument.")
            player.delay(REACTION_TICKS)
            player.clearCamera()
        }

        /**
         * The jury is put off by the argument about the evidence or witness in front of them.
         */
        suspend fun juryDisagrees(player: Player) {
            val topic = player["court_topic", 0]
            if (player[decided(topic), false] && player["court_topics_agreed", 0] and (1 shl topic) != 0) {
                return
            }
            if (!player[decided(topic), false]) {
                player[decided(topic)] = true
                player.inc("court_jury_disagreed")
            }
            val lines = listOf(
                "This ${if (CourtCases.prosecuting(player)) "Prosecution" else "Defence"} lawyer isn't very skilled.",
                if (CourtCases.prosecuting(player)) "Hmm, I think I'll vote not guilty." else "*Whispers* Sounds guilty to me.", // Prosecuting line isn't recorded
                if (CourtCases.prosecuting(player)) "*Whispers* Sounds innocent to me." else "Hmm, I think I'll vote guilty.",
            )
            react(player, "shake", lines.random(random))
            player.message("The jury disagrees with your argument.")
            player.delay(REACTION_TICKS)
            player.clearCamera()
        }

        /**
         * The argument makes no difference to the jury.
         */
        suspend fun juryUnsure(player: Player) {
            react(player, "shake", bored.random(random))
            player.message("The jury doesn't know what to think about your argument.")
            player.delay(REACTION_TICKS)
            player.clearCamera()
        }

        /**
         * The jury's reaction to the other side's argument, which doesn't count for or against the player.
         */
        suspend fun juryNods(player: Player) {
            react(player, "nod", agreeing.random(random))
            player.message("The jury agrees with the argument.")
            player.delay(REACTION_TICKS)
            player.clearCamera()
        }

        /**
         * Calls the witness at [index] (from 1) of the case's `court_stand_<case>` npc to the stand, 0 to clear it.
         */
        fun stand(player: Player, index: Int) {
            player["court_stand"] = index
        }

        /**
         * Ends the trial in the player's favour without a summary.
         */
        fun win(player: Player) {
            celebrate(player)
            player["court_reward"] = player["court_case", 0]
            player["court_stand"] = 0
            player.message("Collect your reward from the court clerk when you leave the courtroom.")
        }

        /**
         * Continues the summary once a juror has been picked on the jury interface.
         */
        suspend fun summarise(player: Player) {
            val case = player["court_case", 0]
            val trial = cases[case] ?: return
            if (!player["court_in_trial", false] || player["court_reward", 0] != 0) {
                return
            }
            if (player["court_verdict_given", false]) {
                leave(player)
                return
            }
            val side = if (CourtCases.prosecuting(player)) "prosecute" else "defend"
            if (!trial.actedSummary) {
                player["court_juror_persuaded"] = Tables.intListOrNull("court_cases.$case.$side").orEmpty().contains(player["court_juror", 0])
            }
            val verdict = verdict(player, trial)
            // Settled before it's announced, so walking away from the judge doesn't allow another summary.
            if (verdict == Verdict.Won) {
                player["court_reward"] = case
            } else {
                player["court_verdict_given"] = true
            }
            player["court_stand"] = 0
            with(trial) {
                player.summary(verdict)
            }
            if (CourtCases.prosecuting(player)) {
                with(trial) {
                    player.opposition()
                }
            }
            pronounce(player, case, trial, verdict)
        }

        fun leave(player: Player) {
            player["court_in_trial"] = false
            player["court_verdict_given"] = false
            player["court_stand"] = 0
            player.clear("no_movement_message")
            player.clear("no_movement_tiles")
            player.clearCamera()
            player.clearInstance()
            player.tele(courthouse)
        }

        private fun decided(topic: Int) = if (topic <= EVIDENCE_TOPICS) "court_evidence_$topic" else "court_witness_${topic - EVIDENCE_TOPICS}"

        /**
         * "When you win a case, balloons drop from the ceiling." (https://runescape.wiki/w/Court_Cases?oldid=5098513), there
         * from the day of release (youtu.be/OGLuuNsiPzQ at 587 s). How many and where they land is a guess.
         */
        private fun celebrate(player: Player) {
            if (player["court_balloons", false]) {
                return
            }
            player["court_balloons"] = true
            val offset = player.instanceOffset()
            val floor = (1813..1825).flatMap { x -> (4239..4246).map { y -> Tile(x, y).add(offset) } }
            // None land beside the desk: only one on the player's own tiles is within reach
            val desk: List<Int> = player["no_movement_tiles"] ?: listOf(player.tile.id)
            val reach = desk.map { Tile(it) }
            val beside = { tile: Tile -> tile.id !in desk && reach.any { it.distanceTo(tile) <= 1 } }
            for (tile in floor.filter { free(it) && !beside(it) }.shuffled(random).take(BALLOONS)) {
                GameObjects.add("party_balloon_${balloons.random(random)}", tile, ticks = BALLOON_TICKS, collision = false)
            }
        }

        private fun free(tile: Tile) = GameObjects.getLayer(tile, ObjectLayer.GROUND) == null && !Collisions.check(tile, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

        private fun reset(player: Player) {
            for (i in 1..EVIDENCE_TOPICS) {
                player["court_evidence_$i"] = false
                player["court_witness_$i"] = false
            }
            for (variable in listOf("court_jury_agreed", "court_jury_disagreed", "court_juror", "court_stand", "court_topic", "court_topics_agreed", "court_asked")) {
                player[variable] = 0
            }
            player["court_juror_persuaded"] = false
            player["court_told_evidence"] = false
            player["court_told_summary"] = false
            player["court_verdict_given"] = false
            player["court_balloons"] = false
        }

        private fun react(player: Player, anim: String, line: String) {
            val offset = player.instanceOffset()
            player.moveCamera(juryCamera.add(offset), JURY_CAMERA_HEIGHT)
            player.turnCamera(juryCentre.add(offset), JURY_HEIGHT)
            for ((index, tile) in jury.withIndex()) {
                GameObjects.findOrNull(tile.add(offset), "court_jury_${index + 1}")?.anim("court_jury_${index + 1}_$anim")
            }
            NPCs.at(juryVoice.add(offset)).firstOrNull { it.id == "court_jury" }?.say(line)
        }

        private suspend fun commence(player: Player, case: Int) {
            player.npc<Neutral>("court_judge", "The court is now in session.")
            val offset = player.instanceOffset()
            GameObjects.findOrNull(Tile(1819, 4246).add(offset), "court_judge_bench")?.anim("court_judge_gavel")
            when (case) {
                BARBARIANS -> player.npc<Neutral>("court_judge", "This trial is to determine if the barbarians must compensate the wizards for the destruction of the Mage Training Arena. It is a matter of historical fact that the Training Arena was destroyed by barbarians, but the Jury must decide if the current generation must pay for the transgression of their ancestors.")
                HAM -> player.npc<Neutral>("court_judge", "This trial is a dispute between H.A.M. vs. Dorgeshuun, on allegations of Theft vs allegations of Abuse.")
                else -> player.npc<Neutral>("court_judge", "This trial is to determine the guilt or innocence of ${Tables.string("court_cases.$case.defendant")} for ${Tables.string("court_cases.$case.crime")}.")
            }
            player.npc<Quiz>("court_judge", "Is the Prosecution ready?")
            if (CourtCases.prosecuting(player)) {
                player.player<Neutral>("The Prosecution is ready, Your Honour.")
                player.npc<Quiz>("court_judge", "Is the Defence ready?")
                player.npc<Neutral>("court_defender", "The Defence is ready, Your Honour.")
            } else {
                player.npc<Neutral>("court_prosecutor", "The Prosecution is ready, Your Honour.")
                player.npc<Quiz>("court_judge", "Is the Defence ready?")
                player.player<Neutral>("The Defence is ready, Your Honour.")
            }
            player.npc<Neutral>("court_judge", "Very well, the Prosecution may present its case.")
        }

        private suspend fun explain(player: Player) {
            player.npc<Neutral>("court_judge", "Hmm, before we begin: ${player.name}, I haven't seen you in my court for quite some time. I think, for this first case, I'll step you through the process, but I swear upon my wig I will not influence the outcome.")
            player.player<Neutral>("Thank you, Your Honour.")
            player.npc<Neutral>("court_judge", "Well, let me begin by explaining the flow of a court case.")
            player.npc<Neutral>("court_judge", "The Prosecution - your opponent at the other desk there - always states their case first. Once their case is stated, it's your turn.")
            player.npc<Neutral>("court_judge", "You should begin by presenting the physical evidence you have read about in the case reports. Once you have presented all the relevant physical evidence, convincing the Jury with your arguments, you should move on to calling witnesses.")
            player.player<Quiz>("How do I present physical evidence or call a witness?")
            player.npc<Neutral>("court_judge", "That is what I'm here for! Simply speak to me and I will list the physical evidence or witnesses you can call upon. Choose carefully, though: you only want to present evidence to the Jury that helps your case.")
            player.npc<Neutral>("court_judge", "The Jury will then decide on a verdict. As the Defence, you want the accused to receive a 'not-guilty' verdict.")
            player.npc<Neutral>("court_judge", "If you ever need a reminder of what to do, just speak to me.")
            player.player<Neutral>("Thank you, Your Honour.")
            player.npc<Neutral>("court_judge", "Now, let's get started. The Prosecution may begin.")
        }

        /**
         * The evidence menu; [opening] when the judge moves straight on to it after the Prosecution's opening statement.
         */
        private suspend fun evidence(player: Player, announce: Boolean = true, opening: Boolean = false) {
            val case = player["court_case", 0]
            val trial = cases[case] ?: return
            if (announce && !opening) {
                player.player<Neutral>("Your Honour, I'd like to present evidence.")
            }
            if (trial.evidence(player).isEmpty()) {
                when {
                    opening -> witnesses(player)
                    case == MIME || case == BARBARIANS -> player.npc<Neutral>("court_judge", "There is no evidence to present for this case. You had best stick to calling witnesses.")
                    else -> {
                        player.statement("You have no physical evidence to present.")
                        player.player<Sad>("Hmm, maybe I should have spent more time researching the case.")
                    }
                }
                return
            }
            while (player["court_in_trial", false] && player["court_reward", 0] == 0) {
                val options = trial.evidence(player)
                val picked = pick(player, "What evidence do you want to present?", options + if (case == GRAVEDIGGER) "None. I'd like to summarise my case." else "None. I want to move on to witnesses.")
                if (picked == -1) {
                    return
                }
                if (picked > options.size) {
                    if (case == GRAVEDIGGER) {
                        player.player<Neutral>("Your Honour, I am ready to summarise my case.")
                        appeal(player)
                        return
                    }
                    if (!allEvidence(player, trial)) {
                        player.npc<Neutral>("court_judge", "You should really present your physical evidence before calling witnesses.")
                    }
                    witnesses(player)
                    return
                }
                player["court_topic"] = picked
                with(trial) {
                    player.present(picked)
                }
                if (finished(player, trial)) {
                    return
                }
                if (allEvidence(player, trial) && !player["court_told_evidence", false]) {
                    player["court_told_evidence"] = true
                    player.npc<Neutral>("court_judge", "You've presented all your evidence, time to move on to witnesses.")
                    player.player<Neutral>("I have presented all of my physical evidence, Your Honour. I'd like to call a witness.")
                    witnesses(player)
                    return
                }
            }
        }

        private suspend fun witnesses(player: Player) {
            val case = player["court_case", 0]
            val trial = cases[case] ?: return
            // The first case words its menu differently to the rest.
            val first = case == MUGGER
            val back = when (case) {
                MUGGER -> "I would like to return to the physical evidence."
                BARBARIANS -> null
                EVIL_TWIN, RICK_TURPENTINE, MISS_SCHISM, ERNEST, HAM -> "No one at this time. I would like to return to evidence."
                else -> "No one at this time. I would like to present physical evidence."
            }
            while (player["court_in_trial", false] && player["court_reward", 0] == 0) {
                val options = trial.witnesses(player)
                if (options.isEmpty()) {
                    if (case == GRAVEDIGGER) {
                        player.npc<Neutral>("court_judge", "There aren't any witnesses to this crime. You'll have to use physical evidence.")
                    } else {
                        player.npc<Neutral>("court_judge", "You haven't interviewed anyone, so you have no witness to call.")
                    }
                    return
                }
                val menu = options + listOfNotNull(back) + if (first) "I would like to finish and summarise my case." else "No one at this time. I would like to finish and summarise my case."
                val picked = pick(player, if (first) "Select an option" else "Choose your witness:", menu)
                when {
                    picked == -1 -> return
                    back != null && picked == options.size + 1 -> {
                        if (!first) {
                            player.player<Neutral>("No one at this time, Your Honour. I would like to present physical evidence.")
                            evidence(player, announce = false)
                            return
                        }
                        player.player<Neutral>("I would like to return to the physical evidence.")
                        if (allEvidence(player, trial) || trial.evidence(player).isEmpty()) {
                            player.npc<Neutral>("court_judge", "You've presented all your evidence, it is now time to move on to witnesses.")
                            continue
                        }
                        evidence(player)
                        return
                    }
                    picked == menu.size -> {
                        player.player<Neutral>(if (first) "I would like to finish and summarise my case to the Jury." else "No one at this time, Your Honour. I would like to finish my presentation by summarising my case to the Jury.")
                        if (player["court_jury_agreed", 0] + player["court_jury_disagreed", 0] == 0) {
                            player.npc<Neutral>("court_judge", "You need to finish presenting your case to the Jury before you summarise your case.")
                            continue
                        }
                        appeal(player)
                        return
                    }
                }
                player["court_topic"] = EVIDENCE_TOPICS + picked
                stand(player, picked)
                with(trial) {
                    player.examine(picked)
                }
                if (finished(player, trial)) {
                    return
                }
            }
        }

        /**
         * Once every piece of evidence and witness has swayed the jury one way or the other the judge moves on to the summary.
         */
        private suspend fun finished(player: Player, trial: CourtCase): Boolean {
            if (player["court_reward", 0] != 0 || !player["court_in_trial", false]) {
                return true
            }
            if (player["court_told_summary", false] || !allEvidence(player, trial) || !allWitnesses(player, trial)) {
                return false
            }
            player["court_told_summary"] = true
            val case = player["court_case", 0]
            if (case == GRAVEDIGGER) {
                player.player<Neutral>("I have presented all of my physical evidence, Your Honour. There were no witnesses in this case, so I'd like to summarise my case now.")
            } else {
                player.npc<Neutral>("court_judge", "I think that ${if (case == MUGGER) "will be" else "is"} enough. It's time for you to summarise your case to the Jury.")
            }
            // Only the first case explains the Jury.
            if (case == MUGGER) {
                player.npc<Neutral>("court_judge", "Now, you are ready to summarise your case to the Jury. You'll be offered a chance to aim the speech at one specific member of that Jury. Take a good look and appeal to one who will be sympathetic to your case, as they will, in turn, persuade their fellow members during the recess.")
                player.player<Quiz>("How do I know who to appeal to?")
                player.npc<Neutral>("court_judge", "I would recommend analysing their appearance and looking at the case from their point of view. I've also heard rumours of jewellery that offers extra insight.")
                if (!CourtCases.prosecuting(player)) {
                    player.npc<Quiz>("court_judge", "Which member is more likely to sympathise with your client, Mugger (level: 6)?")
                }
            }
            appeal(player)
            return true
        }

        private suspend fun appeal(player: Player) {
            val trial = cases[player["court_case", 0]] ?: return
            if (trial.actedSummary) {
                with(trial) {
                    player["court_juror_persuaded"] = player.act()
                }
                summarise(player)
                return
            }
            player.statement("Which member of the Jury would you like to try to appeal to?")
            player.open("court_jury")
        }

        private fun allEvidence(player: Player, trial: CourtCase) = (1..trial.evidence(player).size).all { player["court_evidence_$it", false] }

        private fun allWitnesses(player: Player, trial: CourtCase) = (1..trial.witnesses(player).size).all { player["court_witness_$it", false] }

        private fun verdict(player: Player, trial: CourtCase): Verdict {
            val agreed = player["court_jury_agreed", 0]
            val disagreed = player["court_jury_disagreed", 0]
            val topics = trial.evidence(player).size + trial.witnesses(player).size
            return when {
                disagreed > agreed -> Verdict.Lost
                player["court_juror_persuaded", false] && agreed > disagreed && agreed * 2 >= topics - 1 -> Verdict.Won
                else -> Verdict.Undecided
            }
        }

        private suspend fun pronounce(player: Player, case: Int, trial: CourtCase, verdict: Verdict) {
            val prosecuting = CourtCases.prosecuting(player)
            val title = "${if (player.male) "Mr" else "Miss"} ${player.name}"
            player.npc<Neutral>("court_judge", "Would the Jury please pronounce their verdict?")
            // The cache's name for this animation: the fourth group of jurors reads the result out.
            // The verdict is read over a view of the jury (youtu.be/LGsAIsAzJ2g at 358 s, 15 September 2011)
            player.moveCamera(juryCamera.add(player.instanceOffset()), JURY_CAMERA_HEIGHT)
            player.turnCamera(juryCentre.add(player.instanceOffset()), JURY_HEIGHT)
            GameObjects.findOrNull(jury.last().add(player.instanceOffset()), "court_jury_4")?.anim("court_jury_4_verdict")
            when (verdict) {
                Verdict.Won -> {
                    val result = if (prosecuting) "GUILTY" else "NOT GUILTY"
                    player.statement(result)
                    player.clearCamera()
                    player.message("Verdict: $result")
                    celebrate(player)
                    when {
                        prosecuting -> player.npc<Neutral>("court_judge", "You are hereby declared guilty by a Jury of your peers. You will be sentenced in due course.")
                        case == HAM -> player.npc<Neutral>("court_judge", "The verdict of this court is that the cave goblin Gamdin knowingly entered a dangerous area and stole from the H.A.M. group. Gamdin will be made to compensate the H.A.M. group in due course.")
                        case == BARBARIANS -> player.npc<Neutral>("court_judge", "The verdict of this court is that barbarians are not obliged to compensate the wizards for the actions of their ancestors.")
                        else -> player.npc<Neutral>("court_judge", "Very well. You are hereby declared 'not guilty' by a Jury of your peers. You are free to go.")
                    }
                    player.player<Happy>("Hurray!")
                    with(trial) {
                        player.aftermath(verdict)
                    }
                    win(player)
                    return
                }
                Verdict.Lost -> {
                    val result = if (prosecuting) "NOT GUILTY" else "GUILTY"
                    player.statement(result)
                    player.clearCamera()
                    player.message("Verdict: $result")
                    if (prosecuting) {
                        player.npc<Sad>("court_judge", "Perhaps you should have researched your case more thoroughly, $title. You must present clear arguments for or against the defendant.")
                    } else {
                        player.npc<Sad>("court_judge", "Perhaps you should have signed up as Prosecution instead of Defence, $title. The idea is to disprove what the Prosecution presents, not confirm it.")
                    }
                }
                Verdict.Undecided -> {
                    player.statement("UNDECIDED")
                    player.clearCamera()
                    player.message("Verdict: UNDECIDED")
                    player.npc<Sad>("court_judge", "Perhaps you should have researched your case more thoroughly, $title. You must present clear arguments for or against the Defendant.")
                }
            }
            player.player<Sad>("I guess I'll have to make an appeal and try again.")
            with(trial) {
                player.aftermath(verdict)
            }
            // https://runescape.wiki/w/Court_Cases?oldid=3823739 "You will then be teleported upstairs to the clerk's room."
            player.open("fade_out")
            player.delay(2)
            leave(player)
            player.open("fade_in")
        }

        /**
         * A choice of any length: more than five options are split over pages. Returns the option picked from 1, or -1.
         */
        private suspend fun pick(player: Player, title: String, options: List<String>): Int {
            if (options.size <= MENU_SIZE) {
                return player.choice(options, title)
            }
            var page = 0
            val pages = options.chunked(MENU_SIZE - 1)
            while (true) {
                val picked = player.choice(pages[page] + "More...", title)
                if (picked == -1) {
                    return -1
                }
                if (picked <= pages[page].size) {
                    return page * (MENU_SIZE - 1) + picked
                }
                page = (page + 1) % pages.size
            }
        }

        private const val MUGGER = 1
        private const val EVIL_TWIN = 4
        private const val RICK_TURPENTINE = 5
        private const val MIME = 6
        private const val GRAVEDIGGER = 8
        private const val MISS_SCHISM = 12
        private const val ERNEST = 14
        private const val HAM = 15
        private const val BARBARIANS = 16
    }
}
