package content.social

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.instruction
import world.gregs.voidps.engine.data.Website
import world.gregs.voidps.network.client.instruction.OpenPage
import world.gregs.voidps.network.login.protocol.encode.openUrl

class WebsiteLinks(private val website: Website) : Script {

    init {
        instruction<OpenPage> { player ->
            val url = website.page(module, page) ?: return@instruction
            player.client?.openUrl(url)
        }
    }
}
