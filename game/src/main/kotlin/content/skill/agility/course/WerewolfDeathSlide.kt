package content.skill.agility.course

import content.area.morytania.haunted_woods.WerewolfGuard
import content.entity.combat.hit.directHit
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The death slide, five tiles a tick over a pit of spikes.
 * https://runescape.wiki/w/Werewolf_Agility_Course?oldid=3888760
 */
class WerewolfDeathSlide : Script {

    init {
        objectOperate("Teeth-grip", "werewolf_zip_line*") {
            slide()
        }
    }

    private suspend fun Player.slide() {
        val start = Tile(3528, 9910)
        walkToDelay(start)
        if (tile != start) {
            return
        }
        val disguised = WerewolfGuard.disguised(this)
        if (!equipped(EquipSlot.Hat).isEmpty()) {
            if (disguised) {
                npc("agility_trainer", "dog_normal", "You need to take your headgear off before you try the Deathslide, otherwise you won't be able to get a good enough grip with your teeth.")
            } else {
                npc("agility_trainer", "dog_no", "That headgear won't help you here, human! Take it off!")
            }
            return
        }
        arriveDelay()
        val line = if (disguised) lines.random(random) else "Let's see how strong human teeth are..."
        NPCs.at(tile.regionLevel)
            .filter { it.id == "agility_trainer" && it.tile.within(tile, 8) }
            .minByOrNull { it.tile.distanceTo(tile) }
            ?.say(line)
        message("You bravely cling on to the death slide by your teeth...", ChatType.Filter)
        face(Direction.SOUTH)
        anim("zipline_bite")
        sound("deathslide_bite")
        delay(2)
        say("WAAAAAARRRGGGHHHH!!!!!!")
        anim("zipline_slide")
        sound("deathslide_first", delay = 15)
        val fall = if (holdsOn()) null else random.nextInt(3)
        val end = when (fall) {
            0 -> 9895
            1 -> 9885
            2 -> 9880
            else -> 9875
        }
        while (tile.y > end) {
            exactMove(tile.addY(-5), delay = 30, direction = Direction.SOUTH)
            if (tile.y == 9875) {
                sound("deathslide_second")
            }
            delay()
        }
        if (fall != null) {
            fall(fall)
            return
        }
        exactMove(tile.addY(-2), delay = 15, direction = Direction.SOUTH)
        delay()
        clearAnim()
        message("... and land safely on your feet.", ChatType.Filter)
        exp(Skill.Agility, 200.0)
    }

    /**
     * Never fails from 93 Agility, nor with 80 Agility and Strength when carrying less than 2kg
     * https://runescape.wiki/w/Werewolf_Agility_Course?oldid=3888760
     * https://twitter.com/JagexAsh/status/1158672314575261697
     */
    private fun Player.holdsOn(): Boolean {
        val agility = levels.get(Skill.Agility)
        val strength = levels.get(Skill.Strength)
        val weight = get("weight", 0.0).coerceAtLeast(0.0)
        if (agility >= 93 || (agility >= 80 && strength >= 80 && weight < 2) || Settings["agility.disableCourseFailure", false]) {
            return true
        }
        // TODO only the limits above are known; this goes from about 60% at level 60 to 100% at 93
        return Level.success(agility + strength / 20 - (weight / 5).toInt(), -40..270)
    }

    /**
     * The sooner the fall, the more damage and the less experience. Hitpoints make no difference to the damage.
     * https://youtu.be/RnhjHPuae3Q?t=69
     */
    private suspend fun Player.fall(stage: Int) {
        anim("zipline_fall")
        // Into the gap beside the spikes
        exactMove(Tile(3526, tile.y - if (stage == 2) 1 else 2), delay = 24, direction = Direction.SOUTH)
        message("... only to fall from a great height!", ChatType.Filter) // TODO proper message
        delay()
        // Hit straight away as a level-up message would hold back queued damage, and with it the death, until closed
        directHit(
            // TODO only the overall range of 100 to 300 is known
            when (stage) {
                0 -> random.nextInt(250, 301)
                1 -> random.nextInt(170, 251)
                else -> random.nextInt(100, 171)
            },
        )
        exp(Skill.Agility, 140.0 + stage * 20)
    }

    companion object {
        // https://oldschool.runescape.wiki/w/Transcript:Agility_Trainer
        private val lines = listOf(
            "Give my regards to the ground...",
            "Don't let the spikes or the blood put you off...",
            "Now for a true test of teeth...",
        )
    }
}
