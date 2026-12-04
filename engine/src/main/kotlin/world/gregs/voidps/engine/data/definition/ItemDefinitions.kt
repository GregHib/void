package world.gregs.voidps.engine.data.definition

import org.jetbrains.annotations.TestOnly
import world.gregs.voidps.cache.definition.data.ItemDefinition
import world.gregs.voidps.engine.data.load.DefinitionsState

object ItemDefinitions : DefinitionsDecoder<ItemDefinition> {

    override var definitions: Array<ItemDefinition> = emptyArray()
        set(value) {
            field = value
            chargeable = null
        }

    /**
     * Cached [chargeable] result per definition id, reset whenever definitions change
     */
    private var chargeable: BooleanArray? = null

    var loaded = false
        private set

    val size: Int
        get() = definitions.size

    override var ids: Map<String, Int> = emptyMap()

    /**
     * Whether items of [definition] hold their charges in the item's amount so only ever count as one.
     * Checked for every [world.gregs.voidps.engine.entity.item.Item.amount] call so cached.
     */
    fun chargeable(definition: ItemDefinition): Boolean {
        val id = definition.id
        if (id < 0 || id >= definitions.size) {
            return computeChargeable(definition)
        }
        val cache = chargeable ?: BooleanArray(definitions.size) { computeChargeable(definitions[it]) }.also { chargeable = it }
        return cache[id]
    }

    private fun computeChargeable(definition: ItemDefinition): Boolean {
        if (definition.contains("charge")) {
            return false
        }
        val charges: Int = definition.getOrNull("charges_max") ?: definition.getOrNull("charges") ?: return false
        return charges > 1
    }

    fun init(definitions: Array<ItemDefinition>): ItemDefinitions {
        this.definitions = definitions
        loaded = true
        return this
    }

    @TestOnly
    fun set(definitions: Array<ItemDefinition>, ids: Map<String, Int>) {
        this.definitions = definitions
        this.ids = ids
        loaded = true
    }

    fun clear() {
        this.definitions = emptyArray()
        this.ids = emptyMap()
        loaded = false
    }

    override fun empty() = ItemDefinition.EMPTY

    fun install(state: DefinitionsState<ItemDefinition>) {
        definitions = state.definitions
        ids = state.ids
        loaded = true
    }

    /**
     * Applies the configs in [paths] to the already decoded [definitions].
     */
    fun load(paths: List<String>): ItemDefinitions {
        ids = ItemLoader.parse(definitions, paths)
        chargeable = null
        return this
    }
}
