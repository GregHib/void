package content.skill.fishing

import com.github.michaelbull.logging.InlineLogger
import content.area.misthalin.tutorial_island.inTutorial
import content.entity.player.dialogue.type.statement
import content.quest.miniquest.barbarian_training.barbarianTaskDone
import content.quest.miniquest.barbarian_training.barbarianTrainingStarted
import content.skill.constitution.drink.JUJU_SHARK_PERCENT
import content.skill.constitution.drink.jujuActive
import content.skill.summoning.familiarActsAsHarpoon
import content.skill.summoning.familiarBoost
import net.pearx.kasechange.toLowerSpaceCase
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.success
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.type.random

class Fishing : Script {

    val logger = InlineLogger()

    init {
        npcOperate("Bait", "fishing_spot_*") { (target) ->
            fish(this, target, "Bait")
        }
        npcOperate("Fish", "fishing_spot_karamja_karambwan_*") { (target) ->
            fish(this, target, "Bait")
        }
        npcOperate("Cage", "fishing_spot_*") { (target) ->
            fish(this, target, "Cage")
        }
        npcOperate("Net", "fishing_spot_*") { (target) ->
            fish(this, target, "Net")
        }
        npcOperate("Lure", "fishing_spot_*") { (target) ->
            fish(this, target, "Lure")
        }
        npcOperate("Harpoon", "fishing_spot_*") { (target) ->
            fish(this, target, "Harpoon")
        }
    }

    suspend fun fish(player: Player, target: NPC, option: String) {
        player.arriveDelay()
        val spot = Rows.getOrNull("fishing_spots.${target.id}") ?: return
        // Listed highest level first so lower level catches don't crowd them out
        val fish = spot.itemList(option.lowercase())
        target.getOrPut("fishers") { mutableSetOf<String>() }.add(player.name)
        player.softTimers.start("fishing")
        player.closeDialogue()
        val tile = target.tile
        var first = true
        var barehandTicks = 0
        fishing@ while (true) {
            if (player.inventory.isFull()) {
                player.message("Your inventory is too full to hold any more fish.")
                break
            }

            if (target.tile != tile) {
                break
            }

            val minimumLevel = fish.minOf { Tables.int("fishing.$it.level") }
            if (!player.has(Skill.Fishing, minimumLevel, true)) {
                break
            }

            val tackles = spot.itemList("${option.lowercase()}_tackle")
            // The ibis and granite lobster spear fish themselves, standing in for a harpoon.
            val tackle = tackles.firstOrNull { tackle -> player.carriesItem(tackle) || (tackle == "harpoon" && player.familiarActsAsHarpoon()) }
                ?: if (option == "Harpoon" && player.barbarianTrainingStarted("barehand")) BAREHAND else null
            if (tackle == null) {
                if (player.inTutorial) {
                    player.statement("You need a ${tackles.first().toTitleCase()} to catch these fish.")
                }
                player.message("You need a ${tackles.first().toTitleCase()} to catch these fish.")
                break@fishing
            }
            if (tackle == BAREHAND && (!player.has(Skill.Fishing, fish.minOf { Tables.intOrNull("barehand_fishing.$it.level") ?: Int.MAX_VALUE }, true) || !player.has(Skill.Strength, fish.minOf { Tables.intOrNull("barehand_fishing.$it.strength") ?: Int.MAX_VALUE }, true))) {
                break@fishing
            }

            var bait: String? = null
            var required: String? = null
            for (fish in fish) {
                if (Tables.int("fishing.$fish.level") > player.levels.get(Skill.Fishing)) {
                    continue
                }
                val b = Tables.item("fishing.$fish.bait")
                if (b != "empty_box_fish") {
                    required = b
                }
                if (b == "empty_box_fish" || player.carriesItem(b)) {
                    bait = b
                    break
                }
            }
            if (bait == null) {
                player.message("You don't have any ${required?.toTitleCase()?.plural(2)}.")
                break
            }
            if (first && tackle != BAREHAND) {
                player.message(ItemDefinitions.get(tackle)["cast", ""], ChatType.Filter)
            }
            val remaining = player.remaining("action_delay")
            if (remaining < 0) {
                player.face(target)
                val rod = tackle == "fishing_rod" || tackle == "fly_fishing_rod" || tackle == "barbarian_rod"
                player.anim(if (tackle == BAREHAND) "barehand_fishing" else "fish_${if (rod) if (first) "fishing_rod" else "rod" else tackle}")
                player.pause(5)
            } else if (remaining > 0) {
                return
            }
            if (first) {
                first = false
            }
            // Barehand attempts take longer than a harpoon but catch fish at the same rate, so roll once for every harpoon attempt's worth of ticks
            var rolls = 1
            if (tackle == BAREHAND) {
                barehandTicks += BAREHAND_ATTEMPT_TICKS
                rolls = barehandTicks / HARPOON_ATTEMPT_TICKS
                barehandTicks -= rolls * HARPOON_ATTEMPT_TICKS
            }
            var caught = false
            for (item in fish) {
                val row = Rows.getOrNull("fishing.$item") ?: continue
                if (bait != row.item("bait")) {
                    continue
                }
                val requiredLevel = row.int("level")
                val chance = row.intRange("chance")
                val experience = row.int("xp")
                val level = player.levels.get(Skill.Fishing)
                val barehand = Rows.getOrNull("barehand_fishing.$item")
                if (tackle == BAREHAND && (barehand == null || level < barehand.int("level") || player.levels.get(Skill.Strength) < barehand.int("strength"))) {
                    continue
                }
                if (level >= requiredLevel && (0 until rolls).any { success(level + player.familiarBoost(Skill.Fishing), chance) }) {
                    if (bait != "empty_box_fish" && !player.inventory.remove(bait)) {
                        break@fishing
                    }
                    player.exp(Skill.Fishing, experience.toDouble())
                    if (tackle == BAREHAND) {
                        player.exp(Skill.Strength, experience / 10.0)
                        player.anim("barehand_${item.removePrefix("raw_")}")
                        player.barbarianTaskDone("barehand")
                    }
                    completeTasks(player, target, item, tackle)
                    addCatch(player, item)
                    caught = true
                    break
                }
            }
            if (tackle == BAREHAND) {
                if (!caught) {
                    player.anim("barehand_miss")
                }
                player.pause(4)
            }
            player.stop("action_delay")
        }
        target.get<MutableSet<String>>("fishers")?.remove(player.name)
        player.softTimers.stop("fishing")
        player.clearAnim()
    }

