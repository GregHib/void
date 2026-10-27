package world.gregs.voidps.engine

import org.koin.dsl.module
import org.rsmod.game.pathfinder.LineValidator
import org.rsmod.game.pathfinder.PathFinder
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.client.PlayerAccountUpdater
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.data.*
import world.gregs.voidps.engine.data.definition.*
import world.gregs.voidps.engine.data.file.FileStorage
import world.gregs.voidps.engine.entity.character.npc.hunt.Hunting
import world.gregs.voidps.engine.entity.character.player.equip.AppearanceOverrides
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.GameObjectCollisionAdd
import world.gregs.voidps.engine.map.collision.GameObjectCollisionRemove
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.network.client.ConnectionQueue
import java.io.File

fun engineLoad(files: ConfigFiles) {
    files.list(Settings["map.areas"]).let { Areas.load(it, files.snapshot("areas", it)) }
    ZoneBatchUpdates.register(GameObjects)
    ZoneBatchUpdates.register(FloorItems)
}

fun engineModule(files: ConfigFiles) = module {
    // Entities
    single { Hunting(get(), get()) }
    single {
        val storage: Storage = get()
        val bots = if (Settings["storage.bots.save", false] && Settings["storage.bots.separate", false] && Settings["storage.type", "files"] == "files") {
            FileStorage(File(Settings["storage.bots.path"]).apply { mkdirs() })
        } else {
            storage
        }
        SaveQueue(storage, SafeStorage(File(Settings["storage.players.errors"])), botStorage = bots)
    }
    single { AccountManager(get(), get(), get(), AppearanceOverrides().apply { load() }) }
    single { AccountDefinitionsReloader(get(), get(), get()) }
    // IO
    single { PlayerAccountLoader(get(), get(), get(), get(), get(), Contexts.Game) }
    single { PlayerAccountUpdater(get(), get(), get(), get(), gameContext = Contexts.Game) }
    // Map
    single { DynamicZones(get()) }
    single(createdAtStart = true) { CanoeDefinitions().load(files.find(Settings["map.canoes"])) }
    // Network
    single {
        ConnectionQueue(Settings["network.maxLoginsPerTick", 1])
    }
    single(createdAtStart = true) { GameObjectCollisionAdd() }
    single(createdAtStart = true) { GameObjectCollisionRemove() }
    // Collision
    single { StepValidator(Collisions.map) }
    // Pathfinding
    single { PathFinder(flags = Collisions.map, useRouteBlockerFlags = true) }
    single { LineValidator(flags = Collisions.map) }
    // Definitions
    single(createdAtStart = true) { files.list(Settings["definitions.sounds"]).let { SoundDefinitions().load(it, files.snapshot("sounds", it)) } }
    single(createdAtStart = true) { QuestDefinitions().load(files.find(Settings["definitions.quests"])) }
    single(createdAtStart = true) { RenderEmoteDefinitions().load(files.find(Settings["definitions.renderEmotes"])) }
    single(createdAtStart = true) { MidiDefinitions().load(files.list(Settings["definitions.midis"])) }
    single(createdAtStart = true) { JingleDefinitions().load(files.list(Settings["definitions.jingles"])) }
    single(createdAtStart = true) { PatrolDefinitions().load(files.list(Settings["definitions.patrols"])) }
    single(createdAtStart = true) { PrayerDefinitions().load(files.find(Settings["definitions.prayers"])) }
    single(createdAtStart = true) {
        get<ItemDefinitions>()
        DiangoCodeDefinitions().load(files.find(Settings["definitions.diangoCodes"]))
    }
    single(createdAtStart = true) { AccountDefinitions().load() }
    single(createdAtStart = true) {
        // Required for wildcards
        get<NPCDefinitions>()
        get<ObjectDefinitions>()
        get<ItemDefinitions>()
        HuntModeDefinitions().load(files.find(Settings["definitions.huntModes"]))
    }
    single(createdAtStart = true) { ClientScriptDefinitions().load(files.list(Settings["definitions.clientScripts"])) }
    single(createdAtStart = true) { files.list(Settings["definitions.combatAttacks"]).let { CombatDefinitions().load(it, files.snapshot("combat", it)) } }
}
