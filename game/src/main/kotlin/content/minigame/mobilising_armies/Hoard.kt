package content.minigame.mobilising_armies

import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Hoard: four armies on a dragon's volcano, the first to carry off 100,000 gold wins. Squads ordered to collect stand
 * between a cave entrance and the cargo boat moored beside it, taking gold out of the cave one round and loading it
 * onto the boat the next. A cave runs dry and fills up again later. Squads collecting are hurt more than others, and an
 * army loses gold when one of them is defeated.
 *
 * The controller holds the caves, the gold left in each ("mobilising_armies_cave_gold_<index>"), the tick an empty one
 * refills and each army's gold ("mobilising_armies_gold_<colour>"). A collecting squad's "mobilising_armies_cave" is
 * the index of its cave and "mobilising_armies_gold" what it is carrying. The numbers are in the
 * mobilising_armies_hoard table.
 */
internal object Hoard : Scenario {

    override val objectiveReason: String
        get() = "Your army collected ${amount("target").toDigitGroupString()} gold." // TODO proper message

    override fun setup(game: NPC) {
        val caves = mutableListOf<GameObject>()
        val boats = mutableListOf<GameObject>()
        for (x in 0 until 64) {
            for (y in 0 until 64) {
                val obj = GameObjects.getLayer(game.tile.add(x, y), ObjectLayer.GROUND) ?: continue
                when (obj.id) {
                    "mobilising_armies_cave_entrance" -> caves.add(obj)
                    "mobilising_armies_cargo_boat" -> boats.add(obj)
                }
            }
        }
        game["mobilising_armies_caves"] = caves
        game["mobilising_armies_boats"] = boats
        for (index in caves.indices) {
            game["mobilising_armies_cave_gold_$index"] = amount("cave_gold")
        }
    }

    override fun command(player: Player, squad: NPC, target: GameObject, command: String): Boolean {
        val game = player.game() ?: return false
        if ((command != "Collect" && command != "button4") || !target.id.startsWith("mobilising_armies_cave_entrance")) {
            return false
        }
        if (!collect(game, squad, target)) {
            return false
        }
        squad.say(Tables.stringList("mobilising_armies_shouts.hoard_order.lines").random(random))
        return true
    }

    /**
     * Sends [squad] to collect gold from [cave], which it keeps doing until it is told otherwise
     */
    fun collect(game: NPC, squad: NPC, cave: GameObject): Boolean {
        val index = caves(game).indexOf(cave)
        if (index == -1) {
            return false
        }
        squad.clear("mobilising_armies_target")
        squad.clear("mobilising_armies_gold")
        squad["mobilising_armies_cave"] = index
        squad["mobilising_armies_hoard_life"] = squad["mobilising_armies_life_points", 0]
        // The Squad Commands tab shows values 8 and 9 as "Collecting gold" (clientscript 2628)
        Squads.order(squad, "gold", 8)
        squad.walkTo(station(game, cave))
        return true
    }

    override fun tick(game: NPC, ticks: Int) {
        val caves = caves(game)
        for ((index, cave) in caves.withIndex()) {
            val refill = game["mobilising_armies_cave_refill_$index", 0]
            if (refill in 1..ticks) {
                game.clear("mobilising_armies_cave_refill_$index")
                game["mobilising_armies_cave_gold_$index"] = amount("cave_gold")
                caves[index] = cave.replace("mobilising_armies_cave_entrance")
            }
        }
        for (squad in Squads.squads(game)) {
            if (squad["mobilising_armies_order", "idle"] != "gold" || squad.mode != EmptyMode) {
                continue
            }
            val cave = caves.getOrNull(squad["mobilising_armies_cave", -1])
            if (cave == null) {
                Squads.stop(squad)
            } else if (Squads.gap(squad, cave) > amount("reach") && squad.tile != station(game, cave)) {
                squad.walkTo(station(game, cave))
            }
        }
    }

