package world.gregs.voidps.network.login.protocol.encode

import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.Protocol.JINGLE
import world.gregs.voidps.network.login.Protocol.MIDI_SOUND
import world.gregs.voidps.network.login.Protocol.PLAY_MUSIC
import world.gregs.voidps.network.login.Protocol.SOUND_EFFECT
import world.gregs.voidps.network.login.Protocol.SPEECH_SOUND
import world.gregs.voidps.network.login.Protocol.STOP_SPEECH
import world.gregs.voidps.network.login.protocol.*

fun Client.playMusicTrack(
    music: Int,
    delay: Int = 100,
    volume: Int = 255,
) = send(PLAY_MUSIC) {
    writeByteSubtract(delay)
    writeByteSubtract(volume)
    writeShortAddLittle(music)
}

fun Client.playSoundEffect(
    sound: Int,
    delay: Int = 0,
    volume: Int = 255,
    speed: Int = 255,
    repeat: Int = 1,
) = send(SOUND_EFFECT) {
    writeShort(sound)
    writeByte(repeat)
    writeShort(delay)
    writeByte(volume)
    writeShort(speed)
}

fun Client.playMIDI(
    sound: Int,
    delay: Int = 0,
    volume: Int = 255,
    speed: Int = 255,
    repeat: Int = 1,
) = send(MIDI_SOUND) {
    writeShort(sound)
    writeByte(repeat)
    writeShort(delay)
    writeByte(volume)
    writeShort(speed)
}

/** Native 634 VORBIS_SPEECH_SOUND: uses the client's Voice Over volume. */
fun Client.playSpeech(
    sound: Int,
    delay: Int = 0,
    volume: Int = 255,
    repeat: Int = 1,
) = send(SPEECH_SOUND) {
    writeShort(sound)
    writeByte(repeat)
    writeShort(delay)
    writeByte(volume)
}

/** The stock 634 RESET_SOUNDS packet stops only the voice-over channel. */
fun Client.stopSpeech() = send(STOP_SPEECH) {}

fun Client.playJingle(
    effect: Int,
    volume: Int = 255,
) = send(JINGLE) {
    writeMedium(0)
    writeShortAddLittle(effect)
    writeByteInverse(volume)
}
