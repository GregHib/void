package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.hit.directHit
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.energyPercent
import content.entity.player.effect.energy.runEnergy
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.equip.has
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Shot is thrown down one of two lanes; distance comes from strength, run energy, throwing style and the weight of the shot.
 * Tokens: yards + 1 for 18lb shot, yards + 3 for 22lb. https://runescape.wiki/w/Warriors%27_Guild?oldid=3754794
 */
class ShotPut : Script {

    init {
        objectOperate("Throw", "18lb_shot_pile,22lb_shot_pile") { (target) ->
            val weight = if (target.id == "18lb_shot_pile") 18 else 22
            if (hasClock("warriors_guild_shot_delay")) {
                npc<Sad>("ref", "Wait a moment, I'm nearly ready.", title = "${weight}lb Shotput Referee")
                return@objectOperate
            }
            // Throwing knives are small enough to hold on to
            val armed = has(EquipSlot.Weapon) && !equipped(EquipSlot.Weapon).id.contains("_knife")
            if (armed || has(EquipSlot.Shield) || has(EquipSlot.Hands)) {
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
            sound("take_shotput")
            delay(3)
            face(Direction.EAST)
            choice("Choose your style") {
                option("Standing throw.") { throwShot("standing", weight) }
                option("Step and throw.") { throwShot("step", weight) }
                option("Spin and throw.") { throwShot("spin", weight) }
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

        takeable("18lb_shot,22lb_shot") { item, _ ->
            npc<Angry>("ref", "Hey! You can't take that, it's guild property. Take one from the pile.", title = "${item.id.removeSuffix("_shot")} Shot Put Referee")
            null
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
        delay(2)
        anim("warriors_guild_shot_$style")
        sound("shotput_throw_$style", delay = 50)
        delay(4)
        runEnergy -= power * (MAX_RUN_ENERGY / 1000)
        message(
            when (style) {
                "standing" -> "You throw the shot as hard as you can."
                "step" -> "You take a step and throw the shot as hard as you can."
                else -> "You spin around and release the shot."
            },
        )
        if (random.nextInt(250) >= power) {
            message("You fumble and drop the shot on your toe. Ow!")
            tile.shoot("warriors_guild_shot", tile, delay = 0, flightTime = 30, height = 25, endHeight = 12, curve = 20)
            delay(3)
            // Not queued, a queued hit would wait for the referee to finish talking
            directHit(10)
            land(tile, weight)
            npc<Sad>("ref", "You messed that one up! Have another go.", title = "${weight}lb Shotput Referee")
            return
        }
        val landing = tile.addX(yards + 1)
        val time = tile.shoot("warriors_guild_shot", landing, delay = 0, flightTime = 15 * (yards + 1), height = 25, endHeight = 12, curve = 20)
        delay((time / 30).coerceAtLeast(1))
        land(landing, weight)
        // https://runescape.wiki/w/Ref?oldid=3563670
        NPCs.firstOrNull { it.id == "ref" && it.tile.within(landing, 1) }?.say("Oi! $name, Don't throw the ball outside the range!")
        message(
            if (random.nextInt(2) == 0) {
                "The shot falls from the air like a brick, landing with a sickening thud."
            } else {
                "The shot crashes into the ground with a thump."
            },
        )
        exp(Skill.Strength, yards * random.nextInt(9, 13).toDouble())
        inc("warriors_guild_strength_tokens", yards + if (weight == 18) 1 else 3, max = 65535)
    }

    private fun Player.land(tile: Tile, weight: Int) {
        FloorItems.add(tile, "${weight}lb_shot", disappearTicks = 20, owner = this)
        sound("shotput_land", delay = 10)
        // The referee clears the lane before the next throw
        start("warriors_guild_shot_delay", 5)
    }
}
