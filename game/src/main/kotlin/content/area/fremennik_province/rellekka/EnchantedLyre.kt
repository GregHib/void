package content.area.fremennik_province.rellekka

import content.area.wilderness.wildernessLevel
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import content.skill.magic.book.modern.teleBlocked
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class EnchantedLyre : Script {

    /**
     * Teleports gained from offering a fish at the altar without Fremennik sea boots
     * https://runescape.wiki/w/Enchanted_lyre?oldid=3790435
     */
    private val offerings = linkedMapOf(
        "raw_shark" to 2,
        "raw_manta_ray" to 3,
        "raw_sea_turtle" to 4,
        "raw_bass" to 2,
    )

    private val today: Int
        get() = TimeUnit.SECONDS.toDays(epochSeconds().toLong()).toInt()

    init {
        itemOption("Play", "lyre") {
            player<Confused>("I really wouldn't know where to begin playing anything on this...")
        }

        itemOption("Play", "enchanted_lyre") {
            message("Your lyre is out of charges. You can enchant it again at the Fossegrimen's altar near Rellekka.") // TODO proper message
        }

        itemOption("Play", "enchanted_lyre_#") {
            teleport(it.item.id)
        }

        teleportTakeOff("lyre") {
            if (teleBlocked) {
                message("A magical force has stopped you from teleporting.") // TODO proper message
                return@teleportTakeOff false
            }
            if (wildernessLevel > 20) {
                message("You can't teleport above level 20 wilderness.") // TODO proper message
                return@teleportTakeOff false
            }
            true
        }

        teleportRemoveItems("lyre") { lyre ->
            if (lyre == FREE_TELEPORT) {
                set("lyre_free_teleport_day", today)
                return@teleportRemoveItems true
            }
            if (!inventory.discharge(this, inventory.indexOf(lyre))) {
                return@teleportRemoveItems false
            }
            if (lyre == "enchanted_lyre_1") {
                // https://runescape.wiki/w/Transcript:Enchanted_lyre
                message("You have used up all your charges, you can enchant the lyre again at the Fossegrimen altar in Rellekka.")
            }
            true
        }

        itemOnObjectOperate(offerings.keys.joinToString(","), "strange_altar") {
            if (questCompleted("fremennik_trials") && NPCs.findOrNull(tile.regionLevel, "fossegrimen") == null) {
                // TODO exact spawn tile and duration are unverified
                NPCs.add("fossegrimen", Tile(2626, 3596), ticks = TimeUnit.SECONDS.toTicks(12)).face(this)
            }
            val bonus = if (hasSeaBoots()) 2 else 0
            offer(it.item.id, offerings.getValue(it.item.id) + bonus)
        }

        itemOption("Operate", "fremennik_sea_boots_1") {
            contactFossegrimen()
        }

        itemOption("Operate", FREE_TELEPORT_BOOTS) {
            choice {
                option("Contact the Fossegrimen") {
                    contactFossegrimen()
                }
                option("Free lyre teleport") {
                    freeTeleport()
                }
            }
        }

        itemOption("Contact the Fossegrimen", "fremennik_sea_boots_#", "worn_equipment") {
            contactFossegrimen()
        }

        itemOption("Free lyre teleport", FREE_TELEPORT_BOOTS, "worn_equipment") {
            freeTeleport()
        }
    }

    private fun Player.hasSeaBoots() = (1..4).any { carriesItem("fremennik_sea_boots_$it") }

    private fun Player.teleport(type: String) {
        if (delayed) {
            return
        }
        if (!questCompleted("fremennik_trials")) {
            message("You must have completed The Fremennik Trials to play this.") // TODO proper message
            return
        }
        val destination: String = get("lyre_destination", "rellekka")
        val tile = Areas["${destination}_lyre_teleport"].random(this) ?: return
        // TODO find the melody sound, 2011 had a different one for Waterbirth Island
        Teleport.teleport(this, tile, "lyre", spell = type)
    }

    /**
     * Once a day, uses no charges but an enchanted lyre still has to be carried
     * https://runescape.wiki/w/Fremennik_sea_boots_2?oldid=3624782
     */
    private fun Player.freeTeleport() {
        // TODO proper messages
        if (inventory.items.none { it.id.startsWith("enchanted_lyre") }) {
            message("You need to have an enchanted lyre with you to do that.")
            return
        }
        if (get("lyre_free_teleport_day", -1) == today) {
            message("You have already used your free lyre teleport today.")
            return
        }
        teleport(FREE_TELEPORT)
    }

    /**
     * Offerings made from afar give one less charge than normal
     */
    private suspend fun Player.contactFossegrimen() {
        val fish = offerings.keys.firstOrNull { inventory.contains(it) }
        if (fish == null) {
            message("You need a raw shark, raw manta ray or raw sea turtle to offer to the Fossegrimen.") // TODO proper message
            return
        }
        offer(fish, offerings.getValue(fish) - 1)
    }

    private suspend fun Player.offer(fish: String, charges: Int) {
        if (!questCompleted("fremennik_trials")) {
            message("The Fossegrimen is unresponsive.") // TODO proper message
            return
        }
        val slot = inventory.items.indexOfFirst { it.id == "lyre" || it.id == "enchanted_lyre" }
        if (slot == -1) {
            // https://oldschool.runescape.wiki/w/Transcript:Fossegrimen
            npc<Neutral>("fossegrimen", "You do not have a lyre with you that I can enchant. It must have been strung, but it cannot bear any existing enchantment.")
            return
        }
        val lyre = inventory[slot].id
        if (fish == "raw_bass" && !charmFossegrimen()) {
            return
        }
        val success = inventory.transaction {
            remove(fish)
            replace(slot, lyre, "enchanted_lyre_$charges")
        }
        if (!success) {
            return
        }
        if (fish == "raw_bass") {
            set("you_know_you_want_it_task", true)
        }
        message("Your lyre is now enchanted. You can use it to teleport to Rellekka.")
        message("When the enchantment wears off you will need to re-enchant it.")
        npc<Happy>("fossegrimen", "I offer you this enchantment for your worthy offering.")
    }

    /**
     * https://runescape.wiki/w/Transcript:Fossegrimen
     */
    private suspend fun Player.charmFossegrimen(): Boolean {
        npc<Neutral>("fossegrimen", "A raw bass? You should know that is not a worthy offering, outlander.")
        var charmed = false
        if (equipped(EquipSlot.Ring).id.startsWith("ring_of_charos_a")) {
            choice {
                option<Sad>("Yes, you're right - I'll find something more worthy of you.")
                option("[Charm] That's not a bass, it's just a very small shark.") {
                    player<Happy>("That's not a bass, it's just a very small shark.")
                    npc<Neutral>("fossegrimen", "That is a very small shark indeed, outlander. Small, but worthy.")
                    charmed = true
                }
            }
        } else {
            player<Sad>("Yes, you're right - I'll find something more worthy of you.")
        }
        return charmed
    }

    private companion object {
        const val FREE_TELEPORT = "free_teleport"
        const val FREE_TELEPORT_BOOTS = "fremennik_sea_boots_2,fremennik_sea_boots_3,fremennik_sea_boots_4"
    }
}
