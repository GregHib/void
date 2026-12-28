package content.minigame.mobilising_armies

import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Rescue: four armies on an island that is breaking apart, the first with 28 TzHaar by its lander wins. Squads carry
 * TzHaar one at a time from the fiery fissures to the stock beside their command tent, or steal them from an enemy's
 * stock. No footage of this scenario is known, so beyond the official game guide's summary everything here is a guess
 * modelled on the other scenarios.
 *
 * The controller holds the fissures, the tick a TzHaar next climbs out of an empty one
 * ("mobilising_armies_fissure_due_<index>") and per team colour the TzHaar rescued ("mobilising_armies_tzhaar_<colour>")
 * and the huddles of them standing by its tent ("mobilising_armies_stock_<colour>"). A squad's "mobilising_armies_fissure" is the
 * index of the fissure it rescues from, "mobilising_armies_victim" the team it steals from and
 * "mobilising_armies_tzhaar" set while it carries one. The numbers are in the mobilising_armies_rescue table.
 */
internal object Rescue : Scenario {

    override val objectiveReason: String
        get() = "Your army rescued ${amount("target")} TzHaar." // TODO proper message

    override fun setup(game: NPC) {
        val fissures = mutableListOf<GameObject>()
        for (x in 0 until 64) {
            for (y in 0 until 64) {
                val obj = GameObjects.getLayer(game.tile.add(x, y), ObjectLayer.GROUND) ?: continue
                if (obj.id == "mobilising_armies_tzhaar") {
                    fissures.add(obj)
                }
            }
        }
        game["mobilising_armies_fissures"] = fissures
    }

    override fun command(player: Player, squad: NPC, target: GameObject, command: String): Boolean {
        val game = player.game() ?: return false
        val rescue = command == "Rescue" || command == "button4"
        val steal = command == "Steal" || command == "button5"
        return when {
            rescue && (target.id == "mobilising_armies_tzhaar" || target.id == "mobilising_armies_fiery_fissure") -> {
                if (target.id == "mobilising_armies_fiery_fissure") {
                    player.battleMessage("Game: There is no TzHaar at that fissure yet, the squad will wait there for one.") // TODO proper message
                }
                rescue(game, squad, target)
            }
            steal && target.id.startsWith("mobilising_armies_rescued_tzhaar") -> {
                val owner = MobilisingArmiesGame.playing(game).firstOrNull { target in huddles(game, it) } ?: return false
                if (owner == squad["mobilising_armies_team", ""]) {
                    player.battleMessage("Game: You can't steal your own TzHaar.") // TODO proper message
                    return false
                }
                steal(game, squad, owner)
                true
            }
            else -> false
        }
    }

    /**
     * Sends [squad] to carry TzHaar from [fissure] to its army's stock
     * TODO estimate: it keeps rescuing from that fissure until it is told otherwise, waiting there while it is empty
     */
    fun rescue(game: NPC, squad: NPC, fissure: GameObject): Boolean {
        val index = fissures(game).indexOf(fissure)
        if (index == -1) {
            return false
        }
        release(game, squad)
        squad.clear("mobilising_armies_target")
        squad["mobilising_armies_fissure"] = index
        // The Squad Commands tab shows values 5 to 7 as "Rescuing TzHaar" (clientscript 2628)
        Squads.order(squad, "rescue", 5)
        squad.walkTo(fissure.nearestTo(squad.tile))
        return true
    }

    /**
     * Sends [squad] to carry TzHaar off from the stock of [victim]'s army to its own
     * TODO estimate: it keeps stealing until the stock is empty
     */
    fun steal(game: NPC, squad: NPC, victim: String) {
        release(game, squad)
        squad.clear("mobilising_armies_target")
        squad["mobilising_armies_victim"] = victim
        // 10 to 12 are "Stealing TzHaar"
        Squads.order(squad, "steal", 10)
        squad.walkTo(stock(game, victim))
    }

    override fun tick(game: NPC, ticks: Int) {
        val fissures = fissures(game)
        for ((index, fissure) in fissures.withIndex()) {
            val due = game["mobilising_armies_fissure_due_$index", 0]
            if (due in 1..ticks) {
                game.clear("mobilising_armies_fissure_due_$index")
                fissures[index] = fissure.replace("mobilising_armies_tzhaar")
            }
        }
        // TODO estimate: of the squads waiting at a fissure or a stock chance has it who gets the TzHaar, in a set order
        // the same army would take every one
        for (squad in Squads.squads(game).shuffled(random)) {
            val order = squad["mobilising_armies_order", "idle"]
            if (order != "rescue" && order != "steal") {
                continue
            }
            val colour: String = squad["mobilising_armies_team", ""]
            if (squad.contains("mobilising_armies_tzhaar")) {
                haul(game, squad, colour)
            } else if (order == "rescue") {
                val fissure = fissures.getOrNull(squad["mobilising_armies_fissure", -1])
                when {
                    fissure == null -> Squads.stop(squad)
                    Squads.gap(squad, fissure) <= amount("reach") -> if (fissure.id == "mobilising_armies_tzhaar") {
                        game["mobilising_armies_fissure_due_${squad["mobilising_armies_fissure", -1]}"] = ticks + amount("respawn_ticks")
                        fissures[squad["mobilising_armies_fissure", -1]] = fissure.replace("mobilising_armies_fiery_fissure")
                        carry(game, squad, 7)
                    } else if (squad["mobilising_armies_mode", 0] != 6) {
                        Squads.order(squad, "rescue", 6)
                    }
                    squad.mode == EmptyMode -> squad.walkTo(fissure.nearestTo(squad.tile))
                }
            } else {
                val victim: String = squad["mobilising_armies_victim", ""]
                when {
                    count(game, victim) <= 0 || victim !in MobilisingArmiesGame.playing(game) -> Squads.stop(squad)
                    squad.tile.distanceTo(stock(game, victim)) <= amount("reach") -> {
                        add(game, victim, -1)
                        MobilisingArmiesGame.commander(game, victim)?.battleMessage("One of your rescued TzHaar has been stolen.") // TODO proper message
                        carry(game, squad, 12)
                    }
                    squad.mode == EmptyMode -> squad.walkTo(stock(game, victim))
                }
            }
        }
    }

