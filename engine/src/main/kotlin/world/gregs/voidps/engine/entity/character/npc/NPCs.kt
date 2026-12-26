package world.gregs.voidps.engine.entity.character.npc

import com.github.michaelbull.logging.InlineLogger
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap
import world.gregs.voidps.cache.definition.data.NPCDefinition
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
    private val spawnQueue: Array<NPC?> = arrayOfNulls(MAX_NPCS)
    private var spawnIndex = 0
    private val removeQueue: IntArray = IntArray(MAX_NPCS)
    private var removeIndex = 0
    var size = 0
        private set
    private val zoneMap = CharacterIndexMap(MAX_NPCS)
    internal val regionMap = CharacterIndexMap(MAX_NPCS)
    internal val spawns = Int2IntOpenHashMap(MAX_NPCS)
    private val logger = InlineLogger()

    override fun run() {
        var i = 0
        while (i < removeIndex) {
            val index = removeQueue[i]
            removeQueue[i++] = -1
            val npc = indexArray[index] ?: continue
            size--
            indexArray[index] = null
            regionMap.remove(npc.tile.regionLevel.id, npc.index)
            zoneMap.remove(npc.tile.zone.id, npc.index)
            Despawn.npc(npc)
            npc.index = -1
        }
        removeIndex = 0
        i = 0
        while (i < spawnIndex) {
            val npc = spawnQueue[i++] ?: continue
            if (!spawn(npc)) {
                logger.warn { "Failed to spawn $npc" }
            } else {
                size++
            }
            spawnQueue[i - 1] = null
        }
        spawnIndex = 0
    }

    fun indexed(index: Int): NPC? = indexArray.getOrNull(index)

    fun add(id: String, tile: Tile, direction: Direction = Direction.SOUTH): NPC {
        val def = NPCDefinitions.getOrNull(id) ?: return NPC(id, tile, NPCDefinition.EMPTY)
        val index = index() ?: return NPC(id, tile, NPCDefinition.EMPTY)
        val npc = NPC(id, tile, def, index)
        if (spawnIndex < spawnQueue.size) {
            spawnQueue[spawnIndex++] = npc
        }
        npc.face(direction)
        return npc
    }

    fun add(id: String, tile: Tile, direction: Direction = Direction.SOUTH, ticks: Int, owner: Player? = null): NPC {
        val npc = add(id, tile, direction)
        if (ticks > 0) {
            npc.despawn(ticks)
        }
        if (owner != null) {
            npc["owner"] = owner.accountName
        }
        return npc
    }

    fun addNow(id: String, tile: Tile, direction: Direction = Direction.SOUTH): NPC {
        val npc = add(id, tile, direction)
        if (npc.index == -1) {
            return npc
        }
        var queued = -1
        for (i in 0 until spawnIndex) {
            if (spawnQueue[i] === npc) {
                queued = i
                break
            }
        }
        if (queued != -1) {
            spawnQueue[queued] = null
        }
        if (spawn(npc)) {
            size++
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

    fun remove(npc: NPC?): Boolean {
        if (npc == null) {
            return false
        }
        if (npc.index == -1) {
            logger.warn { "Unable to remove npc $npc." }
            return false
        }
        if (removeIndex < removeQueue.size) {
            npc.hide = true
            removeQueue[removeIndex++] = npc.index
            return true
        }
        return false
    }

    fun update(npc: NPC, from: Tile) {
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
        for (i in 1 until indexArray.size) {
            if (indexArray[i] == null) {
                return i
            }
        }
        return null
    }

    private fun spawn(npc: NPC): Boolean {
        indexArray[npc.index] = npc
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
        return true
    }

    fun clear(region: RegionLevel) {
        regionMap.onEach(region.id) { index ->
            if (removeIndex < removeQueue.size) {
                removeQueue[removeIndex++] = index
            }
        }
    }

    fun clear() {
        for (npc in this) {
            Despawn.npc(npc)
            npc.softTimers.stopAll()
        }
        indexArray.fill(null)
        indexer = 1
        size = 0
        regionMap.clear()
        zoneMap.clear()
    }

    override fun iterator(): Iterator<NPC> = object : Iterator<NPC> {
        private var nextIndex = 1

        init {
            nextIndex()
        }

        override fun hasNext(): Boolean = nextIndex < indexArray.size

        override fun next(): NPC {
            if (!hasNext()) {
                throw NoSuchElementException("No more elements in the NPC array")
            }

            val current = indexArray[nextIndex++]!!
            nextIndex()
            return current
        }

        private fun nextIndex() {
            while (nextIndex < indexArray.size && indexArray[nextIndex] == null) {
                nextIndex++
            }
        }
    }
}
