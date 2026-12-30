package content.skill.woodcutting

import content.achievement.Tasks
import content.achievement.taskRewardWorn
import content.activity.evil_tree.evilTreeMagic
import content.area.misthalin.tutorial_island.inTutorial
import content.entity.player.bank.bank
import content.entity.player.dialogue.type.statement
import content.skill.constitution.drink.jujuBank
import content.skill.summoning.familiarBoost
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ResourceRespawn
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

class Woodcutting(val drops: DropTables) : Script {

    private val unbankableLogs = setOf("teak_logs", "mahogany_logs", "arctic_pine_logs", "achey_tree_logs", "eucalyptus_logs")

    init {
        objectOperate("Chop", handler = ::chopDown)
        objectOperate("Chop down", handler = ::chopDown)
        objectOperate("Chop-down", handler = ::chopDown)
    }

    suspend fun chopDown(player: Player, interact: PlayerOnObjectInteract) {
        val target = interact.target
        val id = Tables.itemOrNull("trees.${target.def(player).stringId}.logs") ?: return
        val log = Rows.getOrNull("logs.$id") ?: return
        val hatchet = Hatchet.best(player)
        if (hatchet == null) {
            if (player.inTutorial) {
                player.statement("You need a hatchet to chop down this tree.")
            }
            player.message("You need a hatchet to chop down this tree.")
            player.message("You do not have a hatchet which you have the woodcutting level to use.")
            return
        }
        player.closeDialogue()
        player.softTimers.start("woodcutting")
        val ivy = log.rowId == "poison_ivy_berries"
        var first = true
        while (player.awaitDialogues()) {
            val level = log.int("level")
            if (!GameObjects.contains(target) || !player.has(Skill.Woodcutting, level, true)) {
                break
            }

            if (!ivy && player.inventory.isFull() && !banksLogs(player, log.rowId)) {
                player.message("Your inventory is too full to hold any more logs.")
                break
            }

            if (!Hatchet.hasRequirements(player, hatchet, true)) {
                break
            }
            if (first) {
                player.message("You swing your hatchet at the ${if (ivy) "ivy" else "tree"}.")
                first = false
            }
            val remaining = player.remaining("action_delay")
            if (remaining < 0) {
                player.anim("${hatchet.id}_chop${if (ivy) "_ivy" else ""}")
                player.start("action_delay", 3)
                player.pause(3)
            } else if (remaining > 0) {
                player.pause(remaining)
            }
            if (!GameObjects.contains(target)) {
                break
            }
            if (success(player.levels.get(Skill.Woodcutting) + player.familiarBoost(Skill.Woodcutting), hatchet, log)) {
                val headband = player.taskRewardWorn("seers_headband", EquipSlot.Hat)
                val xp = log.int("xp") / 10.0 + if (headband >= 2 && log.rowId == "maple_logs") 10.0 else 0.0
                player.exp(Skill.Woodcutting, xp)
                tryDropNest(player, ivy)
                completeTasks(player, target, log.rowId)
                // TODO chance of a second log is unknown
                if (headband >= 1 && log.rowId == "logs" && player.inventory.spaces > 1 && random.nextInt(2) == 0) {
                    addLog(player, log.rowId)
                }
                if (!addLog(player, log.rowId) || deplete(player, log, target)) {
                    break
                }
                if (ivy) {
                    player.message("You successfully chop away some ivy.")
                }
            }
            player.stop("action_delay")
        }
        player.softTimers.stop("woodcutting")
        player.clearAnim()
    }

    private fun completeTasks(player: Player, tree: GameObject, log: String) {
        when {
            tree.id.startsWith("dead_tree") && player.tile in Areas["lumbridge_swamp"] -> player["it_was_dead_already_task"] = true
            tree.id == "dying_tree" && player.tile in Areas["varrock_lumber_yard"] -> player["lumbering_around_task"] = true
            tree.id == "farming_tree_patch_falador" && (log == "yew_logs" || log == "magic_logs") -> {
                player["it_spoiled_my_view_task"] = true
                if (log == "magic_logs") {
                    player["i_swear_i_heard_it_scream_task"] = true
                }
            }
            log == "yew_logs" && player.tile in Areas["seers_village"] -> Tasks.count(player, "see_yew_at_five_task", 5)
        }
    }

