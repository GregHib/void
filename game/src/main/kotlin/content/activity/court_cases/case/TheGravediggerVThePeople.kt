package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue

/**
 * The Gravedigger v. The People.
 * https://runescape.wiki/w/Transcript:The_Gravedigger_v._The_People
 */
class TheGravediggerVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "leo_gravedigger") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Neutral>("leo_gravedigger", "I didn't do it! And I'm not taking the stand. I haven't got anything more to say about it.")
        }

        objectOperate("Read", "gravedigger_gravestone_*") {
            if (!CourtCases.onCase(this, CASE) || get<String>("random_event") == "gravedigger") {
                return@objectOperate
            }
            player<Neutral>("It's hard to read; the gravestone is quite old. I would be better off using a magnifying glass.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "gravedigger_gravestone_*") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            set("court_found_1", true)
            statement("You look closely at the gravestone and observe a strange marking.")
            player<Neutral>("There's a fingerprint on this gravestone!")
            fingerprintMatch("gravestone")
        }

        objectOperate("Investigate", "court_scene_grave_*") {
            if (!CourtCases.onCase(this, CASE)) {
                return@objectOperate
            }
            player<Neutral>("It's hard to read; the coffin is quite old. I would be better off using the magnifying glass.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_grave_*") { (grave) ->
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            investigateCoffin(grave.id)
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_mausoleum") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            set("court_found_2", true)
            player<Neutral>("The lock has rusted tight. I don't think anyone has been inside for a long time. Wait, there's a fingerprint!")
            fingerprintMatch("mausoleum")
        }

        // youtu.be/yxNMGwQWj9E at 110 s (30 December 2010)
        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_dirt") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            player<Neutral>("This dirt matches both the dirt on the muddy boots and the shovel.")
        }

        variableSet("court_scene_result") { _, _, to ->
            if (!CourtCases.onCase(this, CASE)) {
                return@variableSet
            }
            if (to == 1) {
                message("You have discovered a matching fingerprint.")
            } else if (to == 2) {
                queue("court_gravestone_print") {
                    player<Neutral>("That makes no sense! This fingerprint doesn't match any of the suspects' fingerprints.")
                }
            }
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "dead_tree_19") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            player<Neutral>("I just see some bark. There's nothing interesting here.")
        }
    }

    override fun evidence(player: Player): List<String> {
        val evidence = mutableListOf("Muddy boots.", "Coffin.")
        if (player["court_found_1", false] || player["court_found_2", false]) {
            evidence.add(0, "Fingerprint.")
        }
        return evidence
    }

    override fun witnesses(player: Player) = emptyList<String>()

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present evidence that decisively proves this alleged graverobber stole from graves, causing havoc and distress to the families of the dead.")
    }

    override suspend fun Player.present(index: Int) {
        when (evidence(this).getOrNull(index - 1)) {
            "Fingerprint." -> fingerprint()
            "Muddy boots." -> muddyBoots()
            "Coffin." -> coffin()
        }
    }

    override suspend fun Player.examine(index: Int) {
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Won) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant dug up and rearranged the graves with the intention of stealing from them. The coffins of our relatives are not there to be plundered and misplaced by graverobbers.")
                player<Neutral>("Only a particular brand of criminal would disturb the graves of loved ones and steal from them. That brand of criminal is one that, I think you'll all agree, we should put in jail for a very long time.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have conclusively proved that this gravedigger is also a graverobber and a graveloser. Uh, he's a digga-robba-loser. This time, strangers' graves were disturbed. Who knows, they may have deserved it. Um, but it's more likely that they were nice people who deserved a nice, undisturbed coffin.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. My client is getting old and forgetful, and the Prosecution has neglected to explain the strange fingerprint on the disturbed grave. We don't need to prosecute him for a simple mistake he was attempting to correct before being rudely interrupted.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have proved that this graverobber - uh, gravedigger - didn't know what he was doing, thanks to him being old and mad - uh - senile. Just because the Prosecution found a fingerprint, disturbed graves and some mud doesn't mean my client did it!")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present evidence that decisively proves this alleged graverobber stole from graves, causing havoc and distress to the families of the dead. First, through careful examination, we have discovered that the mud found on Leo's boots matches the mud found at the disturbed graves.")
        statement("The Prosecution presents the mud and boots as evidence.")
        npc<Neutral>("court_prosecutor", "Second, I present the mixed-up graves. Anonymous reports were confirmed when we examined the coffins and found that they differed from their gravestones. Since adventurers were asked to match the coffins to their gravestones, someone else must have mixed them up in the first place. Who would have access to the graves other than Leo himself?")
        statement("Prosecution presents the coffins as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, the fingerprint found on the mausoleum is clearly the suspect's. Members of the Jury, this man is guilty.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, the evidence conclusively proves that the Defendant disturbed and confused the graves of those resting peacefully. All we ask is that a grave is dug and the coffin is placed inside it; only someone with malicious intentions could get such a simple task so wrong.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present evidence that decisively proves this alleged graverobber is nothing more than an innocent caretaker, trying to put things right that others made wrong. The Prosecution has kindly pointed out that the mausoleum has my client's fingerprints on it. What they fail to point out is the other fingerprint on the scene: a stranger's!")
        npc<Neutral>("court_defender", "My client's fingerprint is to be expected, as the mausoleum doubles as his office; however, a stranger's fingerprint on a tampered grave indicates that the crime was perpetrated by someone else. I must address the muddy boots that were brought to our attention. Looking around, how many of us have muddy boots in this courtroom? Almost all of us.")
        npc<Neutral>("court_defender", "We live in a muddy world, and my client is a gravedigger: his job will always make him muddy. We have also heard nothing about how a comparison was made between the two mud types. Ladies and Gentlemen, the Prosecution has failed to mention that, although the coffins were found mixed up, they were not found robbed. All of their contents remained intact.")
        npc<Neutral>("court_defender", "From this, we can imagine a different scenario: one where my client is getting on in years and, when placing the coffins, got them mixed up - not maliciously, and certainly not with the intent to rob them. On realising his mistake, he enlisted the help of passing adventurers. It's not a crime to grow old and become a little senile! My client is a victim of circumstance. He had no wish to cause distress to anyone.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have proven that the Prosecution's evidence is nothing but circumstantial. A stranger may have tampered with the graves, or my client's age led him to make a mistake. These theories are as probable as the Prosecution's, and there is a great deal more evidence backing them up.")
    }

    private fun Player.fingerprintMatch(row: String) {
        // Cleared so the result of matching the same print twice is still heard.
        clear("court_scene_result")
        set("court_scene_print", row)
        open("court_fingerprints")
    }

    private suspend fun Player.investigateCoffin(grave: String) {
        // Which grave holds which coffin is a guess: the same order as the random event's gravestones.
        val profession = when (grave) {
            "court_scene_grave_1" -> "woodcutting"
            "court_scene_grave_2" -> "cooking"
            "court_scene_grave_3" -> "mining"
            "court_scene_grave_4" -> "farming"
            else -> "pottery"
        }
        statement("You peek into the coffin and observe the tools of the $profession profession.")
        player<Neutral>("The mud around this grave has been recently disturbed, but nothing seems to be missing from the coffin. It's full of things I'd expect in a coffin.")
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Perhaps he didn't rob the graves, but he certainly wasn't up to any good.")
        } else {
            player<Neutral>("It's not really 'graverobbing' if nothing has been stolen.")
        }
    }

    private suspend fun Player.fingerprint() {
        val gravestone = get("court_found_1", false)
        val mausoleum = get("court_found_2", false)
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found at the scene of the crime.")
            if (!mausoleum) {
                player<Neutral>("Uh, there was a fingerprint found at the scene, but it didn't match Leo's fingerprint, or any other fingerprint in our files. I, uh, guess that's not very conclusive.")
                CourtTrial.juryDisagrees(this)
                return
            }
            player<Neutral>("You can clearly see that this fingerprint is none other than the Defendant's! This clearly puts him at the scene of the crime. The defence may try and confuse you by mentioning a second fingerprint at the scene, but this fingerprint could have belonged to anyone. Probably loved ones visiting the graves of their relatives.")
            CourtTrial.juryAgrees(this)
            return
        }
        if (gravestone) {
            player<Neutral>("The prosecution has once again pointed out the obvious. Of course my client's fingerprints were on the mausoleum: he works there! What the Prosecution has neglected to mention is that another fingerprint was found at the scene, and the court was unable to identify it! Ladies and Gentlemen, a stranger was present at the graveyard, and they touched at least one of the graves.")
        } else {
            player<Neutral>("I saw the fingerprint myself, but that doesn't prove my client was involved in the crime. He works at the graveyard, so we should expect to find his fingerprints to be there.")
        }
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.muddyBoots() {
        player<Neutral>("Ladies and Gentlemen, if I could draw your attention to the Prosecution Evidence #2: Muddy boots.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the muddy boots and shovel as evidence.")
            choice {
                option("The mud on the boots matches the mud on the shovel.") {
                    player<Neutral>("The mud on the accused's boots matches the mud on the shovel. He was likely wearing these boots when he used the shovel.")
                    CourtTrial.juryUnsure(this)
                }
                option("Boy are those boots muddy!") {
                    player<Neutral>("Boy are those boots muddy! I mean, they're just caked with it. Was he raised in a barn? Didn't his mama teach him to wipe his feet?")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        choice {
            option("The mud on the boots matches the mud on the shovel.") {
                player<Neutral>("The mud on the Defendant's boots matches the mud on the shovel. He was probably wearing them when he used the shovel.")
                CourtTrial.juryUnsure(this)
            }
            option("There is mud on his boots. So what?") {
                player<Neutral>("There is mud on the Defendant's boots, and why shouldn't there be? You can bet that the mud matches mud from all over the world! Mud on my client's shoes does not prove his guilt.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.coffin() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A coffin.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the coffin as evidence.")
            choice {
                option("The coffin is not empty.") {
                    player<Neutral>("This coffin probably wasn't robbed. That doesn't mean that Leo wasn't up to something, though.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The coffin was in the wrong grave.") {
                    player<Neutral>("The coffin was found disturbed and in the wrong grave. Clearly, someone intended some kind of mischief, and who else could that be but Leo?")
                    CourtTrial.juryAgrees(this)
                }
                option("It's a rather nice coffin. I think it's maple.") {
                    mapleCoffin()
                }
            }
            return
        }
        choice {
            option("The coffin is not empty.") {
                player<Neutral>("This coffin is far from empty, so it can't have been robbed! You cannot convict my client of a crime when that crime clearly never happened. Still, I can offer an alternative theory: my client, getting mixed up with age, buried the wrong coffins in the wrong graves. Forgetfulness is far from a crime!")
                CourtTrial.juryAgrees(this)
            }
            option("The coffin was not in the right grave.") {
                player<Neutral>("This coffin was found disturbed and in the wrong grave. It must have been an honest mistake, though. No harm meant?")
                CourtTrial.juryDisagrees(this)
            }
            option("It's a rather nice coffin. I think it's maple.") {
                mapleCoffin()
            }
        }
    }

    private suspend fun Player.mapleCoffin() {
        player<Neutral>("It's a rather nice coffin, is it not? I think it's made from maple. I would have gone for mahogany: it's got a nice luxurious, smooth quality.")
        CourtTrial.juryUnsure(this)
    }

    companion object {
        private const val CASE = 8
    }
}
