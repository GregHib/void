package content.skill.crafting

import content.achievement.Tasks
import content.achievement.taskRewardWorn
import content.entity.player.dialogue.type.makeAmount
import content.entity.player.dialogue.type.makeAmountIndex
import content.quest.quest
import content.quest.questStarted
import net.pearx.kasechange.toLowerSpaceCase
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class SpinningWheel : Script {

    val fibres = listOf(
        Item("wool"),
        Item("black_wool"),
        Item("golden_fleece"),
        Item("flax"),
        Item("sinew"),
        Item("tree_roots"),
        Item("magic_roots"),
        Item("yak_hair"),
    )
    val treeRoots = listOf(
        Item("oak_roots"),
        Item("willow_roots"),
        Item("maple_roots"),
        Item("yew_roots"),
    )

    init {
        objectOperate("Spin", "spinning_wheel*", arrive = false) { (target) ->
            val availableFibres = fibres.filter { fibre ->
                (fibre.id != "black_wool" || quest("sheep_shearer_miniquest") == "started") && (fibre.id != "golden_fleece" || questStarted("fremennik_trials"))
            }
            val strings = availableFibres.map {
                if (it.id == "tree_roots") "crossbow_string" else Tables.item("spinning.${it.id}.product")
            }
            val (index, amount) = makeAmountIndex(
                items = strings,
                names = strings.mapIndexed { index, s ->
                    "${s.toSentenceCase()}<br>(${availableFibres[index].id.toSentenceCase()})"
                },
                type = "Make",
                maximum = 28,
                text = "How many would you like to make?",
            )
            var item = availableFibres[index]
            if (item.id == "tree_roots") {
                val root = treeRoots.firstOrNull { inventory.contains(it.id) }
                if (root == null) {
                    message("You need some tree roots in order to make a crossbow string.")
                    return@objectOperate
                }
                item = root
            }
            val row = Tables.get("spinning").rows().firstOrNull { it.rowId == item.id } ?: return@objectOperate
            start(this, target, row, amount)
        }

        itemOnObjectOperate(obj = "spinning_wheel*", arrive = false) { (target, item) ->
            val rows = Tables.get("spinning").rows()
            val row = rows.firstOrNull { it.rowId == item.id } ?: return@itemOnObjectOperate
            val product = row.item("product")
            val (_, amount) = makeAmount(
                items = listOf(product),
                type = "Make",
                maximum = inventory.count(item.id),
                text = "How many would you like to make?",
            )
            start(this, target, row, amount)
        }
    }

    fun start(player: Player, obj: GameObject, row: RowDefinition, amount: Int) {
        val id = row.rowId
        val current = player.inventory.count(id)
        if (current <= 0) {
            val item = row.item("product")
            player.message("You need some ${id.toLowerSpaceCase()} in order to make a ${item.toLowerSpaceCase()}.")
            return
        }
        val actualAmount = if (current < amount) current else amount
        player.spin(obj, row, actualAmount)
    }

    fun Player.spin(obj: GameObject, row: RowDefinition, amount: Int) {
        val id = row.rowId
        if (amount <= 0) {
            return
        }
        val item = row.item("product")
        val current = inventory.count(id)
        if (current <= 0) {
            message("You need some ${id.toLowerSpaceCase()} in order to make a ${item.toLowerSpaceCase()}.")
            return
        }
        face(obj)
        val level = row.int("level")
        if (!has(Skill.Crafting, level)) {
            return
        }
        obj.anim("spinning_wheel")
        anim("spinning")
        sound("spinning")
        // Source: "Seer's headband 3" page of the RuneScape Wiki, January 2011
        val fast = tile in Areas["seers_village_spinning_wheel"] && taskRewardWorn("seers_headband", EquipSlot.Hat) >= 2
        weakQueue("spin", if (fast) 2 else 3) {
            if (!inventory.replace(id, item)) {
                message("You need some ${id.toLowerSpaceCase()} in order to make a ${item.toLowerSpaceCase()}.")
                return@weakQueue
            }
            val xp = row.int("xp") / 10.0
            exp(Skill.Crafting, xp)
            if (item == "bowstring" && tile in Areas["seers_village_spinning_wheel"]) {
                Tasks.count(this, "another_string_to_your_bow_task", 5)
                Tasks.step(this, "the_long_of_it_task", item)
            }
            if (item == "crossbow_string" && (tile in Areas["yanille"] || tile in Areas["witchaven"])) {
                Tasks.step(this, "almost_made_in_ardougne_task", item)
            }
            if (item == "ball_of_wool" && tile in Areas["lumbridge"]) {
                Tasks.step(this, "building_up_strength_task", item)
            }
            spin(obj, row, amount - 1)
        }
    }
}
