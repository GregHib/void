package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class CommanderMontai : Script {

    init {
        npcOperate("Talk-to", "commander_montai_battlefield") {
            when (quest("tree_gnome_village")) {
                "unstarted" -> {
                    player<Neutral>("Hello.")
                    npc<Angry>("I can't talk now. Can't you see we're trying to win a battle here? If we can't hold back Khazard's men we're all doomed.")
                }
                "started" -> if (get("tree_gnome_village_montai_met", false)) wood() else introduction()
                "logs_delivered", "coordinates_obtained" -> if (get("tree_gnome_village_briefed", false)) reminder() else briefing()
                "stronghold_open" -> {
                    player<Happy>("I've breached the stronghold.")
                    npc<Happy>("I saw, that was a beautiful sight. The Khazard troops didn't know what hit them.")
                    npc<Neutral>("Now is the time to retrieve the orb. It's all in your hands. I'll be praying for you.")
                }
                "orb_recovered" -> {
                    player<Happy>("I have the orb of protection.")
                    npc<Happy>("Incredible, for a human you really are something.")
                    player<Confused>("Thanks... I think!")
                    npc<Neutral>("I'll stay here with my troops and try and hold Khazard's men back. You return the orb to the gnome village. Go as quick as you can, the village is still unprotected.")
                }
                else -> {
                    player<Quiz>("Hello Montai, how are you?")
                    npc<Bored>("I'm ok, this battle is going to take longer to win than I expected. The Khazard troops won't give up even without the orb.")
                    player<Happy>("Hang in there.")
                }
            }
        }

        itemOnNPCOperate("logs", "commander_montai_battlefield") {
            if (quest("tree_gnome_village") != "started" || !get("tree_gnome_village_montai_met", false)) {
                return@itemOnNPCOperate
            }
            if (!deliverLogs()) {
                message("You need six normal logs to repair the defences.") // TODO proper message
                return@itemOnNPCOperate
            }
            message("You give Commander Montai six logs.") // TODO proper message
        }
    }

    private fun Player.deliverLogs(): Boolean {
        if (!inventory.remove("logs", 6)) {
            return false
        }
        set("tree_gnome_village", "logs_delivered")
        refreshQuestJournal()
        return true
    }

    private suspend fun Player.introduction() {
        player<Neutral>("Hello.")
        npc<Neutral>("Hello traveller, are you here to help or just to watch?")
        player<Neutral>("I've been sent by King Bolren to retrieve the orb of protection.")
        npc<Happy>("Excellent we need all the help we can get.")
        npc<Neutral>("I'm Commander Montai. The orb is in the Khazard stronghold to the north, but until we weaken their defences we can't get close.")
        player<Quiz>("What can I do?")
        npc<Neutral>("Firstly we need to strengthen our own defences. We desperately need wood to make more battlements, once the battlements are gone it's all over. Six loads of normal logs should do it.")
        choice {
            option<Neutral>("Ok, I'll gather some wood.") {
                set("tree_gnome_village_montai_met", true)
                refreshQuestJournal()
                npc<Neutral>("Please be as quick as you can, I don't know how much longer we can hold out.")
            }
            option<Sad>("Sorry, I no longer want to be involved.") {
                npc<Sad>("That's a shame, we could have done with your help.")
            }
        }
    }

    private suspend fun Player.wood() {
        player<Neutral>("Hello.")
        if (!inventory.contains("logs", 6)) {
            npc<Neutral>("Hello again, we're still desperate for wood soldier. We need six loads of normal logs.")
            player<Neutral>("I'll see what I can do.")
            npc<Neutral>("Thank you.")
            return
        }
        npc<Neutral>("Hello again, we're still desperate for wood soldier.")
        player<Happy>("I have some here.<br><red>(You give six loads of logs to the commander.)</col>")
        if (deliverLogs()) {
            npc<Happy>("That's excellent, now we can make more defensive battlements. Give me a moment to organise the troops and then come speak to me. I'll inform you of our next phase of attack.")
        }
    }

    private suspend fun Player.briefing() {
        player<Neutral>("How are you doing Montai?")
        npc<Bored>("We're hanging in there soldier. For the next phase of our attack we need to breach their stronghold.")
        npc<Bored>("The ballista can break through the stronghold wall, and then we can advance and seize back the orb.")
        player<Quiz>("So what's the problem?")
        npc<Bored>("From this distance we can't get an accurate enough shot. We need the correct coordinates of the stronghold for a direct hit. I've sent out three tracker gnomes to gather them.")
        player<Quiz>("Have they returned?")
        npc<Sad>("I'm afraid not, and we're running out of time. I need you to go into the heart of the battlefield, find the trackers, and bring back the coordinates.")
        npc<Quiz>("Do you think you can do it?")
        choice {
            option<Sad>("No, I've had enough of your battle.") {
                npc<Sad>("I understand, this isn't your fight.")
            }
            option<Neutral>("I'll try my best.") {
                set("tree_gnome_village_briefed", true)
                refreshQuestJournal()
                npc<Happy>("Thank you, you're braver than most.")
                npc<Bored>("I don't know how long I will be able to hold out. Once you have the coordinates come back and fire the ballista right into those monsters.")
                npc<Bored>("If you can retrieve the orb and bring safety back to my people, none of the blood spilled on this field will be in vain.")
            }
        }
    }

    private suspend fun Player.reminder() {
        player<Neutral>("Hello.")
        npc<Bored>("Hello warrior. We need the coordinates for a direct hit from the ballista. Once you have a direct hit you will be able to enter the stronghold and retrieve the orb.")
    }
}
