package content.skill.construction

import content.activity.shooting_star.ShootingStarHandler
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.skill.construction.House.Companion.houseOwner
import content.skill.construction.House.Companion.inOwnHouse
import content.skill.magic.spell.SpellRunes
import content.skill.magic.spell.SpellRunes.removeItems
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Study furniture: lecterns for making magic tablets, charts, telescopes for spotting shooting stars and the statue plinth.
 */
class HouseStudy : Script {
    init {
        val lecterns = "oak_lectern,eagle_lectern,demon_lectern,teak_eagle_lectern,teak_demon_lectern,mahogany_eagle_lectern,mahogany_demon_lectern"
        objectOperate("Study", lecterns) { (target) ->
            set("house_lectern", target.id)
            set("house_lectern_tier", lecterns.split(",").indexOf(target.id) + 1)
            anim("study_lectern")
            open("teleport_tablets")
        }

        val elements = listOf("air", "water", "earth", "fire")
        val staves = StaffType.entries.flatMap { type -> elements.map { type.id(it) } }.joinToString(",")
        itemOnObjectOperate(staves, "crystal_of_power") { (_, item, slot) ->
            val (type, element) = StaffType.entries.firstNotNullOfOrNull { type ->
                elements.firstOrNull { type.id(it) == item.id }?.let { type to it }
            } ?: return@itemOnObjectOperate
            choice("Change to which element?") {
                for (new in elements) {
                    if (new != element) {
                        option(new.replaceFirstChar { it.uppercase() }) {
                            changeElement(slot, item.id, type.id(new), "${new}_rune", type.cost)
                        }
                    }
                }
            }
        }

        interfaceClosed("teleport_tablets") {
            clear("house_lectern")
            clear("house_lectern_tier")
        }

        interfaceOption("Close", "teleport_tablets:close") {
            closeMenu()
        }

        interfaceOption(id = "teleport_tablets:*") {
            val lectern: String = get("house_lectern") ?: return@interfaceOption
            val tablet = it.component
            val amount = when (it.option) {
                "Make" -> 1
                "Make-5" -> 5
                "Make-10" -> 10
                "Make-X" -> intEntry("Enter amount:")
                "Make-All" -> inventory.count("soft_clay")
                else -> return@interfaceOption
            }
            closeMenu()
            if (tablet !in Tables.itemList("house_lecterns.$lectern.tablets")) {
                message("You can't make that tablet on this lectern.") // TODO proper message
                return@interfaceOption
            }
            if (!questCompleted("plague_city") && tablet == "ardougne_teleport") {
                message("You need to have completed Plague City quest to create this tablet.") // TODO proper message
                return@interfaceOption
            }
            if (!questCompleted("watchtower") && tablet == "watchtower_teleport") {
                message("You need to have completed Watchtower quest to create this tablet.") // TODO proper message
                return@interfaceOption
            }
            makeTablets(tablet, Tables.int("house_lecterns.$lectern.ticks"), amount)
        }

        objectOperate("Study", "alchemical_chart,astronomical_chart,infernal_chart") {
            anim("human_study_ready")
            walkTrigger { clearAnim() }
        }

        objectOperate("Observe", "wooden_telescope,teak_telescope,mahogany_telescope") { (target) ->
            observe(target)
        }

        // Replica pieces are rewards from Shattered Heart
        objectOperate("Check", "dahmaroc_statue_*") {
            val pairs = (houseOwner() ?: return@objectOperate)["dahmaroc_statue", 0]
            message(if (pairs == 0) "No replica statue pieces have been added to the plinth." else "$pairs of $STATUE_PAIRS pairs of replica statue pieces have been added to the statue.") // TODO proper messages
        }

        itemOnObjectOperate("replica_statue_piece*", "dahmaroc_statue_*") { (target, item) ->
            addStatuePieces(target, item)
        }
    }

    /**
     * Adds a pair of replica pieces to the statue, pairs are given out and added in order
     */
    private suspend fun Player.addStatuePieces(statue: GameObject, item: Item) {
        if (!inOwnHouse()) {
            message("You can only add pieces to your own statue.") // TODO proper message
            return
        }
        val pairs = get("dahmaroc_statue", 0)
        val first = ItemDefinitions.get("replica_statue_piece_agility").id
        val pair = (item.def.id - first) / 2
        if (pair != pairs) {
            message(if (pair < pairs) "You've already added those pieces to the statue." else "You need to add the other pieces first.") // TODO proper messages
            return
        }
        inventory.transaction {
            remove(ItemDefinitions.get(first + pair * 2).stringId)
            remove(ItemDefinitions.get(first + pair * 2 + 1).stringId)
        }
        if (inventory.transaction.error != TransactionError.None) {
            message("You need both halves of a pair to add them to the statue.") // TODO proper message
            return
        }
        anim("construction_build")
        set("dahmaroc_statue", pairs + 1)
        statue.replace("dahmaroc_statue_${pairs + 1}")
        // https://youtu.be/NU0SQKrqsVQ?t=18
        message("You add a section to the statue.")
        if (pairs + 1 == STATUE_PAIRS) {
            statement("Congratulations! You have completed your own statue of Dahmaroc!")
            statement("If you remove the statue from your study you will need to collect the pieces again, one by one, by completing the statue in Varrock Museum. Removing the study room from your house will not demolish the statue, though. To replace it, you will simply need to obtain a new plinth from the archaeologists.")
        }
    }

