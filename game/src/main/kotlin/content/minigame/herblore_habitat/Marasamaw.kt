package content.minigame.herblore_habitat

import content.minigame.herblore_habitat.JadinkoAttraction.Companion.hideJadinko
import content.skill.hunter.Traps
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.DefaultMode
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add

/**
 * Jadinkos are shared by everyone in the habitat but look different to each player, so a trap
 * only ever interests the ones its owner has attracted.
 * https://runescape.wiki/w/Marasamaw_plant?oldid=3819112
 */
class Marasamaw(val drops: DropTables) : Script {

    init {
        itemOption("Lay", "marasamaw_plant") {
            lay(null)
        }

        floorItemOperate("Lay") { (item) ->
            if (item.id == "marasamaw_plant") {
                lay(item)
            }
        }

        objectOperate("Pick", "marasamaw_plant,marasamaw_plant_wilted_*") { (target) ->
            pick(target, null)
        }

        objectOperate("Check", "marasamaw_plant_*") { (target) ->
            pick(target, Rows.getOrNull("jadinkos.${target.id.substringAfterLast("_")}") ?: return@objectOperate)
        }

        objectOperate("Investigate", "marasamaw_plant") { (target) ->
            Traps.investigate(this, NPCs.findOrNull(target.tile, "marasamaw_trap_npc") ?: return@objectOperate)
        }

        itemOnObjectOperate("*", "marasamaw_plant") {
            when (it.item.id) {
                "unlit_torch" -> message("I should light the torch before using it to smoke the trap.")
                "lit_torch" -> Traps.smoke(this, "marasamaw_plant", it.target.tile)
                "withered_vine" -> bait(it.target)
                else -> noInterest()
            }
        }

        huntNPC("marasamaw_plant") { target ->
            lure(target)
        }

        npcDespawn("marasamaw_trap_npc") {
            // https://youtu.be/QYKl41457hU?t=350
            Traps.despawn(this, "marasamaw_plant", "The marasamaw plant trap has wilted.")
        }
    }

    private suspend fun Player.lay(floorItem: FloorItem?) {
        if (tile !in Areas["herblore_habitat"]) {
            message("You can't lay a trap here.", ChatType.Filter)
            return
        }
        Traps.lay(this, "marasamaw_plant", "lay_box_trap", floorItem)
    }

    private fun Player.bait(trap: GameObject) {
        val npc = NPCs.findOrNull(trap.tile, "marasamaw_trap_npc")
        if (npc == null || npc["owner", ""] != accountName) {
            message("This isn't your trap.")
            return
        }
        if (npc.contains("bait")) {
            message("You've already baited this trap.")
            return
        }
        if (!inventory.remove("withered_vine")) {
            return
        }
        anim("lay_trap_small")
        sound("drop_item", delay = 25)
        npc["bait"] = "withered_vine"
        message("You bait the trap with withered vine.")
    }

    private suspend fun NPC.lure(jadinko: NPC) {
        if (contains("sprung") || jadinko["lured", false]) {
            return
        }
        val account: String = get("owner") ?: return
        val player = Players.findByAccount(account) ?: return
        val row = species(jadinko, player) ?: return
        if (!player.has(Skill.Hunter, row.int("level"))) {
            return
        }
        set("sprung", true)
        jadinko["lured"] = true
        jadinko.walkToDelay(tile)
        jadinko.walkOverDelay(tile)
        // The player may have stopped attracting it on the way
        if (jadinko.tile != tile || species(jadinko, player)?.rowId != row.rowId) {
            clear("sprung")
            release(jadinko)
            return
        }
        despawn(100)
        val trap = GameObjects.getLayer(tile, ObjectLayer.GROUND)
        if (trap == null) {
            release(jadinko)
            return
        }
        val success = Level.success(player.levels.get(Skill.Hunter), Traps.chance(this, row))
        jadinko.anim("jadinko_trapped")
        val catching = if (success) trap.replace(row.obj("catching_obj")) else trap
        jadinko.delay(1)
        release(jadinko)
        if (!success) {
            catching.replace(row.obj("wilted_obj"))
            return
        }
        clear("bait")
        // Whoever else can see it finds another back where this one came from
        jadinko.tele(jadinko["spawn_tile", jadinko.tile])
        hideJadinko(player, jadinko)
        catching.replace(row.obj("caught_obj"))
        areaSound("box_trap_catch", tile)
    }

    private fun release(jadinko: NPC) {
        jadinko.clear("lured")
        jadinko.mode = DefaultMode.get(jadinko) ?: EmptyMode
    }

    private fun species(jadinko: NPC, player: Player): RowDefinition? = Rows.getOrNull("jadinkos.${jadinko.def(player).stringId.removeSuffix("_jadinko")}")

    private suspend fun Player.pick(target: GameObject, jadinko: RowDefinition?) {
        val npc = NPCs.findOrNull(target.tile, "marasamaw_trap_npc")
        if (npc == null || npc["owner", ""] != accountName) {
            message("This is not your trap.")
            return
        }
        anim("take_trap")
        sound("trap_dismantle", delay = 25)
        delay(2)
        if (GameObjects.getLayer(target.tile, ObjectLayer.GROUND)?.id != target.id) {
            return
        }
        val bait: String? = npc["bait"]
        val seeds = if (jadinko == null) emptyList() else drops.getValue(jadinko.string("seeds")).roll(player = this).map { it.toItem() }.filter { it.isNotEmpty() }
        val added = inventory.transaction {
            add("marasamaw_plant")
            if (jadinko != null) {
                add(jadinko.item("vine"))
            } else if (bait != null) {
                add(bait)
            }
            for (seed in seeds) {
                add(seed.id, seed.amount)
            }
        }
        if (!added) {
            message("You don't have enough inventory space.")
            return
        }
        dec("trap_count")
        NPCs.remove(npc)
        GameObjects.remove(target)
        if (jadinko == null) {
            message("You dismantle the trap.", ChatType.Filter)
            return
        }
        exp(Skill.Hunter, jadinko.int("xp") / 10.0)
        message("You've caught a ${jadinko.rowId} jadinko!", ChatType.Filter) // TODO proper message
        recordJadinko(jadinko.rowId)
    }
}
