package content.area.kandarin.ranging_guild

import content.entity.player.bank.bank
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.proj.shoot
import content.skill.melee.weapon.attackSpeed
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Source: "Ranging Guild" page of the RuneScape Wiki, January 2011
 */
class ArcheryCompetition : Script {

    init {
        npcOperate("Talk-to", "competition_judge*") {
            if (inventory.count("archery_ticket") > 1000) {
                npc<Happy>("Wow! I see that you've got yourself a whole load of archery tickets. Well done!")
                set("arch_archer_task", true)
            }
            when {
                shot == 0 -> invite()
                shot > SHOTS -> finish()
                else -> remind()
            }
        }

        npcOperate("Compete", "competition_judge*") {
            pay(200, start = true)
        }

        objectApproach("Fire-at", "ranging_guild_target") { (target) ->
            approachRange(12)
            fire(target)
        }
    }

    /**
     * Shot being taken from one to ten, or eleven once they're all used
     */
    private var Player.shot: Int
        get() = get("archery_competition_shot", 0)
        set(value) = set("archery_competition_shot", value)

    private suspend fun Player.invite() {
        npc<Quiz>("Hello there, would you like to take part in the archery competition? It only costs 200 coins to enter.")
        choice {
            option<Happy>("Sure, I'll give it a go.") {
                npc<Happy>("Great! That will be 200 coins then please.")
                pay(200, start = true)
            }
            option<Quiz>("What are the rules?") {
                rules()
                npc<Quiz>("The tickets can be exchanged for goods from our stores. Do you want to give it a go? Only 200 coins.")
                choice {
                    option<Happy>("Sure, I'll give it a go.") {
                        npc<Happy>("Great! That will be 200 coins then please.")
                        pay(200, start = true)
                    }
                    option<Neutral>("No thanks.")
                }
            }
            option<Neutral>("No thanks.")
        }
    }

    private suspend fun Player.rules() {
        npc<Neutral>("The rules are very simple:")
        npc<Neutral>("You're given 10 shots at the targets, for each hit you will receive points. At the end you'll be rewarded 1 ticket for every 10 points.")
    }

    private suspend fun Player.remind() {
        npc<Quiz>("Hello again, do you need reminding of the rules?")
        if (!equipment.contains("bronze_arrow") && !inventory.contains("bronze_arrow")) {
            player<Neutral>("Well, I actually don't have any more arrows. Could I get some more?")
            npc<Neutral>("Ok, but it'll cost you 100 coins.")
            choice {
                option<Neutral>("Sure, I'll take some.") {
                    pay(100, start = false)
                }
                option<Neutral>("No thanks.")
            }
            return
        }
        choice {
            option<Neutral>("Yes please.") {
                rules()
                npc<Happy>("The tickets can be exchanged for goods from our stores. Good Luck!")
            }
            option<Neutral>("No thanks, I've got it.") {
                npc<Happy>("Glad to hear it, good luck!")
            }
            option<Quiz>("How am I doing so far?") {
                npc<Neutral>("So far your score is: ${get("archery_competition_score", 0)}")
            }
        }
    }

    private suspend fun Player.pay(cost: Int, start: Boolean) {
        val paid = inventory.transaction {
            remove("coins", cost)
            add("bronze_arrow", SHOTS)
        }
        if (!paid) {
            player<Sad>("Oops, I don't have enough coins on me...")
            npc<Neutral>("Never mind, come back when you've got enough.")
            return
        }
        if (start) {
            shot = 1
            set("archery_competition_score", 0)
        }
        statement("You pay the judge and he gives you 10 bronze arrows.")
    }

    private suspend fun Player.finish() {
        val score = get("archery_competition_score", 0)
        val tickets = score / 10
        val banked = tickets > 0 && !inventory.add("archery_ticket", tickets)
        if (banked && !bank.add("archery_ticket", tickets)) {
            npc<Neutral>("competition_judge", "You don't have room for your tickets. Come back when you've got some space.") // TODO proper message
            return
        }
        shot = 0
        set("archery_competition_score", 0)
        npc<Happy>("competition_judge", "Well done. Your score is: $score. For that score you will receive $tickets Archery tickets.")
        if (banked) {
            statement("Your reward was sent to your bank.")
        }
    }

    private suspend fun Player.fire(target: GameObject) {
        if (shot == 0) {
            message("You need to pay the competition judge before you can shoot at the targets.") // TODO proper message
            return
        }
        if (shot > SHOTS) {
            finish()
            return
        }
        val weapon = equipped(EquipSlot.Weapon).id
        if (!weapon.endsWith("bow") || weapon.endsWith("crossbow")) {
            message("You must have a bow equipped to shoot at the targets.") // TODO proper message
            return
        }
        if (equipped(EquipSlot.Ammo).id != "bronze_arrow") {
            message("You must have bronze arrows equipped to shoot at the targets.") // TODO proper message
            return
        }
        if (!equipment.remove("bronze_arrow", 1)) {
            return
        }
        face(target)
        anim("bow_accurate")
        gfx("bronze_arrow_shoot")
        sound("arrowlaunch2")
        shoot("bronze_arrow", target.tile, endHeight = 25)
        delay(attackSpeed)
        score()
    }

    /**
     * How far from the centre a shot lands depends on Ranged level and equipment
     */
    private fun Player.score() {
        val level = levels.get(Skill.Ranged)
        val bonus = get("range_attack", 0)
        val hit = (14 + level + bonus / 8 + level * bonus * 0.016865).toInt() / 10 + 1 + random.nextInt(-3, 4)
        val distance = (13 - hit).coerceIn(0, 13)
        val (points, result) = when (distance) {
            0 -> 100 to "Bulls-Eye!"
            1 -> 50 to "Hit Yellow!"
            in 2..4 -> 30 to "Hit Red!"
            in 5..8 -> 20 to "Hit Blue!"
            in 9..10 -> 10 to "Hit Black!"
            else -> 0 to "Missed!"
        }
        exp(Skill.Ranged, points / 2.0)
        inc("archery_competition_score", points)
        shot++
        set("archery_competition_hit", distance)
        open("archery_target")
        interfaces.sendText("archery_target", "result", result)
    }

    private companion object {
        const val SHOTS = 10
    }
}
