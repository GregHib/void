package world.gregs.voidps.network.client.instruction

import world.gregs.voidps.network.client.Instruction

/**
 * The player turned or tilted their camera, sent at most every 20 client cycles
 * @param yaw Compass angle 0-2047
 * @param pitch Vertical angle
 */
data class MovedCamera(val yaw: Int, val pitch: Int) : Instruction
