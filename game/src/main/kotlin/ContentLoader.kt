import com.github.michaelbull.logging.InlineLogger
import content.activity.event.random.RandomEvents
import content.bot.chat.api.BotChatApi
import content.entity.world.music.MusicApi
import content.skill.prayer.PrayerApi
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.thieving.Stole
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.get
import java.nio.file.NoSuchFileException
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Loads content scripts from a precomputed scripts.txt list made by scriptMetadata gradle build task
 */
class ContentLoader {

    fun load(): List<Script> {
        val start = System.currentTimeMillis()
        Script.loading = true
        val scriptNames = ContentLoader::class.java.getResourceAsStream("scripts.txt")?.bufferedReader() ?: error("No auto-generated script file found, make sure 'gradle scriptMetadata' is correctly running")
        loadContentApis()
        val scripts = mutableListOf<Script>()
        var script = ""
        try {
            while (scriptNames.ready()) {
                script = scriptNames.readLine()
                val name = script.substringAfterLast("|")
                scripts.add(loadScript(name) as Script)
            }
            scriptNames.close()
        } catch (e: Exception) {
            scriptNames.close()
            logger.error(e) { "Failed to load script: $script" }
            logger.error { "If the file exists make sure the scripts package is correct." }
            logger.error { "If the file has been deleted try running 'gradle cleanScriptMetadata'." }
            logger.error { "Otherwise make sure the return type is written explicitly." }
            exitProcess(1)
        }
        if (scripts.isEmpty()) {
            throw NoSuchFileException("No content scripts found.")
        }
        Script.loading = false
        logger.info { "Loaded ${scripts.size} ${"script".plural(scripts.size)} in ${System.currentTimeMillis() - start}ms" }
        return scripts
    }

    private fun loadContentApis() {
        Script.interfaces.add(PrayerApi)
        Script.interfaces.add(RandomEvents)
        Script.interfaces.add(FamiliarSpecialMoves)
        Script.interfaces.add(MusicApi)
        Script.interfaces.add(BotChatApi)
        Script.interfaces.add(Stole)
    }

    private fun loadScript(name: String): Any {
        val clazz = Class.forName(name)
        val constructor = clazz.declaredConstructors.first()
        val params = constructor.parameters.map { get(it.type.kotlin) }.toTypedArray()
        return constructor.newInstance(*params)
    }

    companion object {
        private val logger = InlineLogger("ContentLoader")

        /**
         * Loads script classes and their handler lambdas in parallel in the background from a precomputed preload.txt
         * list made by the classPreload gradle build task, so [load] only has to construct them.
         *
         * Only lambda classes are initialised, scripts themselves are initialised in order during [load].
         * Scripts are still linked here so bytecode verification happens off the main thread.
         */
        fun preload() {
            val names = ContentLoader::class.java.getResourceAsStream("preload.txt")?.bufferedReader()?.use { it.readLines() }
            if (names == null) {
                logger.warn { "No preload class list found, make sure 'gradle classPreload' is correctly running" }
                return
            }
            val loader = ContentLoader::class.java.classLoader
            thread(isDaemon = true, name = "class-preload") {
                val start = System.currentTimeMillis()
                names.parallelStream().forEach { name ->
                    try {
                        // Reflecting constructors links (and verifies) the class without initialising it
                        Class.forName(name, name.contains('$'), loader).declaredConstructors
                    } catch (e: Throwable) {
                        logger.warn(e) { "Failed to preload class $name" }
                    }
                }
                logger.info { "Preloaded ${names.size} classes in ${System.currentTimeMillis() - start}ms" }
            }
        }
    }
}
