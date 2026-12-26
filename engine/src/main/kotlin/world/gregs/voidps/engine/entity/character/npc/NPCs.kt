package world.gregs.voidps.engine.entity.character.npc

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.MAX_NPCS
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.CharacterIndexMap
import world.gregs.voidps.engine.entity.character.CharacterSearch
import world.gregs.voidps.engine.entity.character.mode.DefaultMode
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.map.collision.CollisionStrategyProvider
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Area
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.RegionLevel
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

object NPCs :
    Runnable,
    Iterable<NPC>,
    CharacterSearch<NPC> {
    private val indexArray: Array<NPC?> = arrayOfNulls(MAX_NPCS)
    private var indexer = 1
    private val removed = ObjectArrayList<NPC>()
    private val free = IntArrayFIFOQueue()
    var size = 0
        private set
    private val zoneMap = CharacterIndexMap(MAX_NPCS)
    internal val regionMap = CharacterIndexMap(MAX_NPCS)
    internal val spawns = Int2IntOpenHashMap(MAX_NPCS)

    /**
     * Frees the indices of npcs removed since the last tick.
     * Indices are held until now so clients are always sent the removal before an index is given to another npc.
     */
    override fun run() {
        for (npc in removed) {
            free.enqueue(npc.index)
            npc.index = -1
        }
        removed.clear()
    }

    fun indexed(index: Int): NPC? = indexArray.getOrNull(index)

    /**
     * Adds an npc to the world immediately, it will first be processed on the following tick.
     * [direction], [ticks] and [owner] are set before spawn handlers are called, anything set on the returned npc isn't.
     */
    fun add(id: String, tile: Tile, direction: Direction = Direction.SOUTH, ticks: Int = -1, owner: Player? = null): NPC {
        val def = NPCDefinitions.getOrNull(id)
        val index = if (def == null) null else index()
        val npc = if (def == null || index == null) NPC(id, tile, NPCDefinition.EMPTY) else NPC(id, tile, def, index)
        npc.face(direction)
        if (ticks > 0) {
            npc.despawn(ticks)
        }
        if (owner != null) {
            npc["owner"] = owner.accountName
        }
        if (npc.index != -1) {
            spawn(npc)
        }
        return npc
    }

    fun ensureSpawn(id: String, tile: Tile): NPC = findBySpawnOrNull(tile, id) ?: add(id, tile)

    /**
     * Spawns an NPC at a random tile inside [area], honouring the NPC's tile footprint and
     * collision strategy from its definition so the chosen tile is guaranteed walkable for the
     * NPC's full size. Returns `null` if the NPC id is unknown or no valid tile can be found
     * (the underlying [Area.random] retries up to 100 times before giving up).
     */
    fun addRandom(id: String, area: Area, direction: Direction = Direction.SOUTH, ticks: Int = -1, owner: Player? = null): NPC? {
        val def = NPCDefinitions.getOrNull(id) ?: return null
        val collision = CollisionStrategyProvider.get(def)
        val tile = area.random(collision, def.size) ?: return null
        return add(id, tile, direction, ticks, owner)
    }

    /**
     * Removes an npc from the world immediately, it keeps its index until the start of the next tick.
     */
    fun remove(npc: NPC?): Boolean {
        if (npc == null || !contains(npc)) {
            return false
        }
        npc.hide = true
        size--
        indexArray[npc.index] = null
        regionMap.remove(npc.tile.regionLevel.id, npc.index)
        zoneMap.remove(npc.tile.zone.id, npc.index)
        val spawn: Tile? = npc["spawn_tile"]
        if (spawn != null) {
            spawns.remove(spawn.id, npc.index)
        }
        removed.add(npc)
        Despawn.npc(npc)
        return true
    }

    /**
     * Whether [npc] is currently spawned, false once removed
     */
    fun contains(npc: NPC): Boolean = npc.index != -1 && indexArray[npc.index] === npc

    fun update(npc: NPC, from: Tile) {
        if (!contains(npc)) {
            return
        }
        if (from.regionLevel != npc.tile.regionLevel) {
            regionMap.add(npc.tile.regionLevel.id, npc.index)
        }
        if (from.zone != npc.tile.zone) {
            zoneMap.add(npc.tile.zone.id, npc.index)
        }
    }

    fun find(tile: Tile, id: String) = first(tile) { it.id == id }

    fun findOrNull(tile: Tile, id: String) = firstOrNull(tile) { it.id == id }

    fun findBySpawn(tile: Tile, id: String) = findBySpawnOrNull(tile, id)!!

    fun findBySpawnOrNull(tile: Tile, id: String): NPC? {
        val index = spawns[tile.id]
        if (index <= 0) {
            return null
        }
        val npc = indexed(index) ?: return null
        if (npc.id == id) {
            return npc
        }
        return null
    }

    override fun at(tile: Tile): List<NPC> {
        val list = mutableListOf<NPC>()
        zoneMap.onEach(tile.zone.id) { index ->
            val npc = indexed(index) ?: return@onEach
            if (npc.tile == tile) {
                list.add(npc)
            }
        }
        return list
    }

    fun find(zone: Zone, id: String) = first(zone) { it.id == id }

    fun findOrNull(zone: Zone, id: String) = firstOrNull(zone) { it.id == id }

    override fun at(zone: Zone): List<NPC> {
        val list = mutableListOf<NPC>()
        zoneMap.onEach(zone.id) { index ->
            list.add(indexed(index) ?: return@onEach)
        }
        return list
    }

    fun find(region: RegionLevel, id: String) = find(region) { it.id == id }

    fun findOrNull(region: RegionLevel, id: String) = findOrNull(region) { it.id == id }

    fun find(region: RegionLevel, filter: (NPC) -> Boolean) = at(region).first(filter)

    fun findOrNull(region: RegionLevel, filter: (NPC) -> Boolean) = at(region).firstOrNull(filter)

    fun at(region: RegionLevel): List<NPC> {
        val list = mutableListOf<NPC>()
        regionMap.onEach(region.id) { index ->
            list.add(indexed(index) ?: return@onEach)
        }
        return list
    }

    private fun index(): Int? {
        if (indexer < indexArray.size) {
            return indexer++
        }
        return if (free.isEmpty) null else free.dequeueInt()
    }

    private fun spawn(npc: NPC) {
        indexArray[npc.index] = npc
        size++
        npc.spawnTick = GameLoop.tick
        npc.huntCounter = 1 // Hunting starts the tick after the npc is first processed
        npc.levels.link(npc, NPCLevels(npc.def))
        npc.levels.clear(Skill.Constitution)
        npc.levels.clear(Skill.Attack)
        npc.levels.clear(Skill.Strength)
        npc.levels.clear(Skill.Defence)
        npc.levels.clear(Skill.Ranged)
        npc.levels.clear(Skill.Magic)
        spawns[npc.tile.id] = npc.index
        npc["spawn_tile"] = npc.tile
        if (npc.mode == EmptyMode) {
            val mode = DefaultMode.get(npc)
            if (mode != null) {
                npc.mode = mode
            }
        }
        npc.collision = CollisionStrategyProvider.get(npc)
        regionMap.add(npc.tile.regionLevel.id, npc.index)
        zoneMap.add(npc.tile.zone.id, npc.index)
        val respawnDelay = npc.def.getOrNull<Int>("respawn_delay")
        if (respawnDelay != null && respawnDelay >= 0) {
            npc["respawn_tile"] = npc.tile
            npc["respawn_delay"] = respawnDelay
            npc["respawn_direction"] = npc.direction
        }
        Spawn.npc(npc)
    }

    fun clear(region: RegionLevel) {
        for (npc in at(region)) {
            remove(npc)
        }
    }

    fun clear() {
        for (npc in toList()) {
            remove(npc)
            npc.softTimers.stopAll()
        }
        indexArray.fill(null)
        indexer = 1
        removed.clear()
        free.clear()
        spawns.clear()
        size = 0
        regionMap.clear()
        zoneMap.clear()
    }

    /**
     * Safe to add and remove npcs while iterating.
     */
    override fun iterator(): Iterator<NPC> = object : Iterator<NPC> {
        private var nextIndex = 1

        override fun hasNext(): Boolean {
            while (nextIndex < indexer && indexArray[nextIndex] == null) {
                nextIndex++
            }
            return nextIndex < indexer
        }

        override fun next(): NPC {
            if (!hasNext()) {
                throw NoSuchElementException("No more elements in the NPC array")
            }
            return indexArray[nextIndex++]!!
        }
    }
}