    override fun round(game: NPC) {
        val caves = caves(game)
        val working = Squads.squads(game).filter { squad ->
            val cave = caves.getOrNull(squad["mobilising_armies_cave", -1])
            squad["mobilising_armies_order", "idle"] == "gold" && cave != null && Squads.gap(squad, cave) <= amount("reach")
        }
        for (squad in working) {
            harass(game, squad)
        }
        for ((key, squads) in working.groupBy { it["mobilising_armies_team", ""] to it["mobilising_armies_cave", -1] }) {
            work(game, key.first, key.second, squads.sortedBy { it["mobilising_armies_slot", 0] })
        }
    }

    override fun defeated(game: NPC, squad: NPC, colour: String, cause: String) {
        if (squad["mobilising_armies_order", "idle"] != "gold") {
            return
        }
        // https://runescape.wiki/w/Mobilising_Armies/Hoard?oldid=3819762 "it doesn't matter if the cave is empty"
        val team: String = squad["mobilising_armies_team", ""]
        val loss = amount("defeat_loss")
        add(game, team, -loss)
        MobilisingArmiesGame.commander(game, team)?.battleMessage("You lost ${loss.toDigitGroupString()} gold, because a collecting squad was defeated.")
        // "you must kill the squad with another squad, not with units"
        if (cause != "squad" || colour !in MobilisingArmiesGame.playing(game)) {
            return
        }
        val gain = amount("defeat_gain")
        add(game, colour, gain)
        MobilisingArmiesGame.commander(game, colour)?.battleMessage("You gained ${gain.toDigitGroupString()} gold, because you defeated a collecting squad.") // TODO proper message
    }

    override fun objective(game: NPC): String? = MobilisingArmiesGame.playing(game).filter { gold(game, it) >= amount("target") }.maxByOrNull { gold(game, it) }

    /**
     * Footage, 2012: "Gold:" with the army's gold on the row under "Squads defeated" and "(100,000)" under that
     */
    override fun hud(player: Player, game: NPC) {
        player.interfaces.sendText("mobilising_armies_status_overlay", "title_spec", "Gold:")
        player.interfaces.sendText("mobilising_armies_status_overlay", "tally_spec", "${gold(game, player["mobilising_armies_team", "none"]).toDigitGroupString()}<br>(${amount("target").toDigitGroupString()})")
    }

    /**
     * Orders for a squad of a team nobody commands: the first six collect from the cave nearest them, the rest go for
     * enemy squads that are collecting
     * TODO estimate: how many collect; https://runescape.wiki/w/Mobilising_Armies/Hoard?oldid=3819762 has most players
     * collecting and few attacking
     */
    override fun opponent(game: NPC, colour: String, squad: NPC): Boolean {
        if (squad["mobilising_armies_slot", 0] <= COLLECTORS) {
            val cave = caves(game).minByOrNull { it.tile.distanceTo(squad.tile) } ?: return false
            return collect(game, squad, cave)
        }
        val target = Squads.squads(game).filter { it["mobilising_armies_team", ""] != colour && it["mobilising_armies_order", "idle"] == "gold" }.minByOrNull { it.tile.distanceTo(squad.tile) } ?: return false
        Squads.attack(squad, target)
        return true
    }

    /**
     * One round at a cave for an army's [squads] there: those carrying gold load it onto the boat, half of the rest
     * fetch more from the cave.
     * Footage, 2009 and 2012: squads stand between cave and boat shouting "Collecting gold!" one round and
     * "Transferring the treasure." the next, an army's gold going up every round in hundreds.
     */
    private fun work(game: NPC, colour: String, index: Int, squads: List<NPC>) {
        val commander = MobilisingArmiesGame.commander(game, colour)
        // Official game guide, December 2010: "you need at least two squads, one collecting at the cave and another to
        // carry the gold from the cave to the boat"
        if (squads.size < amount("squads")) {
            return
        }
        val (carrying, free) = squads.partition { it.contains("mobilising_armies_gold") }
        for (squad in carrying) {
            add(game, colour, squad.remove<Int>("mobilising_armies_gold") ?: 0)
            squad.say(Tables.stringList("mobilising_armies_shouts.hoard_transfer.lines").random(random))
            Squads.order(squad, "gold", 8)
        }
        var left = game["mobilising_armies_cave_gold_$index", 0]
        if (left <= 0) {
            for (squad in free) {
                squad.say(Tables.stringList("mobilising_armies_shouts.hoard_empty.lines").random(random))
            }
            return
        }
        // Half collect while the other half carry, so gold reaches the boat every round
        for (squad in free.take((squads.size + 1) / 2)) {
            val heavy = squad["mobilising_armies_type", "dwarf_light"].endsWith("heavy")
            val load = (random.nextInt(amount(if (heavy) "heavy_min" else "light_min"), amount(if (heavy) "heavy_max" else "light_max") + 1) * LOAD).coerceAtMost(left)
            left -= load
            squad["mobilising_armies_gold"] = load
            squad.say(Tables.stringList("mobilising_armies_shouts.hoard_collect.lines").random(random))
            Squads.order(squad, "gold", 9)
            if (left <= 0) {
                break
            }
        }
        game["mobilising_armies_cave_gold_$index"] = left
        if (left <= 0) {
            empty(game, index)
        }
        if (commander != null) {
            hud(commander, game)
        }
    }

