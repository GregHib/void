package content.minigame.blast_furnace

import content.skill.smithing.Furnace
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Smelts everyone's ore with half the usual coal while players work the pedals, pump and stove.
 *
 * The foreman is the furnace's controller: his timer runs the machinery and he holds how much coke is
 * in the stove and how hot the furnace is. Timings are from https://rsprox.net/ recording 1757.
 */
class BlastFurnace : Script {

    private val bars = listOf("bronze_bar", "steel_bar", "iron_bar", "silver_bar", "gold_bar", "mithril_bar", "adamant_bar", "rune_bar")

    init {
        npcSpawn("blast_furnace_foreman") {
            softTimers.start("blast_furnace")
        }

        npcTimerStart("blast_furnace") { 1 }

        npcTimerTick("blast_furnace") {
            val area = Areas["blast_furnace"]
            val players = Players.filter { it.tile in area }
            val pedalling = players.any { it.hasClock("blast_furnace_pedalling") }
            val pumping = players.any { it.hasClock("blast_furnace_pumping") }
            returnStation("blast_furnace_pedals", Tile(1947, 4966), pedalling)
            returnStation("blast_furnace_pump", Tile(1950, 4961), pumping)
            turnGears(this, pedalling)
            heat(this, pumping)
            for (player in players) {
                pour(player)
            }
            if (temperature(this) in GREEN && !broken()) {
                smelt(players)
            }
            if (players.isNotEmpty() && random.nextInt(SHOUT_CHANCE) == 0) {
                shout(this, pedalling, pumping)
            }
            Timer.CONTINUE
        }
    }

    /**
     * The pedals and pump are part of their user's animation, so are taken away until they get off
     */
    private fun returnStation(id: String, tile: Tile, used: Boolean) {
        if (!used && GameObjects.findOrNull(tile, id) == null) {
            GameObjects.add(id, tile, rotation = 1)
        }
    }

    private fun turnGears(foreman: NPC, pedalling: Boolean) {
        val turning = pedalling && !gearsBroken()
        if (!turning) {
            if (foreman["blast_furnace_belt_moving", false]) {
                foreman["blast_furnace_belt_moving"] = false
                animateGears("_end")
            }
            return
        }
        if (random.nextInt(BREAK_CHANCE) == 0) {
            foreman["blast_furnace_belt_moving"] = false
            animateGears("_end")
            breakPart(if (random.nextBoolean()) "blast_furnace_drive_belt" else "blast_furnace_cogs", "blast_furnace_drive_breaks")
            return
        }
        foreman["blast_furnace_belt_moving"] = true
        animateGears()
    }

    private fun animateGears(suffix: String = "") {
        for (row in Tables.get("blast_furnace_gears").rows()) {
            GameObjects.findOrNull(row.tile("tile"), row.obj("obj"))?.anim("${row.string("anim")}$suffix")
        }
    }

    private fun heat(foreman: NPC, pumping: Boolean) {
        // TODO how long coke burns for is a guess. One player shovels a load every 8 or 9 ticks and could fill the stove alone
        //  https://runescape.wiki/w/Blast_Furnace?oldid=4005632#Single_player_strategy
        if (GameLoop.tick % COKE_BURN_TICKS == 0) {
            foreman.dec("blast_furnace_coke")
        }
        val coke = coke(foreman)
        val stove = when {
            coke > MAX_COKE * 2 / 3 -> "blast_furnace_stove_full"
            coke > MAX_COKE / 3 -> "blast_furnace_stove_medium"
            else -> "blast_furnace_stove_low"
        }
        val tile = Tile(1948, 4963)
        if (GameObjects.findOrNull(tile, stove) == null) {
            GameObjects.findOrNull(tile) { it.id.startsWith("blast_furnace_stove") }?.replace(stove)
        }
        if (!pumping || coke == 0 || broken()) {
            foreman.dec("blast_furnace_temperature")
            return
        }
        // TODO speeds are a guess, a hotter stove needs less pumping
        //  https://web.archive.org/web/20120220020100/http://www.runehq.com/minigame/blast-furnace
        val rate = when (stove) {
            "blast_furnace_stove_full" -> 3
            "blast_furnace_stove_medium" -> 2
            else -> 1
        }
        foreman.inc("blast_furnace_temperature", rate, max = MAX_TEMPERATURE)
        if (random.nextInt(BREAK_CHANCE) == 0) {
            breakPart(if (random.nextBoolean()) "blast_furnace_pot_pipe" else "blast_furnace_pump_pipe", "blast_furnace_pipe_breaks")
        }
    }

    private fun breakPart(id: String, sound: String) {
        val tile = Tables.tile("blast_furnace_parts.$id.tile")
        GameObjects.findOrNull(tile, id)?.replace("${id}_broken") ?: return
        areaSound(sound, tile, radius = 10)
    }

    /**
     * The metal takes a moment to pour before being shown as hot bars
     */
    private fun pour(player: Player) {
        if (player["blast_furnace_dispenser", "empty"] == "pouring" && !player.hasClock("blast_furnace_pour")) {
            player["blast_furnace_dispenser"] = "hot"
        }
    }

