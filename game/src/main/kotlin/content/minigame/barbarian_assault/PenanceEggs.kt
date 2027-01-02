package content.minigame.barbarian_assault

import content.entity.combat.hit.damage
import content.entity.gfx.areaGfx
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.type.random

/**
 * Picking up, carrying and converting the eggs left behind by dead Penance
 * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Collector
 */
class PenanceEggs : Script {
    init {
        takeable("green_egg,red_egg,blue_egg") { item, telegrab ->
            if (telegrab) {
                return@takeable null
            }
            take(this, item)
        }

        taken("green_egg,red_egg,blue_egg") {
            penanceWave?.score(this, "eggs_collected")
        }

        // "Easy to destroy a whole inventory of eggs in a matter of seconds" https://runescape.wiki/w/Barbarian_Assault/Strategies?oldid=5086565
        itemOption("Destroy", "green_egg,red_egg,blue_egg") { (_, slot) ->
            inventory.clear(slot)
            sound("destroy_object")
        }

        itemOption("Look-in", "collection_bag*") {
            // TODO proper messages
            val held = BarbarianAssault.EGG_TYPES.filter { bag(it) > 0 }
            if (held.isEmpty()) {
                message("Your collection bag is empty.")
                return@itemOption
            }
            message("Your collection bag holds ${held.joinToString { "${bag(it)} ${it.removeSuffix("_egg")}" }} ${"egg".plural(held.sumOf { bag(it) })}.")
        }

        itemOption("Empty", "collection_bag*") {
            for (type in BarbarianAssault.EGG_TYPES) {
                while (bag(type) > 0 && inventory.add(type)) {
                    dec("collection_bag_$type")
                }
            }
        }

        objectOperate("Convert", "collector_converter") {
            convert(this)
        }
    }

    /**
     * @return the egg if it's to go in the inventory
     */
    private fun take(player: Player, item: FloorItem): String? {
        val wave = player.penanceWave ?: return null
        if (wave.role(player) != "collector") {
            player.message("Only the Collector can pick up penance eggs.") // https://youtu.be/6r_1oR4SFFY?t=159
            return null
        }
        if (item.id != wave.calls["collector"]) {
            // "The egg will explode and hit for 50 life points if the player picks up the wrong-coloured egg"
            explode(player, wave, item)
            return null
        }
        val held = BarbarianAssault.EGG_TYPES.sumOf { player.bag(it) }
        if (held >= CAPACITY[player.assaultLevel("collector") - 1]) {
            if (player.inventory.isFull()) {
                // "If you try to collect eggs with a full inventory, they just explode"
                // https://web.archive.org/web/20100315132758/http://www.tip.it/runescape/?page=barbarian_assault.htm
                explode(player, wave, item)
                return null
            }
            return item.id
        }
        if (FloorItems.remove(item)) {
            player.inc("collection_bag_${item.id}")
            player.sound("pick_2")
            player.message("You put the egg in the bag.") // https://youtu.be/EgpCfOAtDVY?t=357
            wave.score(player, "eggs_collected")
        }
        return null
    }

    private fun explode(player: Player, wave: PenanceWave, item: FloorItem) {
        if (!FloorItems.remove(item)) {
            return
        }
        wave.score(player, "eggs_exploded")
        areaGfx("explosive_egg_impact", item.tile)
        areaSound("penance_egg_explode", item.tile)
        player.damage(EXPLOSION)
        player.message("The egg exploded.") // https://youtu.be/EgpCfOAtDVY?t=363
    }

    /**
     * "A green egg will be converted to a red egg and a blue egg will be converted to a green egg", nothing at level one
     * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
     */
    private fun convert(player: Player) {
        val wave = player.penanceWave ?: return
        // TODO proper messages
        if (wave.role(player) != "collector") {
            player.message("Only the Collector can use that.")
            return
        }
        val level = player.assaultLevel("collector")
        if (level == 1) {
            player.message("You need to be at least a level 2 Collector to convert eggs.")
            return
        }
        val inventory = player.inventory
        var eggs = 0
        for (slot in inventory.indices) {
            val egg = inventory[slot].id
            val converted = when (egg) {
                "blue_egg" -> "green_egg"
                "green_egg" -> "red_egg"
                else -> continue
            }
            eggs++
            if (random.nextInt(100) < CONVERSION[level - 1]) {
                inventory.replace(slot, egg, converted)
            } else {
                // "The egg destruction method works best at level 2"
                inventory.clear(slot)
            }
        }
        if (eggs == 0) {
            player.message("You don't have any eggs which can be converted.")
            return
        }
        player.anim("item_machine_use")
        player.sound("item_machine_use")
    }

    private fun Player.bag(type: String): Int = get("collection_bag_$type", 0)

    companion object {
        private const val EXPLOSION = 50

        // https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Level_Upgrade
        private val CAPACITY = intArrayOf(2, 4, 6, 7, 8)

        // The manual has 70% to 100%, but the blackboards show 40% and 60%: https://youtu.be/ZO24XDasD1w?t=185,
        // https://youtu.be/sUtUvVA_Ugw?t=507. The others: https://oldschool.runescape.wiki/w/Barbarian_Assault#Level_Upgrades
        private val CONVERSION = intArrayOf(0, 25, 40, 60, 85)

        /**
         * Two of each colour around where it died, or where it died if there's something in the way
         */
        fun drop(npc: NPC) {
            val rows = Tables.get("penance_eggs").rows().random(random).stringList("rows")
            for ((y, row) in rows.withIndex()) {
                for ((x, colour) in row.withIndex()) {
                    val egg = when (colour) {
                        'R' -> "red_egg"
                        'G' -> "green_egg"
                        'B' -> "blue_egg"
                        else -> continue
                    }
                    val tile = npc.tile.add(x - 1, 1 - y)
                    val blocked = Collisions.check(tile, CollisionFlag.FLOOR or CollisionFlag.OBJECT)
                    FloorItems.add(if (blocked) npc.tile else tile, egg)
                }
            }
        }
    }
}