    /**
     * Footage, 2009: an empty cave fills up again about three minutes later
     */
    private fun empty(game: NPC, index: Int) {
        val caves = caves(game)
        // TODO estimate: an empty cave loses its glow, footage isn't clear enough to tell
        caves[index] = caves[index].replace("mobilising_armies_cave_entrance_2")
        game["mobilising_armies_cave_refill_$index"] = game["mobilising_armies_ticks", 0] + amount("refill_ticks")
        val teams = Squads.squads(game).filter { it["mobilising_armies_order", "idle"] == "gold" && it["mobilising_armies_cave", -1] == index }.map { it["mobilising_armies_team", ""] }.toSet()
        for (colour in teams) {
            MobilisingArmiesGame.commander(game, colour)?.battleMessage("A cave you're collecting from is now empty. It'll be replenished in a while.")
        }
    }

    /**
     * https://runescape.wiki/w/Mobilising_Armies/Hoard?oldid=3819762 "You also lose 500 gold when attacked from time to time"
     * TODO estimate: how often
     */
    private fun harass(game: NPC, squad: NPC) {
        val life = squad["mobilising_armies_life_points", 0]
        val hurt = life < squad["mobilising_armies_hoard_life", life]
        squad["mobilising_armies_hoard_life"] = life
        if (!hurt || random.nextInt(100) >= amount("attack_loss_chance")) {
            return
        }
        val colour: String = squad["mobilising_armies_team", ""]
        val loss = amount("attack_loss")
        add(game, colour, -loss)
        MobilisingArmiesGame.commander(game, colour)?.battleMessage("You lost ${loss.toDigitGroupString()} gold, because a collecting squad was attacked.") // TODO proper message
    }

    /**
     * Where squads collecting from [cave] stand: half way to the nearest cargo boat
     */
    private fun station(game: NPC, cave: GameObject): Tile {
        val boats: List<GameObject> = game["mobilising_armies_boats", emptyList()]
        val boat = boats.minByOrNull { it.nearestTo(cave.tile).distanceTo(cave.tile) } ?: return cave.tile
        val from = cave.nearestTo(boat.nearestTo(cave.tile))
        val to = boat.nearestTo(from)
        return Tile((from.x + to.x) / 2, (from.y + to.y) / 2, cave.tile.level)
    }

    private fun caves(game: NPC): MutableList<GameObject> = game.getOrPut("mobilising_armies_caves") { mutableListOf() }

    private fun gold(game: NPC, colour: String): Int = game["mobilising_armies_gold_$colour", 0]

    private fun add(game: NPC, colour: String, gold: Int) {
        game["mobilising_armies_gold_$colour"] = (gold(game, colour) + gold).coerceAtLeast(0)
        val commander = MobilisingArmiesGame.commander(game, colour) ?: return
        hud(commander, game)
    }

    private fun amount(row: String) = Tables.int("mobilising_armies_hoard.$row.amount")

    private const val COLLECTORS = 6

    // Gold is only ever counted in hundreds
    private const val LOAD = 100
}