    private fun completeTasks(player: Player, spot: NPC, fish: String, tackle: String) {
        val barehand = tackle == BAREHAND
        when {
            spot.id == "fishing_spot_fishing_platform" -> player["fearless_fishing_task"] = true
            spot.id.startsWith("fishing_spot_musa_point") -> player["fruity_catch_task"] = true
            // The other two are along the river to the south
            spot.id.startsWith("fishing_spot_rellekka") && !spot.id.endsWith("_4") && !spot.id.endsWith("_5") && fish != "raw_lobster" -> player["peer_off_the_pier_task"] = true
            spot.id == "fishing_spot_jatizso_big_net" && fish == "raw_shark" && barehand -> player["jaws_breaker_task"] = true
        }
        if (fish == "raw_tuna" && barehand) {
            player["fish_fingers_task"] = true
        }
    }

    fun addCatch(player: Player, catch: String) {
        var fish = catch
        var amount = 1
        var message = "You catch some ${fish.toLowerSpaceCase()}."
        if (bigCatch(fish)) {
            fish = fish.replace("raw_", "big_")
            message = "You catch an enormous ${catch.removePrefix("raw_")}!"
        } else if (fish == "raw_shark" && player.jujuActive("juju_fishing") && random.nextInt(100) < JUJU_SHARK_PERCENT) {
            fish = "raw_baron_shark"
            message = "You catch a raw baron shark!"
        } else if (player.inventory.spaces > 1 && doubleCatch(player, fish)) {
            amount = 2
            message = "Your quick reactions allow you to catch two ${if (fish == "raw_shark") "sharks" else fish.removePrefix("raw_")}."
        }
        player.inventory.add(fish, amount)
        when (player.inventory.transaction.error) {
            TransactionError.None -> player.message(message, ChatType.Filter)
            is TransactionError.Full -> player.inventoryFull()
            else -> logger.warn { "Error adding fish $fish ${player.inventory.transaction.error}" }
        }
    }

    private fun doubleCatch(player: Player, fish: String): Boolean {
        val levels = Tables.intRangeOrNull("fishing.$fish.agility") ?: return false
        if (!World.members || !player.has(Skill.Agility, levels.first)) {
            return false
        }
        return success(player.levels.get(Skill.Agility).coerceAtMost(levels.last), Tables.intRange("fishing.$fish.double_chance"))
    }

    companion object {
        private const val BAREHAND = "barehand"
        private const val HARPOON_ATTEMPT_TICKS = 5

        // Reaching into the water then pulling out a fish or wiping hands off
        private const val BAREHAND_ATTEMPT_TICKS = 9
    }

    fun bigCatch(catch: String): Boolean = when {
        !World.members -> false
        catch == "raw_bass" && random.nextInt(1000) == 0 -> true
        catch == "raw_swordfish" && random.nextInt(2500) == 0 -> true
        catch == "raw_shark" && random.nextInt(5000) == 0 -> true
        else -> false
    }
}
