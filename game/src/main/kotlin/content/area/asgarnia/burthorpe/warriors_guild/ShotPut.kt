package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.hit.damage
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.energyPercent
import content.entity.player.effect.energy.runEnergy
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.has
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Shot is thrown down one of two lanes; distance comes from strength, run energy, throwing style and the weight of the shot.
 * Tokens: yards + 1 for 18lb shot, yards + 3 for 22lb. https://runescape.wiki/w/Warriors%27_Guild?oldid=3293371
 */
class ShotPut : Script {

    init {
        objectOperate("Throw", "18lb_shot_pile,22lb_shot_pile") { (target) ->
            if (has(EquipSlot.Weapon) || has(EquipSlot.Shield) || has(EquipSlot.Hands)) {
                statement("To throw the shot you need your hands free!")
                return@objectOperate
            }
            if (energyPercent() < 10) {
                statement("You're too exhausted to throw the shot at this time. Take a break.")
                return@objectOperate
            }
            // Throws are measured from the spot south of the pile
            walkToDelay(target.tile.addY(-1))
            anim("climb_down")
            delay(2)
            face(Direction.EAST)
            val weight = if (target.id == "18lb_shot_pile") 18 else 22
            choice("Choose your style") {
                option("Standing throw") { throwShot("standing", weight) }
                option("Step and throw") { throwShot("step", weight) }
                option("Spin and throw") { throwShot("spin", weight) }
            }
        }

        itemOption("Dust-hands", "ground_ashes") { (item) ->
            if (tile.level != 1 || tile.x !in 2860..2862 || tile.y !in 3546..3554) {
                message("You may only dust your hands while in the shotput throwing areas.")
                return@itemOption
            }
            if (inventory.remove(item.id)) {
                set("warriors_guild_dusted_hands", true)
                message("You dust your hands with the finely ground ash.")
            }
        }

        takeable("18lb_shot,22lb_shot") { _, _ ->
            npc<Angry>("ref", "Hey! You can't take that, it's guild property. Take one from the pile.")
            null
        }

        npcOperate("Talk-to", "ref") {
            val title = if (male) "Sir" else "Madam"
            npc<Neutral>("Greetings $title.")
            choice {
                option<Neutral>("Tell me about the Shot Put area.") {
                    npc<Neutral>("Of course $title. There are two different weights of shot...")
                    player<Quiz>("Shot?")
                    npc<Neutral>("Yes $title. Shot. The iron spheres that are propelled by chemical energy stored in your body.")
                    player<Quiz>("The... what?")
                    npc<Neutral>("Your strength $title. The stronger you are, the further you can throw the shot, but there are other factors of course, like your technique.")
                    player<Quiz>("What's that then?")
                    npc<Neutral>("The style of the shot $title.")
                    player<Quiz>("Iron has style??")
                    statement("The Referee sighs, rolls his eyes and continues....")
                    npc<Neutral>("$title, the style in which you throw the shot, not the style of iron.")
                    player<Happy>("OH! You mean the spinny round thing or the chuck it straight?")
                    npc<Neutral>("Crudely put $title, but yes. Some are more difficult than others. Experiment and see which you prefer.")
                    player<Happy>("Thanks for the help!")
                    npc<Neutral>("You are welcome $title.")
                }
                option<Quiz>("Do you have any tips for me?") {
                    npc<Quiz>("Tips $title?")
                    player<Neutral>("Yes, like how can I do better than everyone else.")
                    npc<Neutral>("$title may find that a fine powder applied to the hands may give one an advantage when putting the shot.")
                    player<Quiz>("You mean if I grind something up and put dust on my hands I'll chuck the ball further?")
                    npc<Neutral>("Yes $title.")
                    player<Happy>("Thanks!")
                    npc<Neutral>("You are welcome $title.")
                }
                option<Neutral>("Bye!") {
                    npc<Neutral>("Good luck $title.")
                }
            }
        }
    }

    private suspend fun Player.throwShot(style: String, weight: Int) {
        val dusted = get("warriors_guild_dusted_hands", false)
        clear("warriors_guild_dusted_hands")
        // Style bonuses give the wiki's 12, 11 and 10 yard limits at full energy
        val (bonus, limit) = when (style) {
            "standing" -> 30 to 12
            "step" -> 20 to 11
            else -> 10 to 10
        }
        val power = levels.get(Skill.Strength) + energyPercent() + bonus + (if (dusted) 5 else 0) - weight
        val yards = ((power - 45) / 13).coerceIn(1, limit)
        message("You take a deep breath and prepare yourself.")
        anim("warriors_guild_shot_$style")
        delay(2)
        runEnergy -= power * (MAX_RUN_ENERGY / 1000)
        if (random.nextInt(250) >= power) {
            message("You fumble and drop the shot onto your toe. Ow!")
            damage(10)
            return
        }
        message(
            when (style) {
                "standing" -> "You throw the shot as hard as you can."
                "step" -> "You take a step and throw the shot as hard as you can."
                else -> "You spin around and release the shot."
            },
        )
        val landing = tile.addX(yards + 1)
        val time = tile.shoot("warriors_guild_shot", landing, delay = 10, flightTime = 30 + yards * 10, height = 40, endHeight = 0, curve = 20)
        delay(time / 30 + 1)
        FloorItems.add(landing, "${weight}lb_shot", disappearTicks = 20, owner = this)
        exp(Skill.Strength, yards * random.nextInt(9, 13).toDouble())
        inc("warriors_guild_strength_tokens", yards + if (weight == 18) 1 else 3, max = 65535)
        npc<Happy>("ref", "Well done. You threw the shot $yards yard${if (yards == 1) "" else "s"}!")
    }
}
