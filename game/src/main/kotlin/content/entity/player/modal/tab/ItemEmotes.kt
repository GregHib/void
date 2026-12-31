package content.entity.player.modal.tab

import content.entity.effect.toxin.curePoison
import content.entity.effect.toxin.poisoned
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.melee.weapon.weapon
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Delta
import world.gregs.voidps.type.random

class ItemEmotes : Script {

    init {
        itemOption("Fly", "toy_kite", "*") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_fly_kite")
        }

        // https://www.youtube.com/watch?v=w_U4MPWkIzM
        itemOption("Emote", "reindeer_hat", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("emote_reindeer")
            gfx("emote_reindeer_2")
            animDelay("emote_reindeer")
            message("You act like a reindeer.")
        }

        itemOption("Recite-prayer", "prayer_book") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            if (poisoned) {
                val poisonDamage: Int = get("poison_damage") ?: return@itemOption
                var points = (poisonDamage - 20) / 2
                var decrease = poisonDamage
                val prayer = levels.get(Skill.Prayer)
                if (points > prayer) {
                    decrease = (prayer * 2) + 2
                    points = prayer
                }
                if (points > 0) {
                    levels.drain(Skill.Prayer, points)
                    set("poison_damage", poisonDamage - decrease)
                    if (poisonDamage - decrease <= 10) {
                        curePoison()
                    }
                }
            }
            animDelay("emote_recite_prayer")
        }

        playerOperate("Whack") {
            if (weapon.id == "rubber_chicken") {
                sound("rubber_chicken_whack")
                animDelay("rubber_chicken_whack")
            } else {
                // todo player.playSound("")
                animDelay("easter_carrot_whack")
            }
        }

        itemOption("Dance", "rubber_chicken", "*") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            jingle("easter_scape_scrambled")
            animDelay("emote_chicken_dance")
        }

        itemOption("Spin", "spinning_plate") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            val drop = random.nextBoolean()
            animDelay("emote_spinning_plate")
            animDelay("emote_spinning_plate_${if (drop) "drop" else "take"}")
            animDelay("emote_${if (drop) "cry" else "cheer"}")
        }

        continueDialogue("snow_globe:continue") {
            close("snow_globe")
        }

        interfaceClosed("snow_globe") {
            queue("snow_globe_close") {
                gfx("emote_snow_globe_flurry")
                val ticks = anim("emote_trample_snow")
                pause(ticks)
                message("The snow globe fills your inventory with snow!")
                inventory.add("snowball_2007_christmas_event", inventory.spaces)
                clearAnim()
                closeDialogue()
            }
        }

        itemOption("Shake", "snow_globe") {
            if (delayed || menu != null) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            message("You shake the snow globe.")
            animDelay("emote_shake_snow_globe")
            jingle("harmony_snow_globe")
            open("snow_globe")
        }

        for (option in listOf("Play", "Loop", "Walk", "Crazy")) {
            itemOption(option, "yo_yo") {
                yoyo(this, option)
            }
        }

        itemOption("Spin", "candy_cane", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_candy_cane_spin")
        }

        itemOption("Dance", "salty_claws_hat", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_salty_claws_hat_dance")
        }

        itemOption("Snowsplosion", "heimland_games_souvenir") {
            snowsplosion()
        }

        itemOption("Celebrate", "tenth_anniversary_cake") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("10th_anniversary_cake")
            animDelay("emote_10th_anniversary_cake")
        }

        itemOption("Brandish (2009)", "golden_hammer", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_golden_hammer_brandish")
        }

        itemOption("Spin (2010)", "golden_hammer", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("emote_golden_hammer_spin")
            animDelay("emote_golden_hammer_spin")
        }

        for (option in listOf("Jump", "Walk", "Bow", "Dance")) {
            itemOption(option, "*_marionette") {
                marionette(this, it.item, option)
            }
        }

        itemOption("Sleuth", "magnifying_glass", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_magnifying_glass_sleuth")
        }

        itemOption("Emote", "chocatrice_cape", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("emote_chocatrice_cape")
            animDelay("emote_chocatrice_cape")
        }

        itemOption("Juggle", "squirrel_ears", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("emote_squirrel_ears")
            animDelay("emote_squirrel_ears")
        }

        itemOption("Summon Minion", "squirrel_ears") {
            // todo summon npc 9682 and 9681 if dismiss have to wait 30mins before able to summon again
        }

        for (animal in listOf("bat", "cat", "dragon", "penguin", "wolf")) {
            itemOption("${animal.toSentenceCase()}-dance", "${animal}_staff", "worn_equipment") {
                if (delayed) {
                    message("Please wait till you've finished performing your current emote.")
                    return@itemOption
                }
                if (!equipped(EquipSlot.Hat).id.endsWith("${animal}_mask")) {
                    message("You need to be wearing a $animal mask to perform this emote.") // TODO proper message
                    return@itemOption
                }
                gfx("emote_${animal}_staff")
                animDelay("emote_${animal}_staff")
            }
        }

        itemOption("Play-with", "toy_horsey_*") { (item) ->
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            say(
                when (random.nextInt(0, 3)) {
                    0 -> "Come on Dobbin, we can win the race!"
                    1 -> "Hi-ho Silver, and away!"
                    else -> "Neaahhhyyy! Giddy-up horsey!"
                },
            )
            //    say("Just say neigh to gambling!")
            animDelay("emote_${item.id}")
        }

        itemOption("Play-with", "eek", "*") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            gfx("play_with_eek")
            animDelay("play_with_eek")
        }
    }

    private suspend fun Player.snowsplosion() {
        if (delayed) {
            message("Please wait till you've finished performing your current emote.")
            return
        }
        val emoteTile = tile
        val emoteDirection = direction
        anim("emote_snowsplosion_start", override = true)
        areaGfx("heimland_games_souvenir", emoteTile, rotation = emoteDirection.rotate(3))
        // Hidden only once the start animation has been seen
        delay(SNOWSPLOSION_LAUNCH_DELAY)
        val wasHidden = appearance.hidden
        appearance.hidden = true
        flagAppearance()
        snowsplosionTargets.forEachIndexed { index, offset ->
            val target = emoteTile.add(offset)
            val launchDelay = (index % 4) * 2
            val impactDelay = shoot(
                id = "snowsplosion_snowball",
                tile = target,
                delay = launchDelay,
                flightTime = 20,
                height = 50,
                endHeight = 0,
                curve = 8,
            )
            areaGfx("snowsplosion_snowball_impact", target, delay = impactDelay)
        }
        delay(SNOWSPLOSION_DURATION - SNOWSPLOSION_LAUNCH_DELAY)
        appearance.hidden = wasHidden
        flagAppearance()
        animDelay("emote_snowsplosion_return", override = true)
    }

    companion object {
        private val snowsplosionTargets = listOf(
            Delta(-2, -2),
            Delta(0, -2),
            Delta(2, -2),
            Delta(2, 0),
            Delta(2, 2),
            Delta(0, 2),
            Delta(-2, 2),
            Delta(-2, 0),
        )

        // Guessed
        private const val SNOWSPLOSION_LAUNCH_DELAY = 2

        // Length of emote_snowsplosion_start
        private const val SNOWSPLOSION_DURATION = 7
    }

    suspend fun yoyo(player: Player, option: String) {
        if (player.delayed) {
            player.message("Please wait till you've finished performing your current emote.")
            return
        }
        player.animDelay("emote_yoyo_${option.lowercase()}")
    }

    suspend fun marionette(player: Player, item: Item, option: String) {
        if (player.delayed) {
            player.message("Please wait till you've finished performing your current emote.")
            return
        }
        player.gfx("emote_${item.id}_${option.lowercase()}")
        player.animDelay("emote_marionette_${option.lowercase()}")
    }
}
