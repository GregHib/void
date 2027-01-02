package world.gregs.voidps.network.login.protocol.encode

import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.Protocol

/**
 * Opens [url] in the player's web browser
 */
fun Client.openUrl(url: String) = sendEncrypted(Protocol.OPEN_URL, url.toByteArray(Charsets.ISO_8859_1))