    fun tryDropNest(player: Player, ivy: Boolean) {
        val dropChance = if (player.evilTreeMagic) 127 else 254
        if (random.nextInt(dropChance) != 0) return
        val table = drops.get("birds_nest_table") ?: return

        val hasRabbitFoot = player.equipment.contains("strung_rabbit_foot")
        val totalWeight = if (hasRabbitFoot) 95 else 100

        val drop = table.roll(totalWeight, multiplier = Settings["world.itemDropRate", 1.0]).firstOrNull() ?: return

        val source = if (ivy) "ivy" else "tree"
        player.message("<red>A bird's nest falls out of the $source!")
        areaSound("bird_chirp", player.tile)

        val dropTile = player.tile.toCuboid(1).random(player) ?: player.tile
        FloorItems.add(tile = dropTile, id = drop.id, amount = drop.amount.first, disappearTicks = 50)
    }

    fun addLog(player: Player, log: String): Boolean {
        if (log == "poison_ivy_berries") {
            return true
        }
        if (player.jujuBank("juju_woodcutting", log, 1)) {
            player.message("You get some ${log.toLowerSpaceCase()}.")
            return true
        }
        val added = player.inventory.add(log)
        if (added) {
            player.message("You get some ${log.toLowerSpaceCase()}.")
            return true
        }
        if (bankLog(player, log)) {
            return true
        }
        player.inventoryFull()
        return false
    }

    fun deplete(player: Player, log: RowDefinition, obj: GameObject): Boolean {
        val depleteRate = log.int("deplete_rate") / if (player.evilTreeMagic) 2000.0 else 1000.0
        val depleted = random.nextDouble() <= depleteRate
        if (!depleted) {
            return false
        }
        if (obj.id.startsWith("farming_")) {
            player[obj.id] = player[obj.id, "weeds_0"].replace("_life1", "_stump")
            areaSound("fell_tree", obj.tile)
            return true
        }
        val stumpId = obj.def["stump", "${obj.id}_stump"]
        if (ObjectDefinitions.contains(stumpId)) {
            val delay = getRegrowTickDelay(log)
            GameObjects.replace(obj, stumpId, ticks = delay)
            areaSound("fell_tree", obj.tile)
        }
        return true
    }

    /**
     * Whether evil tree magic will escort [log] to the players bank rather than their inventory.
     */
    private fun banksLogs(player: Player, log: String): Boolean = player.evilTreeMagic && !unbankableLogs.contains(log) && player.bank.spaces > 0

    /**
     * Evil tree magic escorts logs to the bank once the players inventory is full.
     */
    private fun bankLog(player: Player, log: String): Boolean {
        if (!banksLogs(player, log)) {
            return false
        }
        if (!player.bank.add(log)) {
            return false
        }
        player.gfx("evil_tree_bank")
        player.message("The logs are magically escorted to your bank.")
        return true
    }

    /**
     * Returns regrow delay based on the type of tree and number of players online
     */
    fun getRegrowTickDelay(log: RowDefinition): Int {
        if (log.rowId == "logs") {
            return random.nextInt(50, 101) // Regular trees are always 50-100 ticks regardless of players
        }
        return ResourceRespawn.ticks(log.int("respawn_delay"))
    }

    companion object {
        fun success(level: Int, hatchet: Item, log: RowDefinition): Boolean {
            val chanceRange = log.intRange("chance")
            val hatchetLowDifference = log.intRange("chance_hatchet_dif_low")
            val hatchetHighDifference = log.intRange("chance_hatchet_dif_high")
            val lowHatchetChance = calculateChance(hatchet, hatchetLowDifference)
            val highHatchetChance = calculateChance(hatchet, hatchetHighDifference)
            val chance = chanceRange.first + lowHatchetChance..chanceRange.last + highHatchetChance
            return Level.success(level, chance)
        }

        fun calculateChance(hatchet: Item, treeHatchetDifferences: IntRange): Int = (0 until hatchet.def["rank", 0]).sumOf { calculateHatchetChance(it, treeHatchetDifferences) }

        /**
         * Calculates the chance of success out of 256 given a [hatchet] and the hatchet chances for that tree [treeHatchetDifferences]
         * @param hatchet The index of the hatchet (0..7)
         * @param treeHatchetDifferences The min and max increase chance between each hatchet
         * @return chance of success
         */
        fun calculateHatchetChance(hatchet: Int, treeHatchetDifferences: IntRange): Int = if (hatchet % 4 < 2) treeHatchetDifferences.last else treeHatchetDifferences.first
    }
}
