package content.skill.dungeoneering.puzzle

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.Patrol
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.random

/**
 * Burn consecrated herbs to banish a poltergeist and open the sarcophagus it guards
 */
class Poltergeist : Script {

    init {
        npcDefaultMode("poltergeist_dungeoneering") {
            patrol(this)
        }

        objectOperate("Read", "ghost_with_key_coffin_*") { (target) ->
            read(target)
        }

        objectOperate("Harvest", "ghost_with_key_farming_resource_*") { (target) ->
            harvest(target)
        }

        itemOption("Consecrate", HERB_IDS) { (item, slot) ->
            if (inventory.replace(slot, item.id, "consecrated_herb")) {
                message("You consecrate the herbs.")
            }
        }

        objectOperate("Inspect", "ghost_with_key_burner_*") { (target) ->
            fill(target)
        }

        itemOnObjectOperate("consecrated_herb", "ghost_with_key_burner_*") { (target) ->
            fill(target)
        }

        itemOnObjectOperate(HERB_IDS, "ghost_with_key_burner_*") { (target) ->
            if (unfilled(target)) {
                message("Those herbs aren't suitable for burning. They need to be consecrated first.")
            }
        }

        objectOperate("Light", "ghost_with_key_burner_herb_*") { (target) ->
            light(target)
        }

        objectOperate("Open", "ghost_with_key_coffin_*") { (target) ->
            open(target)
        }
    }

    private fun patrol(npc: NPC): Patrol? {
        val dungeon = npc.dungeonMap ?: return null
        val room = dungeon.room(npc.tile) ?: return null
        val waypoints = path.map { (x, y) -> dungeon.tile(room, x, y) to 0 }
        return Patrol(npc, waypoints, noCollision = true, resume = true)
    }

    private suspend fun Player.read(coffin: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(coffin.tile) ?: return
        val herb = herbs.getOrNull(room.state) ?: return
        val inscription = "The inscription reads: 'Here lies Leif, posthumously honoured with the<br>discovery of $herb.'"
        message(inscription.replace("<br>", " "))
        statement(inscription)
    }

    private suspend fun Player.harvest(patch: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(patch.tile) ?: return
        val herb = chooseHerb() ?: return
        if (herb != herbs.getOrNull(room.state)) {
            prick(herb)
            return
        }
        message("With great care, you start to pick clumps of the herb.")
        anim("take")
        // TODO unknown amount of herbs picked
        while (inventory.count(herb) < MAX_HERBS) {
            delay(2)
            if (!inventory.add(herb)) {
                break
            }
        }
    }

    /**
     * TODO RS3 used a single 6 option menu
     */
    private suspend fun Player.chooseHerb(): String? {
        var start = 0
        while (true) {
            val page = herbs.drop(start).take(HERBS_PER_PAGE)
            val lines = page.map { herb -> herb.replaceFirstChar { it.uppercase() } } + if (start == 0) "More..." else "Back..."
            val index = choice(lines, "Which herb would you like to harvest?") // TODO proper message
            if (index != lines.size) {
                return page.getOrNull(index - 1)
            }
            start = if (start == 0) HERBS_PER_PAGE else 0
        }
    }

    private fun Player.prick(herb: String) {
        anim("puzzle_shock")
        puzzleDamage(2..4)
        when (herb) {
            "parslay" -> message("The herb cuts into your palm and checks its enchanted gem.")
            "corianger" -> message("The fierce little herb bites your hand.")
            else -> message("The fierce little herb bites your hand.") // TODO proper message
        }
    }

    private fun Player.unfilled(burner: GameObject): Boolean {
        val dungeon = dungeonMap ?: return false
        return burner.id == "ghost_with_key_burner_${dungeon.theme}"
    }

    private fun Player.fill(burner: GameObject) {
        val dungeon = dungeonMap ?: return
        if (!unfilled(burner) || GameObjects.findOrNull(burner.tile, burner.id) == null) {
            return
        }
        if (!inventory.remove("consecrated_herb")) {
            message("You don't have anything suitable for burning in the censer.")
            return
        }
        message("You pile the herbs into the censer.")
        burner.replace("ghost_with_key_burner_herb_${dungeon.theme}")
    }

    private suspend fun Player.light(burner: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(burner.tile) ?: return
        anim("light_fire")
        delay(2) // TODO proper delay
        if (GameObjects.findOrNull(burner.tile, burner.id) == null) {
            return
        }
        burner.replace("ghost_with_key_burner_lit_${dungeon.theme}")
        if (allLit(dungeon, room)) {
            for (poltergeist in room.npcs(dungeon, "poltergeist_dungeoneering")) {
                NPCs.remove(poltergeist)
            }
        }
    }

    private fun allLit(dungeon: DungeonMap, room: DungeonRoom) = room.objects(dungeon, "ghost_with_key_burner_${dungeon.theme}", "ghost_with_key_burner_herb_").isEmpty()

    private fun Player.open(coffin: GameObject) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(coffin.tile) ?: return
        if (room.solved || coffin.id != "ghost_with_key_coffin_${dungeon.theme}" || GameObjects.findOrNull(coffin.tile, coffin.id) == null) {
            return
        }
        if (!allLit(dungeon, room)) {
            message("It's impossible to concentrate on opening the sarcophagus with the poltergeist disrupting you.")
            return
        }
        message("You successfully open the sarcophagus.")
        coffin.replace("ghost_with_key_coffin_done_${dungeon.theme}")
        dungeon.queue(room, "poltergeist", 1) {
            room.solve(dungeon, "You hear a clunk as the doors unlock.")
        }
    }

    private val herbs = HERB_IDS.split(",")

    private val path = listOf(10 to 10, 10 to 5, 5 to 5, 5 to 10)

    companion object {
        private const val HERB_IDS = "corianger,explosemary,parslay,cardamaim,papreaper,slaughtercress"
        private const val HERBS_PER_PAGE = 4
        private const val MAX_HERBS = 4

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            room.state = random.nextInt(HERB_IDS.split(",").size)
            val poltergeist = NPCs.add("poltergeist_dungeoneering", dungeon.tile(room, 10, 10))
            poltergeist["dungeon"] = dungeon
        }
    }
}