    override fun defeated(game: NPC, squad: NPC, colour: String, cause: String) {
        release(game, squad)
    }

    override fun objective(game: NPC): String? {
        val playing = MobilisingArmiesGame.playing(game)
        val most = playing.maxOfOrNull { count(game, it) } ?: return null
        if (most < amount("target")) {
            return null
        }
        // TODO estimate: armies that reach the target in the same round win by having the most TzHaar, by chance if level
        return playing.filter { count(game, it) == most }.random(random)
    }

    override fun progress(game: NPC, colour: String): Int = count(game, colour)

    override fun hud(player: Player, game: NPC) {
        // TODO proper message: laid out like Hoard's gold
        player.interfaces.sendText("mobilising_armies_status_overlay", "title_spec", "TzHaar:")
        player.interfaces.sendText("mobilising_armies_status_overlay", "tally_spec", "${count(game, player["mobilising_armies_team", "none"])}<br>(${amount("target")})")
    }

    /**
     * TODO estimate: a TzHaar is picked up at once and one is carried at a time, like the catapult parts of Siege
     */
    private fun carry(game: NPC, squad: NPC, mode: Int) {
        squad["mobilising_armies_tzhaar"] = true
        Squads.order(squad, squad["mobilising_armies_order", "rescue"], mode)
        squad.walkTo(stock(game, squad["mobilising_armies_team", ""]))
    }

    private fun haul(game: NPC, squad: NPC, colour: String) {
        val home = stock(game, colour)
        if (squad.tile.distanceTo(home) > amount("deliver_range")) {
            if (squad.mode == EmptyMode) {
                squad.walkTo(home)
            }
            return
        }
        squad.clear("mobilising_armies_tzhaar")
        add(game, colour, 1)
        if (squad["mobilising_armies_order", ""] == "steal") {
            steal(game, squad, squad["mobilising_armies_victim", ""])
            return
        }
        val fissure = fissures(game).getOrNull(squad["mobilising_armies_fissure", -1])
        if (fissure == null || !rescue(game, squad, fissure)) {
            Squads.stop(squad)
        }
    }

    /**
     * A TzHaar [squad] was carrying when it was defeated or given something else to do runs back to an empty fissure
     * TODO estimate: nothing is known of what becomes of it
     */
    private fun release(game: NPC, squad: NPC) {
        if (squad.remove<Boolean>("mobilising_armies_tzhaar") != true) {
            return
        }
        val fissures = fissures(game)
        // TODO estimate: whichever empty fissure chance has it, the first found would always be one by the west shore
        val index = fissures.indices.filter { fissures[it].id == "mobilising_armies_fiery_fissure" }.randomOrNull(random) ?: return
        game.clear("mobilising_armies_fissure_due_$index")
        fissures[index] = fissures[index].replace("mobilising_armies_tzhaar")
        MobilisingArmiesGame.commander(game, squad["mobilising_armies_team", ""])?.battleMessage("${Squads.name(squad)} lost the TzHaar they were carrying.") // TODO proper message
    }

    private fun add(game: NPC, colour: String, change: Int) {
        val count = (count(game, colour) + change).coerceAtLeast(0)
        game["mobilising_armies_tzhaar_$colour"] = count
        // The rescued stand in huddles of up to nine, the cache has an object for each size
        val huddles = Tables.stringList("mobilising_armies_rescue_huddles.sizes.objects")
        val stock = huddles(game, colour)
        for ((index, tile) in Rows.get("mobilising_armies_rescue_stock.$colour").tileList("tiles").withIndex()) {
            val size = (count - index * huddles.size).coerceIn(0, huddles.size)
            val id = huddles.getOrNull(size - 1)
            val current = stock.getOrNull(index)
            if (current?.id == id) {
                continue
            }
            if (current != null) {
                GameObjects.remove(current)
                stock.removeAt(index)
            }
            if (id != null) {
                stock.add(index, GameObjects.add(id, spot(game, tile), ObjectShape.CENTRE_PIECE_STRAIGHT, 0))
            }
        }
        val commander = MobilisingArmiesGame.commander(game, colour) ?: return
        hud(commander, game)
    }

    /**
     * Where [colour]'s rescued TzHaar stand, by its command tent in front of its lander
     */
    private fun stock(game: NPC, colour: String): Tile = spot(game, Rows.get("mobilising_armies_rescue_stock.$colour").tileList("tiles").first())

    private fun spot(game: NPC, tile: Tile): Tile = game.tile.add(tile.delta(Region(Rows.get("mobilising_armies_scenarios.rescue").int("region")).tile))

    private fun huddles(game: NPC, colour: String): MutableList<GameObject> = game.getOrPut("mobilising_armies_stock_$colour") { mutableListOf() }

    private fun fissures(game: NPC): MutableList<GameObject> = game.getOrPut("mobilising_armies_fissures") { mutableListOf() }

    private fun count(game: NPC, colour: String): Int = game["mobilising_armies_tzhaar_$colour", 0]

    private fun amount(row: String) = Tables.int("mobilising_armies_rescue.$row.amount")
}
