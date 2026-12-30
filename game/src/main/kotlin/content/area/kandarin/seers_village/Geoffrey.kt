package content.area.kandarin.seers_village

import content.achievement.dailyPerkUsed
import content.achievement.hasTaskReward
import content.achievement.useDailyPerk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class Geoffrey : Script {

    init {
        npcOperate("Talk-to", "geoffrey_sorcerers_tower") {
            if (!hasTaskReward("seers_village_easy")) {
                player<Neutral>("Hello there. You look busy.")
                npc<Neutral>("Yes, I am very busy. Picking GLORIOUS flax. The GLORIOUS flax won't pick itself. So I pick it. I pick it all day long.")
                player<Quiz>("Wow, all that flax must really mount up. What do you do with it all?")
                npc<Happy>("I give it away! I love picking the GLORIOUS flax, but, if I let it all mount up, I wouldn't have any room for more GLORIOUS flax.")
                player<Quiz>("So, you're just picking the flax for fun? You must really like flax.")
                npc<Happy>("'Like' the flax? I don't just 'like' flax. The GLORIOUS flax is my calling, my reason to live. I just love the feeling of it in my hands!")
                player<Quiz>("Erm, okay. Maybe I can have some of your spare flax?")
                npc<Neutral>("No. I don't trust outsiders. Who knows what depraved things you would do with the GLORIOUS flax? Only locals know how to treat it right.")
                player<Neutral>("I know this area! It's, erm, Seers' Village. There's a pub and, er, a bank.")
                npc<Neutral>("Pah! You call that local knowledge? Perhaps if you were wearing some kind of item from one of the seers, I might trust you.")
                return@npcOperate
            }
            player<Quiz>("Hello there. Are you Geoff-erm-Flax? I've been told that you'll give me some flax.")
            giveFlax()
        }
    }

    private suspend fun Player.giveFlax() {
        val amount = when {
            hasTaskReward("seers_village_elite") -> 200
            hasTaskReward("seers_village_hard") -> 120
            hasTaskReward("seers_village_medium") -> 60
            else -> 30
        }
        if (dailyPerkUsed("geoffrey_flax") > 0) {
            npc<Neutral>("Don't be greedy. Other people want GLORIOUS flax too. You can have some more tomorrow.")
            return
        }
        if (!inventory.add("flax_noted", amount)) {
            npc<Neutral>("Yes, but your inventory is full. Come back when you have some space for GLORIOUS flax.")
            return
        }
        useDailyPerk("geoffrey_flax", 1)
        npc<Happy>("Yes. The GLORIOUS flax is for everyone who can be trusted with it.") // TODO proper message
        item("flax", "Geoffrey gives you $amount flax.") // TODO proper message
    }
}
