package content.entity.player.modal.book

import it.unimi.dsi.fastutil.Hash
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import world.gregs.config.Config
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get

class Books {

    private lateinit var types: Map<String, String>
    private lateinit var books: Map<String, List<List<String>>>
    internal lateinit var titles: Map<String, String>
    private lateinit var pictures: Map<String, List<String>>
    private val generators = Object2ObjectOpenHashMap<String, (Player) -> List<List<String>>>()

    fun type(name: String) = types[name] ?: "normal"

    fun get(name: String) = books.getOrDefault(name, emptyList())

    /**
     * Pages for [name], or generated for the [player] if the book changes with their progress
     */
    fun get(player: Player, name: String) = generators[name]?.invoke(player) ?: get(name)

    /**
     * Generate the pages of book [name] per player, the title and type still come from its config
     */
    fun generate(name: String, pages: (Player) -> List<List<String>>) {
        generators[name] = pages
    }

    fun title(name: String) = titles.getOrDefault(name, "")

    /**
     * The item pictured at the top of a numbered page, only the "pictured" type has space for them.
     */
    fun picture(name: String, pageNumber: Int): String? = pictures[name]?.getOrNull(pageNumber - 1)?.ifBlank { null }

    fun load(paths: List<String>): Books {
        val types = Object2ObjectOpenHashMap<String, String>(10, Hash.VERY_FAST_LOAD_FACTOR)
        val titles = Object2ObjectOpenHashMap<String, String>(10, Hash.VERY_FAST_LOAD_FACTOR)
        val books = Object2ObjectOpenHashMap<String, List<List<String>>>(10, Hash.VERY_FAST_LOAD_FACTOR)
        val pictures = Object2ObjectOpenHashMap<String, List<String>>(10, Hash.VERY_FAST_LOAD_FACTOR)
        for (path in paths) {
            Config.fileReader(path, 50) {
                while (nextSection()) {
                    val book = section()
                    while (nextPair()) {
                        val key = key()
                        when (key) {
                            "type" -> types[book] = string()
                            "title" -> titles[book] = string()
                            "pictures" -> {
                                val items = ObjectArrayList<String>(10)
                                while (nextElement()) {
                                    items.add(string())
                                }
                                pictures[book] = items
                            }
                            "pages" -> {
                                val pages = ObjectArrayList<List<String>>(4)
                                while (nextElement()) {
                                    val lines = ObjectArrayList<String>(20)
                                    while (nextElement()) {
                                        lines.add(string())
                                    }
                                    pages.add(lines)
                                }
                                books[book] = pages
                            }
                        }
                    }
                }
            }
        }
        this.types = types
        this.titles = titles
        this.books = books
        this.pictures = pictures
        return this
    }

    fun copyFrom(other: Books) {
        types = other.types
        titles = other.titles
        books = other.books
        pictures = other.pictures
    }
}

fun Player.openBook(name: String) {
    this["book"] = name
    this["book_page"] = 0
    val type = get<Books>().type(name)
    open(if (type == "normal") "book" else "book_$type")
    anim("human_read_book")
}
