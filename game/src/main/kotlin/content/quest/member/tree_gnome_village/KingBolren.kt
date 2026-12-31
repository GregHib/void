package content.quest.member.tree_gnome_village

import content.activity.treasure_trails.ClueScroll
import content.entity.player.AdventurersLogs
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.startQuest
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.questComplete
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

class KingBolren : Script {

    init {
        npcOperate("Talk-to", "king_bolren") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            when (quest("tree_gnome_village")) {
                "unstarted" -> introduction()
                "started", "logs_delivered", "coordinates_obtained", "stronghold_open" -> waiting()
                "orb_recovered" -> returnOrb()
                "hunt_warlord" -> {
                    player<Neutral>("Hello Bolren.")
                    npc<Sad>("The orbs are gone, taken north of the battlefield by a Khazard warlord. We're all doomed.")
                }
                "warlord_defeated" -> missingOrbs()
                "orbs_recovered" -> returnOrbs(target)
                "completed" -> completed()
            }
        }
    }

    private suspend fun Player.introduction() {
        player<Neutral>("Hello.")
        npc<Happy>("Well hello stranger. My name's Bolren, I'm the king of the tree gnomes.")
        npc<Shock>("I'm surprised you made it in, maybe I made the maze too easy.")
        player<Neutral>("Maybe.")
        npc<Sad>("I'm afraid I have more serious concerns at the moment. Very serious.")
        choice {
            option<Bored>("I'll leave you to it then.") {
                npc<Neutral>("Ok, take care.")
            }
            option<Quiz>("Can I help at all?") {
                npc<Happy>("I'm glad you asked.")
                npc<Sad>("The truth is my people are in grave danger. We have always been protected by the Spirit Tree. No creature of dark can harm us while its three orbs are in place.")
                npc<Sad>("We are not a violent race, but we fight when we must. Many gnomes have fallen battling the dark forces of Khazard to the North.")
                npc<Sad>("We became desperate, so we took one orb of protection to the battlefield. It was a foolish move.")
                npc<Sad>("Khazard troops seized the orb. Now we are completely defenceless.")
                player<Quiz>("How can I help?")
                npc<Neutral>("You would be a huge benefit on the battlefield. If you would go there and try to retrieve the orb, my people and I will be forever grateful.")
                offerQuest()
            }
        }
    }

    private suspend fun Player.offerQuest() {
        if (!startQuest("tree_gnome_village")) {
            player<Neutral>("I'm sorry but I won't be involved.")
            npc<Neutral>("Ok then, travel safe.")
            return
        }
        set("tree_gnome_village", "started")
        set("tree_gnome_village_coordinate", (1..4).random())
        refreshQuestJournal()
        player<Neutral>("I would be glad to help.")
        npc<Neutral>("Thank you. The battlefield is to the north of the maze. Commander Montai will inform you of their current situation.")
        npc<Neutral>("That is if he's still alive.")
        npc<Neutral>("My assistant shall guide you out. Good luck friend, try your best to return the orb.")
        tele(Tile(2504, 3191))
        npc<Happy>("elkoy_village", "We're out of the maze now. Please hurry, we must have the orb if we are to survive.")
    }

    private suspend fun Player.waiting() {
        player<Neutral>("Hello Bolren.")
        if (get("tree_gnome_village_montai_met", false)) {
            npc<Neutral>("The orb is being held at the battlefield north of the maze.")
            return
        }
        // TODO proper dialogues and expressions
        npc<Neutral>("Hello traveller, we must retrieve the orb. It's being held by Khazard troops north of here.")
        player<Neutral>("Ok, I'll try my best.")
    }

    private suspend fun Player.returnOrb() {
        if (!inventory.contains("orb_of_protection")) {
            player<Neutral>("Hello Bolren.")
            npc<Quiz>("Do you have the orb?")
            player<Sad>("No, I'm afraid not.")
            npc<Sad>("Please, we must have the orb if we are to survive.")
            return
        }
        player<Happy>("I have the orb.")
        npc<Sad>("Oh my... The misery, the horror!")
        player<Quiz>("King Bolren, are you OK?")
        npc<Sad>("Thank you traveller, but it's too late. We're all doomed.")
        player<Quiz>("What happened?")
        npc<Sad>("They came in the night. I don't know how many, but enough.")
        player<Quiz>("Who?")
        npc<Sad>("Khazard troops. They slaughtered anyone who got in their way. Women, children, my wife.")
        player<Sad>("I'm sorry.")
        npc<Sad>("They took the other orbs, now we are defenceless.")
        player<Quiz>("Where did they take them?")
        npc<Sad>("They headed north of the stronghold. A warlord carries the orbs.")
        choice {
            option<Neutral>("I will find the warlord and bring back the orbs.") {
                npc<Neutral>("You are brave, but this task will be tough even for you. I wish you the best of luck. Once again you are our only hope.")
                npc<Neutral>("I will safeguard this orb and pray for your safe return. My assistant will guide you out.")
                if (inventory.remove("orb_of_protection")) {
                    set("tree_gnome_village", "hunt_warlord")
                    refreshQuestJournal()
                    tele(Tile(2504, 3191))
                    npc<Happy>("elkoy_village", "Good luck friend.")
                }
            }
            option<Neutral>("I'm sorry but I can't help.") {
                npc<Sad>("I understand, this isn't your battle.")
            }
        }
    }

    private suspend fun Player.missingOrbs() {
        // TODO proper dialogues and expressions
        player<Neutral>("Bolren, I have returned.")
        npc<Neutral>("You made it back! Do you have the orbs?")
        player<Neutral>("No, I'm afraid not.")
        npc<Neutral>("Please, we must have the orbs if we are to survive.")
    }

    private suspend fun Player.returnOrbs(king: NPC) {
        when (get("tree_gnome_village_ceremony", 0)) {
            0 -> {
                if (!inventory.contains("orbs_of_protection")) {
                    missingOrbs()
                    return
                }
                player<Neutral>("Bolren, I have returned.")
                npc<Neutral>("You made it back! Do you have the orbs?")
                player<Neutral>("I have them here.")
                npc<Neutral>("Hooray, you're amazing. I didn't think it was possible but you've saved us.")
                npc<Neutral>("Once the orbs are replaced we will be safe once more. We must begin the ceremony immediately.")
                player<Neutral>("What does the ceremony involve?")
                npc<Neutral>("The spirit tree has looked over us for centuries. Now we must pay our respects.")
                if (!inventory.remove("orbs_of_protection")) {
                    return
                }
                set("tree_gnome_village_ceremony", 1)
                ceremony(king)
                reward()
            }
            // Resume a ceremony interrupted by closing the dialogue or logging out
            1 -> {
                ceremony(king)
                reward()
            }
            else -> reward()
        }
    }

    private suspend fun Player.ceremony(king: NPC) {
        statement("The gnomes begin to chant. Meanwhile, King Bolren holds the orbs of protection out in front of him.")
        val previousMode = king.mode
        try {
            repeat(2) {
                chant(north = true, "Su tana.")
                delay(2)
                chant(north = false, "En tania.")
                delay(2)
            }
            castOrbs(king)
        } finally {
            king.mode = previousMode
        }
        statement("The orbs of protection come to rest gently in the branches of the ancient spirit tree.")
        set("tree_gnome_village_ceremony", 2)
        refreshQuestJournal()
    }

    private fun chant(north: Boolean, text: String) {
        for (gnome in NPCs.at(Tile(2542, 3170).regionLevel)) {
            if (gnome.id != "local_gnome" || (gnome.tile.y >= 3170) != north) {
                continue
            }
            gnome.clearWatch()
            gnome.face(Tile(2543, 3170))
            gnome.anim("tree_gnome_village_chant")
            gnome.say(text)
        }
    }

    private suspend fun Player.castOrbs(king: NPC) {
        king.walkTo(Tile(2542, 3169), forceWalk = true)
        var ticks = 0
        while (king.tile != Tile(2542, 3169) && ticks++ < 10) {
            delay()
        }
        king.mode = PauseMode
        king.clearWatch()
        king.face(Tile(2543, 3169))
        king.anim("tree_gnome_village_cast_orbs", delay = 20)
        king.gfx("tree_gnome_village_orbs", delay = 20, height = 124)
        delay(6)
        val tree = GameObjects.find(Tile(2543, 3168), "spirit_tree_gnome")
        tree.anim("tree_gnome_village_tree_orbs")
        delay(3)
        tree.anim("tree_gnome_village_tree_idle")
    }

    private suspend fun Player.reward() {
        npc<Neutral>("Now at last my people are safe once more. We can live in peace again.")
        player<Neutral>("I'm pleased I could help.")
        npc<Neutral>("You are modest brave traveller.")
        npc<Neutral>("Please, for your efforts take this amulet. It's made from the same sacred stone as the orbs of protection. It will help keep you safe on your journeys.")
        player<Neutral>("Thank you King Bolren.")
        npc<Neutral>("The tree has many other powers, some of which I cannot reveal. As a friend of the gnome people, I can now allow you to use the tree's magic to teleport to other trees grown from related seeds.")
        complete()
    }

    private suspend fun Player.complete() {
        if (quest("tree_gnome_village") != "orbs_recovered") {
            return
        }
        if (!inventory.add("gnome_amulet")) {
            statement("You need a free inventory space for King Bolren's reward.") // TODO proper message
            return
        }
        AdventurersLogs.questCompleted(this, "tree_gnome_village", points = 2)
        set("tree_gnome_village", "completed")
        inc("quest_points", 2)
        exp(Skill.Attack, 11450.0)
        refreshQuestJournal()
        jingle("quest_complete_1")
        questComplete("Tree Gnome Village", "2 Quest Points", "11,450 Attack XP", "Gnome amulet", "Access to spirit tree teleportation", item = "gnome_amulet")
    }

    private suspend fun Player.completed() {
        if (!ownsItem("gnome_amulet")) {
            // TODO proper dialogues and expressions
            if (!inventory.add("gnome_amulet")) {
                statement("You need a free inventory space for King Bolren's amulet.")
                return
            }
            npc<Neutral>("Here, I think this belongs to you.")
            item(item = "gnome_amulet", text = "King Bolren gives you an amulet.")
        }
        player<Neutral>("Hello again Bolren.")
        npc<Happy>("Well hello, it's good to see you again.")
    }
}
