package content.minigame.tai_bwo_wannai_cleanup

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Jungle is cut away in four sections, disturbing whatever hides in it.
 * Timing and chances: https://oldschool.runescape.wiki/w/Light_Jungle
 */
class JungleHacking : Script {

    init {
        objectOperate("Hack", "light_jungle_*,medium_jungle_*,dense_jungle_*") { (target) ->
            hack(target)
        }

        itemOnObjectOperate("spade", "gout_tuber_plant") { (target) ->
            digTuber(target)
        }
    }

    private suspend fun Player.hack(target: GameObject) {
        if (!TaiBwoWannaiCleanup.reached(this, "started")) {
            message("I should probably talk to someone like Murcaily before I start hacking away at this.")
            return
        }
        val type = target.id.substringBefore("_")
        val row = Rows.get("jungle.$type")
        var jungle = target
        while (awaitDialogues()) {
            val machete = equipped(EquipSlot.Weapon).id
            if (machete != "machete" && !machete.endsWith("_machete")) {
                // https://youtu.be/x5clnsQhwtA?t=138
                message("You need to be holding a machete to cut away this jungle.")
                break
            }
            if (!has(Skill.Woodcutting, row.int("level"), true)) {
                break
            }
            if (inventory.isFull()) {
                message("Your inventory is too full to hold any more thatch spars.") // TODO proper message
                break
            }
            if (!swing(jungle, machete)) {
                return
            }
            inc("jungle_event_chance")
            if (get("jungle_event_chance", 0) > MAX_EVENT_CHANCE) {
                set("jungle_event_chance", MAX_EVENT_CHANCE)
            }
            if (!Level.success(levels.get(Skill.Woodcutting), row.intRange(machete))) {
                anim("jungle_hack_fail")
                sound("machete_fail")
                exp(Skill.Woodcutting, 1.0)
                pause(3)
                continue
            }
            anim("jungle_hack_success")
            sound("jungle_hack_success")
            val stage = jungle.id.last().digitToInt()
            if (stage == SECTIONS) {
                clear(jungle, type)
                return
            }
            jungle = GameObjects.replace(jungle, "${type}_jungle_${stage + 1}", ticks = row.int("respawn_delay"))
            pause(3)
        }
        clearAnim()
    }

    /**
     * Hacks at the [jungle] for longer the lower the players level
     * @return whether the player is still hacking, false when the jungle is gone or something came out of it
     */
    private suspend fun Player.swing(jungle: GameObject, machete: String): Boolean {
        val ticks = (17 - levels.get(Skill.Woodcutting) / 10).coerceIn(8, 16)
        anim("${machete}_chop")
        sound("machete_slash")
        pause(1)
        for (tick in 1..ticks - 5) {
            pause(1)
            if (!GameObjects.contains(jungle)) {
                clearAnim()
                return false
            }
            if (random.nextInt(101) < get("jungle_event_chance", 0)) {
                clear("jungle_event_chance")
                disturb(jungle)
                return false
            }
            if (tick % 2 == 1) {
                anim("${machete}_chop")
                sound("machete_slash")
            }
        }
        pause(1)
        if (!GameObjects.contains(jungle)) {
            clearAnim()
            return false
        }
        return true
    }

    private fun Player.clear(jungle: GameObject, type: String) {
        val spar = Tables.item("jungle.$type.spar")
        if (!inventory.add(spar)) {
            return
        }
        GameObjects.replace(jungle, "${type}_jungle_cleared", ticks = Tables.int("jungle.$type.respawn_delay"))
        message("This jungle has been cut back to the ground.")
        exp(Skill.Woodcutting, Tables.int("jungle.$type.xp") / 10.0)
        TaiBwoWannaiCleanup.advance(this, "cut_jungle")
        TaiBwoWannaiCleanup.addFavour(this, Tables.int("jungle.$type.favour"))
    }

    private suspend fun Player.disturb(jungle: GameObject) {
        if (random.nextInt(100) == 0) {
            GameObjects.replace(jungle, "gout_tuber_plant", ticks = FIND_TICKS)
            areaSound("find_gout_tuber", jungle.tile)
            // https://runescape.wiki/w/Gout_tuber?oldid=3684262
            message("You hack away the remaining bush to reveal an unusual plant.")
            return
        }
        var roll = random.nextInt(99)
        for (threat in Tables.get("jungle_threats").rows()) {
            roll -= threat.int("weight")
            if (roll < 0) {
                JungleThreats.appear(this, jungle, threat)
                return
            }
        }
        GameObjects.replace(jungle, "gem_rock_tai_bwo_wannai_1", ticks = FIND_TICKS)
        areaSound("find_gem_rock", jungle.tile)
        message("You hack away the remaining bush to reveal a gem rock.") // TODO proper message
    }

    /**
     * Everyone who starts digging before the tuber comes up gets one
     * https://runescape.wiki/w/Gout_tuber?oldid=3684262#Trivia
     */
    private suspend fun Player.digTuber(plant: GameObject) {
        if (inventory.isFull()) {
            message("You don't have enough inventory space to hold the tuber.") // TODO proper message
            return
        }
        message("You start digging up the plant.") // TODO proper message
        anim("human_dig")
        sound("dig_spade")
        pause(DIG_TICKS)
        if (!inventory.add("gout_tuber")) {
            return
        }
        message("You dig up the plant and find a gout tuber.") // TODO proper message
        if (GameObjects.contains(plant)) {
            GameObjects.replace(plant, "light_jungle_cleared", ticks = Tables.int("jungle.light.respawn_delay"))
        }
    }

    companion object {
        private const val SECTIONS = 4
        private const val GEMS = 3
        private const val MAX_EVENT_CHANCE = 7
        private const val DIG_TICKS = 3 // TODO unsure how long digging takes

        // https://oldschool.runescape.wiki/w/Gout_tuber#Obtaining
        private const val FIND_TICKS = 1000

        /**
         * A gem [rock] loses one of its three gems each time it is mined, then leaves cleared ground.
         * Always looks like light jungle once cleared, whichever jungle stood there
         * https://runescape.wiki/w/Tai_Bwo_Wannai_Cleanup?oldid=3793145#Trivia
         */
        fun depleteGemRock(rock: GameObject) {
            val stage = rock.id.last().digitToInt()
            if (stage == GEMS) {
                GameObjects.replace(rock, "light_jungle_cleared", ticks = Tables.int("jungle.light.respawn_delay"))
            } else {
                GameObjects.replace(rock, "gem_rock_tai_bwo_wannai_${stage + 1}", ticks = FIND_TICKS)
            }
        }
    }
}
