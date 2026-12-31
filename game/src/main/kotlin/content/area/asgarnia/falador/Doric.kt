package content.area.asgarnia.falador

import content.activity.treasure_trails.ClueScroll
import content.entity.player.AdventurersLogs
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.*
import content.quest.quest
import content.quest.questComplete
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.contains
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.longQueue

class Doric : Script {

    val ores = listOf(
        Item("clay", 6),
        Item("copper_ore", 4),
        Item("iron_ore", 2),
    )

    init {
        npcOperate("Talk-to", "doric") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            when (quest("dorics_quest")) {
                "started" -> {
                    npc<Quiz>("Have you got my materials yet, traveller?")
                    if (!inventory.contains(ores)) {
                        noOre()
                        return@npcOperate
                    }
                    player<Happy>("I have everything you need!")
                    npc<Happy>("Many thanks! Pass them here, please. I can spare you some coins for your trouble, and please use my anvils any time you want.")
                    takeOre()
                }
                "completed" -> {
                    npc<Idle>("Hello traveller, how is your metalworking coming along?")
                    player<Idle>("Not too bad, Doric.")
                    npc<Happy>("Good, the love of metal is a thing close to my heart.")
                }
                else -> unstarted()
            }
        }
    }

    suspend fun Player.noOre() {
        player<Disheartened>("Sorry, I don't have them all yet.")
        npc<Idle>("Not to worry, stick at it. Remember, I need 6 clay, 4 copper ore, and 2 iron ore.")
        choice {
            option<Quiz>("Where can I find those?") {
                npc<Happy>("You'll be able to find all those ores in the rocks just inside the Dwarven Mine. Head east from here and you'll find the entrance in the side of Ice Mountain.")
                if (levels.get(Skill.Mining) < 15) {
                    player<Disheartened>("But I'm not a good enough miner to get iron ore.")
                    npc<Idle>("Oh well, you could practice mining until you can. Can't beat a bit of mining - it's a useful skill. Failing that, you might be able to find a more experienced adventurer to buy the iron ore off.")
                }
            }
            option<Happy>("Certainly, I'll be right back!")
        }
    }

    suspend fun Player.unstarted() {
        npc<Quiz>("Hello traveller, what brings you to my humble smithy?")
        choice {
            option<Idle>("I wanted to use your anvils.") {
                npc<Idle>("My anvils get enough work with my own use. I make pickaxes, and it takes a lot of hard work. If you could get me some more materials, then I could let you use<br>them.")
                startQuest()
            }
            option<Idle>("I want to use your whetstone.") {
                npc<Idle>("The whetstone is for more advanced smithing, but I could let you use it as well as my anvils if you could get me some more materials.")
                startQuest()
            }
            option<Frustrated>("Mind your own business, shortstuff!") {
                npc<Frustrated>("How nice to meet someone with such pleasant manners. Do come again when you need to shout at someone smaller than you!")
            }
            option("I was just checking out the landscape.") {
                player<Idle>("I was just checking out the landscape.")
                npc<Happy>("Hope you like it. I do enjoy the solitude of my little home. If you get time, please say hi to my friends in the Dwarven Mine.")
                choice {
                    option<Quiz>("Dwarven Mine?") {
                        npc<Happy>("Yep, the entrance is in the side of Ice Mountain just to the east of here. They're a friendly bunch. Stop in at Nurmof's store and buy one of my pickaxes!")
                    }
                    option<Happy>("Will do!")
                }
            }
            option("What do you make here?") {
                player<Quiz>("What do you make here?")
                npc<Happy>("I make pickaxes. I am the best maker of pickaxes in the whole of Gielinor.")
                player<Quiz>("Do you have any to sell?")
                npc<Idle>("Sorry, but I've got a running order with Nurmof.")
                choice {
                    option<Quiz>("Who's Nurmof?") {
                        npc<Happy>("Nurmof has a store over in the Dwarven Mine. You can find the entrance on the side of Ice Mountain to the east of here.")
                    }
                    option<Idle>("Ah, fair enough.")
                }
            }
        }
    }

    suspend fun Player.startQuest() {
        if (levels.get(Skill.Mining) < 15) {
            statement("Before starting this quest, be aware that one or more of your skill levels are lower than recommended.")
        }
        choice("Start Doric's Quest?") {
            option("Yes, I will get you the materials.") {
                player<Happy>("Yes, I will get you the materials.")
                set("dorics_quest", "started")
                if (inventory.isFull()) {
                    FloorItems.add(tile, "bronze_pickaxe", disappearTicks = 300, owner = this)
                } else {
                    inventory.add("bronze_pickaxe")
                }
                npc<Idle>("Clay is what I use more than anything, to make casts. Could you get me 6 clay, 4 copper ore, and 2 iron ore, please? I could pay a little, and let you use my anvils. Take this pickaxe with you just in case you need it.")
                refreshQuestJournal()
                if (inventory.contains(ores)) {
                    player<Happy>("You know, it's funny you should require those exact things!")
                    npc<Quiz>("What do you mean?")
                    player<Happy>("I can usually fit 28 things in my backpack and in a world full of quite literally limitless possibilities, a complete coincidence has occurred!")
                    npc<Quiz>("I don't quite understand what you're saying?")
                    player<Happy>("Well, out of pure coincidence, despite definitely not knowing what you were about to request, I just so happened to have carried those exact items!")
                    npc<Shock>("Oh my, that is a coincidence! Pass them here, please. I can spare you some coins for your trouble, and please use my anvils any time you want.")
                    takeOre()
                }
            }
            option("No, hitting rocks is for the boring people, sorry.") {
                player<Bored>("No, hitting rocks is for the boring people, sorry.")
                npc<Confused>("That is your choice. Nice to meet you anyway.")
            }
        }
    }

    suspend fun Player.takeOre() {
        item("copper_ore", "You hand the clay, copper, and iron to Doric.")
        inventory.remove(ores)
        questComplete()
    }

    fun Player.questComplete() {
        AuditLog.event(this, "quest_completed", "dorics_quest")
        AdventurersLogs.questCompleted(this, "dorics_quest", points = 1)
        set("dorics_quest", "completed")
        jingle("quest_complete_1")
        exp(Skill.Mining, 1300.0)
        inventory.add("coins", 180)
        refreshQuestJournal()
        inc("quest_points")
        longQueue("quest_complete", 1) {
            questComplete(
                "Doric's Quest",
                "1 Quest Point",
                "1300 Mining XP",
                "180 coins",
                "Use of Doric's Anvils",
                item = "steel_pickaxe",
            )
        }
    }
}
