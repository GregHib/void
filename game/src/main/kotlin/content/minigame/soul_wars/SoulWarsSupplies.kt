package content.minigame.soul_wars

import content.entity.combat.underAttack
import content.entity.effect.toxin.curePoison
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.type.intEntry
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.addToLimit
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Bandages, barricades and explosive potions from the tables in each base's supply area
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWarsSupplies : Script {
    /**
     * The tick each tile was last given a barricade and by which team, as npcs only appear at the end of the tick
     */
    private val placed = mutableMapOf<Tile, Pair<Int, String>>()

    init {
        objectOperate("Take-from", "soul_wars_bandage_table_*") {
            takeBandages(1)
        }

        objectOperate("Take-x", "soul_wars_bandage_table_*") {
            takeBandages(intEntry("How many bandages would you like?").coerceAtLeast(1))
        }

        objectOperate("Take-from", "soul_wars_potion_table_*") {
            take("explosive_potion_soul_wars", 1, "the potion")
        }

        objectOperate("Take-x", "soul_wars_potion_table_*") {
            take("explosive_potion_soul_wars", intEntry("How many explosive potions would you like?").coerceAtLeast(1), "the potions") // https://youtu.be/USlZJ04IlCE?t=466
        }

        objectOperate("Take-from", "soul_wars_barricade_table_*") {
            if (inventory.contains("barricade_soul_wars")) {
                message("You can only carry one barricade at a time.") // https://youtu.be/XRZ7b1KusXE?t=47
                return@objectOperate
            }
            take("barricade_soul_wars", 1, "the barricade")
        }

        consumable("bandages_soul_wars") {
            SoulWars.team(this) != null
        }

        consumed("bandages_soul_wars") { _, _ ->
            bandage(this)
        }

        itemOnPlayerOperate("bandages_soul_wars") { (target, _, item, slot) ->
            heal(target, item.id, slot)
        }

        itemOnPlayerOperate("bones_soul_wars,soul_fragment,barricade_soul_wars,explosive_potion_soul_wars") { (target, _, item, slot) ->
            give(target, item.id, slot, item.amount)
        }

        itemOption("Set-up", "barricade_soul_wars") {
            setUp()
        }

        itemOnNPCOperate("explosive_potion_soul_wars", "soul_wars_barricade_*") { (target, _, slot) ->
            explode(target, slot)
        }
    }

    private suspend fun Player.heal(target: Player, item: String, slot: Int) {
        val team = SoulWars.team(this) ?: return
        if (SoulWars.team(target) != team) {
            message("You don't want to be healing your enemies!") // TODO proper message
            return
        }
        if (target.levels.get(Skill.Constitution) >= target.levels.getMax(Skill.Constitution)) {
            // https://youtu.be/x1894rQtr4s?t=54
            message("That player does not currently need bandaging.")
            return
        }
        anim("human_lockedchest")
        delay(3)
        if (!inventory.remove(slot, item)) {
            return
        }
        SoulWarsActivity.add(this, BANDAGE_ACTIVITY)
        bandage(target)
        // https://youtu.be/DCvtvyO-UrE?t=161
        target.message("Your team mate used a bandage to heal you.")
    }

    /**
     * Barricades can't go in a graveyard or beside an avatar
     */
    private fun Player.setUp() {
        val team = SoulWars.team(this) ?: return
        placed.values.removeIf { it.first != GameLoop.tick }
        val blocked = SoulWars.sheltered(this) || tile in Areas["soul_wars_blue_avatar"] || tile in Areas["soul_wars_red_avatar"]
        if (blocked || GameObjects.getLayer(tile, ObjectLayer.GROUND) != null || NPCs.at(tile).any { it.id.startsWith("soul_wars_barricade_") } || tile in placed) {
            message("You can't set up a barricade here.")
            return
        }
        val standing = NPCs.count { it.id == "soul_wars_barricade_$team" && !it.dead }
        if (standing + placed.values.count { it.second == team } >= TEAM_BARRICADES) {
            message("Your team has already set up $TEAM_BARRICADES barricades.") // TODO proper message
            return
        }
        if (!inventory.remove("barricade_soul_wars")) {
            return
        }
        placed[tile] = GameLoop.tick to team
        anim("castle_wars_barricade_setup")
        NPCs.add("soul_wars_barricade_$team", tile)
    }

    private fun Player.explode(barricade: NPC, slot: Int) {
        if (!NPCs.remove(barricade)) {
            return
        }
        inventory.remove(slot, "explosive_potion_soul_wars")
        areaGfx("fire_wave_impact", barricade.tile, height = 90)
        SoulWarsActivity.add(this, EXPLODE_ACTIVITY)
    }

    private suspend fun Player.takeBandages(amount: Int) {
        if (underAttack) {
            // https://youtu.be/dscb8bcKZd8?t=326
            message("You're a little busy to be taking bandages right now.")
            return
        }
        take("bandages_soul_wars", amount, "the bandages")
    }

    private suspend fun Player.take(item: String, amount: Int, name: String) {
        if (SoulWars.team(this) == null) {
            return
        }
        if (inventory.isFull()) {
            // https://youtu.be/DCvtvyO-UrE?t=439
            message("You do not have enough space in your inventory to take $name.")
            return
        }
        inventory.addToLimit(item, amount)
    }

    /**
     * "Heal 10% of life points, restore 50% run energy, cure poison" https://runescape.wiki/w/Bandages?oldid=4226019
     */
    private fun bandage(target: Player) {
        target.levels.restore(Skill.Constitution, multiplier = 0.1)
        target.runEnergy = (target.runEnergy + MAX_RUN_ENERGY / 2).coerceAtMost(MAX_RUN_ENERGY)
        target.curePoison()
    }

    /**
     * Bones, barricades, fragments and explosives can be handed to a teammate by using the item on them
     */
    private fun Player.give(target: Player, item: String, slot: Int, amount: Int) {
        val team = SoulWars.team(this) ?: return
        if (SoulWars.team(target) != team) {
            return
        }
        if (item == "barricade_soul_wars" && target.inventory.contains(item)) {
            message("They are already carrying a barricade.") // TODO proper message
            return
        }
        if (target.inventory.isFull() && !(item == "soul_fragment" && target.inventory.contains(item))) {
            message("They don't have enough room to take that.") // TODO proper message
            return
        }
        if (!inventory.remove(slot, item, amount)) {
            return
        }
        target.inventory.add(item, amount)
        // https://youtu.be/40eRyuccoF4?t=2
        when {
            item != "soul_fragment" -> return
            amount == 1 -> target.message("Your team mate gave you a soul fragment.")
            else -> target.message("Your team mate gave you some soul fragments.")
        }
    }

    companion object {
        private const val TEAM_BARRICADES = 10
        private const val BANDAGE_ACTIVITY = 500 // "Formerly restored about half the bar"
        private const val EXPLODE_ACTIVITY = 100 // Guessed
    }
}
