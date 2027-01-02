package world.gregs.voidps.network.client.instruction

import world.gregs.voidps.network.client.Instruction

/**
 * A link to the [page] of a website [module] was clicked
 */
data class OpenPage(val module: String, val page: String) : Instruction