    private fun smelt(players: List<Player>) {
        var smelted = false
        for (player in players) {
            if (player.hasClock("blast_furnace_melt") || player["blast_furnace_dispenser", "empty"] == "pouring") {
                continue
            }
            if (smelt(player)) {
                smelted = true
            }
        }
        if (!smelted) {
            return
        }
        GameObjects.findOrNull(Tile(1940, 4963), "blast_furnace_dispenser")?.anim("blast_furnace_dispense")
        areaSound("blast_furnace_smelt", Tile(1940, 4964), radius = 10)
        for (player in players) {
            // https://x.com/JagexAsh/status/1537490827643170823
            if (player.hasClock("blast_furnace_helped") && !player.hasClock("blast_furnace_token_xp")) {
                player.start("blast_furnace_token_xp", 10)
                player.exp(Skill.Smithing, 1.5)
            }
        }
    }

    /**
     * Makes all the bars the [player]'s ore and coal allows at once
     */
    private fun smelt(player: Player): Boolean {
        var xp = 0.0
        for (bar in bars) {
            val row = Rows.get("bars.$bar")
            // Without the level for steel iron is still made into iron bars
            if (bar == "steel_bar" && !player.has(Skill.Smithing, row.int("level"))) {
                continue
            }
            val materials = Furnace.requiredOres(bar).associate { it.id to if (it.id == "coal") it.amount / 2 else it.amount }
            val room = MAX_BARS - player["blast_furnace_$bar", 0]
            val amount = materials.minOf { (id, required) -> player["blast_furnace_$id", 0] / required }.coerceAtMost(room)
            if (amount <= 0) {
                continue
            }
            for ((id, required) in materials) {
                player.dec("blast_furnace_$id", required * amount)
            }
            player.inc("blast_furnace_$bar", amount)
            xp += Furnace.goldXp(player, bar, row.int("xp") / 10.0) * amount
        }
        if (xp == 0.0) {
            return false
        }
        player["blast_furnace_dispenser"] = "pouring"
        player.start("blast_furnace_pour", 2)
        player.exp(Skill.Smithing, xp)
        updateCoalRequired(player)
        return true
    }

    private fun shout(foreman: NPC, pedalling: Boolean, pumping: Boolean) {
        // https://oldschool.runescape.wiki/w/Transcript:Blast_Furnace_Foreman#Overhead_dialogue
        val lines = mutableListOf<String>()
        if (gearsBroken()) {
            lines.add("Somebody fix the conveyor belt!")
        }
        if (pipesBroken()) {
            lines.add("Somebody fix that pipe!")
        }
        if (coke(foreman) <= MAX_COKE / 3) {
            lines.add("Somebody refuel the stove!")
        }
        if (!pedalling) {
            lines.add("Somebody work the conveyor belt!")
        }
        if (!pumping) {
            lines.add("Somebody operate the pump!")
        }
        if (pumping) {
            lines.add("Keep the temperature controlled.")
        }
        if (pedalling || pumping) {
            lines.add("That's it, keep it going.")
            lines.add("Work faster!")
        }
        foreman.say(lines.random(random))
    }

    companion object {
        const val MAX_COKE = 30
        const val MAX_TEMPERATURE = 100
        private const val MAX_BARS = 28
        private const val COKE_BURN_TICKS = 25

        // Either of two parts broke every ~120 ticks of use in the recording
        private const val BREAK_CHANCE = 125
        private const val SHOUT_CHANCE = 17

        // Where the needle points to green on the temperature gauge
        private val GREEN = 51..66

        fun foreman(): NPC? = NPCs.findOrNull(Tile(1944, 4958).regionLevel, "blast_furnace_foreman")

        fun coke(foreman: NPC): Int = foreman["blast_furnace_coke", 0]

        fun temperature(foreman: NPC): Int = foreman["blast_furnace_temperature", 0]

        fun gearsBroken() = broken("blast_furnace_drive_belt") || broken("blast_furnace_cogs")

        private fun pipesBroken() = broken("blast_furnace_pot_pipe") || broken("blast_furnace_pump_pipe")

        /**
         * With any part broken the furnace cools down and nothing is smelted
         */
        fun broken() = gearsBroken() || pipesBroken()

        private fun broken(part: String) = GameObjects.findOrNull(Tables.tile("blast_furnace_parts.$part.tile"), "${part}_broken") != null

        /**
         * Everyone who recently helped gets a little experience when bars are made
         */
        fun helped(player: Player) {
            player.start("blast_furnace_helped", 100) // TODO how recent is a guess
        }

        /**
         * Shown on the bar stock interface when there's no coal left for the ore in the furnace
         */
        fun updateCoalRequired(player: Player) {
            val required = Tables.get("blast_furnace_ores").rows().sumOf { player["blast_furnace_${it.rowId}", 0] * coal(it) }
            player["blast_furnace_coal_required"] = (required - player["blast_furnace_coal", 0]).coerceAtLeast(0)
        }

        private fun coal(ore: RowDefinition): Int {
            val bar = ore.itemList("bars").lastOrNull() ?: return 0
            return (Furnace.requiredOres(bar).firstOrNull { it.id == "coal" }?.amount ?: 0) / 2
        }
    }
}
