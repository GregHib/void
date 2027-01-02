package world.gregs.voidps.engine.entity

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.ConfigFiles
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.event.Wildcard
import world.gregs.voidps.engine.event.Wildcards

interface Spawn {
    fun playerSpawn(handler: Player.() -> Unit) {
        Script.checkLoading()
        playerSpawns.add(handler)
    }

    /**
     * Player has logged in to the lobby, they aren't in the world so only social content should use this.
     */
    fun lobbySpawn(handler: Player.() -> Unit) {
        Script.checkLoading()
        lobbySpawns.add(handler)
    }

    fun npcSpawn(id: String = "*", handler: NPC.() -> Unit) {
        Script.checkLoading()
        Wildcards.find(id, Wildcard.Npc) { key ->
            npcSpawns.getOrPut(key) { mutableListOf() }.add(handler)
        }
    }

    fun objectSpawn(id: String = "*", handler: GameObject.() -> Unit) {
        Script.checkLoading()
        Wildcards.find(id, Wildcard.Object) { key ->
            objectSpawns.getOrPut(key) { mutableListOf() }.add(handler)
        }
    }

    /**
     * Floor item is added to the world, even if it's only visible to its owner.
     * Not called when an item respawns or is revealed.
     */
    fun floorItemSpawn(id: String = "*", handler: FloorItem.() -> Unit) {
        Script.checkLoading()
        Wildcards.find(id, Wildcard.Item) { key ->
            floorItemSpawns.getOrPut(key) { mutableListOf() }.add(handler)
        }
    }

    fun worldSpawn(handler: (ConfigFiles) -> Unit) {
        Script.checkLoading()
        worldSpawns.add(handler)
    }

    companion object : AutoCloseable {
        private val playerSpawns = ObjectArrayList<(Player) -> Unit>(100)
        private val lobbySpawns = ObjectArrayList<(Player) -> Unit>(5)
        private val npcSpawns = Object2ObjectOpenHashMap<String, MutableList<(NPC) -> Unit>>(250)
        private val objectSpawns = Object2ObjectOpenHashMap<String, MutableList<(GameObject) -> Unit>>(2)
        private val floorItemSpawns = Object2ObjectOpenHashMap<String, MutableList<(FloorItem) -> Unit>>(2)
        private val worldSpawns = ObjectArrayList<(ConfigFiles) -> Unit>(25)

        fun player(player: Player) {
            for (handler in playerSpawns) {
                handler(player)
            }
        }

        fun lobby(player: Player) {
            for (handler in lobbySpawns) {
                handler(player)
            }
        }

        fun npc(npc: NPC) {
            for (handler in npcSpawns["*"] ?: emptyList()) {
                handler(npc)
            }
            for (handler in npcSpawns[npc.id] ?: return) {
                handler(npc)
            }
        }

        fun gameObject(gameObject: GameObject) {
            for (handler in objectSpawns["*"] ?: emptyList()) {
                handler(gameObject)
            }
            for (handler in objectSpawns[gameObject.id] ?: return) {
                handler(gameObject)
            }
        }

        fun floorItem(floorItem: FloorItem) {
            for (handler in floorItemSpawns["*"] ?: emptyList()) {
                handler(floorItem)
            }
            for (handler in floorItemSpawns[floorItem.id] ?: return) {
                handler(floorItem)
            }
        }

        fun world(configFiles: ConfigFiles) {
            for (handler in worldSpawns) {
                handler(configFiles)
            }
        }

        override fun close() {
            playerSpawns.clear()
            lobbySpawns.clear()
            npcSpawns.clear()
            objectSpawns.clear()
            floorItemSpawns.clear()
            worldSpawns.clear()
        }
    }
}