    /**
     * Swaps the element of the staff in [slot] for [cost] runes of the new element, combination staves can't be changed
     */
    private suspend fun Player.changeElement(slot: Int, old: String, new: String, rune: String, cost: Int) {
        inventory.transaction {
            if (cost > 0) {
                remove(rune, cost)
            }
            replace(slot, old, new)
        }
//        statement("That crystal ball can only change ordinary staffs.")
        when (inventory.transaction.error) {
            TransactionError.None -> {
                val type = if (new.startsWith("mystic")) {
                    "_mystic"
                } else if (new.endsWith("battlestaff")) {
                    "_battlestaff"
                } else {
                    ""
                }
                anim("crystal_ball1_${element(old)}$type")
                message(
                    "The staff feels very ${
                        when (element(new)) {
                            "earth" -> "heavy"
                            "water" -> "damp"
                            "air" -> "light"
                            else -> "hot"
                        }
                    } for a moment.",
                    ChatType.Filter,
                )
                delay(1)
                anim("crystal_ball2_${element(new)}$type")
            }
            is TransactionError.Deficient -> message("You need $cost ${ItemDefinitions.get(rune).name.lowercase()}s to change that staff.") // TODO proper message
            else -> {}
        }
    }

    private fun element(id: String) = id.replace("_staff", "").replace("mystic_", "").replace("_battlestaff", "").replace("staff_of_", "")

    /**
     * Makes [amount] of [tablet] from soft clay and the runes for its spell, one every [ticks]
     */
    private fun Player.makeTablets(tablet: String, ticks: Int, amount: Int) {
        if (amount <= 0) {
            return
        }
        val spell = Tables.string("house_tablets.$tablet.spell")
        val level = SpellRunes.magicLevel("modern_spellbook", spell) ?: return
        if (!has(Skill.Magic, level, message = true)) {
            return
        }
        if (!inventory.contains("soft_clay")) {
            message("You need some soft clay to use this lectern.")
            return
        }
        val runes = SpellRunes.requiredItems("modern_spellbook", spell)?.toMutableMap() ?: return
        inventory.transaction {
            remove("soft_clay")
            removeItems(this@makeTablets, runes, spell)
            add(tablet)
        }
        if (inventory.transaction.error != TransactionError.None) {
            return
        }
        anim("make_tablet")
        exp(Skill.Magic, Tables.int("house_tablets.$tablet.xp") / 10.0)
        weakQueue("make_tablets", ticks) {
            makeTablets(tablet, ticks, amount - 1)
        }
    }

    /**
     * Shows roughly when and where the next shooting star will land, more accurately with better [telescope]s
     * https://runescape.wiki/w/Telescope
     */
    private suspend fun Player.observe(telescope: GameObject) {
        val location = ShootingStarHandler.nextLocation
        if (location == null) {
            // https://rsprox.net/download/2804
            statement("You look through the telescope, but you don't see anything interesting.")
            return
        }
        val window = when (telescope.id) {
            "wooden_telescope" -> 24
            "teak_telescope" -> 9
            else -> 2
        }
        val minutes = ((ShootingStarHandler.nextStarTick - GameLoop.tick) / TimeUnit.MINUTES.toTicks(1)).coerceAtLeast(0)
        val earliest = (minutes - random.nextInt(window + 1)).coerceAtLeast(0)
        anim("telescope_observe")
        telescope.anim("telescope_observe_object")
        open("star_telescope_meteor")
        statement("You see a shooting star! The star looks like it will land in ${location.region} in the next $earliest to ${earliest + window} minutes.")
        close("star_telescope_meteor")
    }

    companion object {
        private const val STATUE_PAIRS = 15
    }

    private enum class StaffType(val cost: Int, val id: (String) -> String) {
        Basic(0, { "staff_of_$it" }),
        Battle(100, { "${it}_battlestaff" }),
        Mystic(1000, { "mystic_${it}_staff" }),
    }
}
