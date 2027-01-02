package content.minigame.barbarian_assault

import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * One attempt at a wave in the team's own copy of the arena.
 * Stored as "penance_wave" on the players in it, the Penance and the egg launcher which runs it.
 */
class PenanceWave(val number: Int, val team: AssaultTeam, val instance: Region) {
    val players: MutableList<Player> = team.members.toMutableList()
    val queenWave: Boolean = number == QUEEN_WAVE
    val row: RowDefinition = Rows.get("barbarian_assault_waves.wave_$number")
    val arena: RowDefinition = Rows.get("barbarian_assault_arenas.${if (queenWave) "queen" else "waves"}")
    var ticks: Int = 0
    var over: Boolean = false

    val penance: MutableList<NPC> = mutableListOf()
    val killed: MutableMap<String, Int> = mutableMapOf()
    var escaped: Int = 0

    /**
     * What the Penance want of each role, and what the role has been told by their partner
     */
    val calls: MutableMap<String, String> = mutableMapOf()
    val heard: MutableMap<String, String> = mutableMapOf()

    val eggs: MutableMap<String, Int> = mutableMapOf()
    val traps: MutableMap<Tile, Int> = mutableMapOf()
    val bait: MutableList<Bait> = mutableListOf()
    val medics: MutableSet<Player> = mutableSetOf()

    /**
     * Blocked caves and when each barricade will give way
     */
    val blocked: MutableMap<String, Int> = mutableMapOf()

    /**
     * What each player has done, by the name of the row on the results screen
     */
    private val scores: MutableMap<Player, MutableMap<String, Int>> = mutableMapOf()

    var queen: NPC? = null
    var queenDue: Int = QUEEN_LATEST
    var queenDead: Boolean = false

    class Bait(val item: FloorItem, val good: Boolean)

    fun tile(offset: Tile): Tile = instance.tile.add(offset.x, offset.y)

    fun tile(column: String): Tile = tile(arena.tile(column))

    fun local(tile: Tile): Tile = Tile(tile.x - instance.tile.x, tile.y - instance.tile.y, tile.level)

    fun role(player: Player): String? = team.roles[player]

    fun players(role: String): List<Player> = players.filter { role(it) == role }

    fun alive(kind: String): List<NPC> = penance.filter { kind(it) == kind && !it.dead && it.index != -1 }

    fun alive(player: Player): Boolean = player in players && !player.dead

    fun killed(kind: String): Int = killed.getOrDefault(kind, 0)

    fun finished(kind: String): Boolean = killed(kind) >= row.int("${kind}s")

    val cleared: Boolean
        get() = KINDS.all { finished(it) }

    fun score(player: Player, type: String, amount: Int = 1) {
        scores.getOrPut(player) { mutableMapOf() }.merge(type, amount, Int::plus)
    }

    fun score(type: String): Int = scores.values.sumOf { it.getOrDefault(type, 0) }

    fun ownScore(player: Player, type: String): Int = scores[player]?.getOrDefault(type, 0) ?: 0

    companion object {
        const val QUEEN_WAVE = 10
        const val QUEEN_LATEST = 400 // "or 4 minutes after the wave starts" https://oldschool.runescape.wiki/w/Penance_Queen
        val KINDS = listOf("runner", "healer", "fighter", "ranger")

        fun kind(npc: NPC): String = npc.id.removePrefix("penance_").substringBefore("_wave_")
    }
}

val Character.penanceWave: PenanceWave?
    get() = get("penance_wave")
