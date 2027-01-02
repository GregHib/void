package world.gregs.voidps.network.client.instruction

import world.gregs.voidps.network.client.Instruction

data class CameraMoved(val pitch: Int, val yaw: Int) : Instruction
