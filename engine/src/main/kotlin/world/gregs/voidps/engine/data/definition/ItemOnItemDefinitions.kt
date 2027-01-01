package world.gregs.voidps.engine.data.definition

import com.github.michaelbull.logging.InlineLogger
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import net.pearx.kasechange.toSentenceCase
import world.gregs.config.Config
import world.gregs.config.ConfigReader
import world.gregs.voidps.engine.client.ui.chat.toIntRange
import world.gregs.voidps.engine.data.config.ItemOnItemDefinition
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item

class ItemOnItemDefinitions {

    private lateinit var definitions: Map<String, List<ItemOnItemDefinition>>

    fun get(one: Item, two: Item) = getOrNull(one, two) ?: emptyList()

    fun getOrNull(one: Item, two: Item) = definitions[id(one, two)] ?: definitions[id(two, one)]

    fun contains(one: Item, two: Item) = definitions.containsKey(id(one, two)) || definitions.containsKey(id(two, one))

    fun install(state: Map<String, List<ItemOnItemDefinition>>) {
        definitions = state
    }

    fun load(paths: List<String>): ItemOnItemDefinitions {
        install(parse(paths))
        return this
    }

    internal fun parse(paths: List<String>): Map<String, List<ItemOnItemDefinition>> {
        val definitions = Object2ObjectOpenHashMap<String, MutableList<ItemOnItemDefinition>>()
        for (path in paths) {
            Config.fileReader(path) {
                while (nextSection()) {
                    section() // ignored
                    var skill: Skill? = null
                    var level = 1
                    var xp = 0.0
                    val requires = ObjectArrayList<Item>()
                    val requiresOne = ObjectArrayList<Item>()
                    val oneOf = ObjectArrayList<Item>()
                    val remove = ObjectArrayList<Item>()
                    val add = ObjectArrayList<Item>()
                    val fail = ObjectArrayList<Item>()
                    var delay = 1
                    var ticks = 0
                    var chance: IntRange = Level.SUCCESS
                    var type = "make"
                    var animation = ""
                    var graphic = ""
                    var sound = ""
                    var message = ""
                    var failure = ""
                    var requiresMessage = ""
                    var question: String? = null
                    var maximum: Int = -1
                    var members: Boolean = false
                    var variable = ""
                    var variableMessage = ""

                    while (nextPair()) {
                        val key = key()
                        when (key) {
                            "skill" -> skill = Skill.valueOf(string().toSentenceCase())
                            "level" -> level = int()
                            "xp" -> xp = double()
                            "requires" -> itemList(requires)
                            "requires_one" -> itemList(requiresOne)
                            "one" -> itemList(oneOf)
                            "remove" -> itemList(remove)
                            "add" -> itemList(add)
                            "fail" -> itemList(fail)
                            "delay" -> delay = int()
                            "ticks" -> ticks = int()
                            "chance" -> chance = string().toIntRange()
                            "type" -> type = string()
                            "animation" -> animation = string()
                            "graphic" -> graphic = string()
                            "sound" -> sound = string()
                            "message" -> message = string()
                            "failure" -> failure = string()
                            "requires_message" -> requiresMessage = string()
                            "question" -> question = string()
                            "maximum" -> maximum = int()
                            "members" -> members = boolean()
                            "variable" -> variable = string()
                            "variable_message" -> variableMessage = string()
                            else -> throw IllegalArgumentException("Unexpected item on item key: '$key' ${exception()}")
                        }
                    }

                    val definition = ItemOnItemDefinition(
                        skill = skill,
                        level = level,
                        xp = xp,
                        requires = requires,
                        requiresOne = requiresOne,
                        one = oneOf,
                        remove = remove,
                        add = add,
                        fail = fail,
                        delay = delay,
                        ticks = ticks,
                        chance = chance,
                        type = type,
                        animation = animation,
                        graphic = graphic,
                        sound = sound,
                        message = message,
                        failure = failure,
                        requiresMessage = requiresMessage,
                        question = question ?: "How many would you like to $type?",
                        maximum = maximum,
                        members = members,
                        variable = variable,
                        variableMessage = variableMessage,
                    )
                    // A separate list so the definition's own requirements aren't changed
                    val items = requires + requiresOne + definition.one + definition.remove
                    for (a in items.indices) {
                        for (b in items.indices) {
                            if (a != b) {
                                val one = items[a]
                                val two = items[b]
                                val list = definitions.getOrPut(id(one, two)) { ObjectArrayList(2) }
                                if (!list.contains(definition)) {
                                    list.add(definition)
                                }
                            }
                        }
                    }
                }
            }
        }
        return definitions
    }

    private fun ConfigReader.itemList(items: MutableList<Item>) {
        while (nextElement()) {
            if (peek == '{') {
                var id = ""
                var amount = 1
                while (nextEntry()) {
                    when (key()) {
                        "id" -> id = string()
                        "amount", "charges" -> amount = int()
                    }
                }
                if (!ItemDefinitions.contains(id)) {
                    logger.warn { "Invalid item-on-item id: $id" }
                }
                items.add(Item(id, amount))
            } else {
                val id = string()
                if (!ItemDefinitions.contains(id)) {
                    logger.warn { "Invalid item-on-item id: $id" }
                }
                items.add(Item(id))
            }
        }
    }

    companion object {
        private val logger = InlineLogger()
        private fun id(one: Item, two: Item): String = "${one.id}&${two.id}"
    }
}
