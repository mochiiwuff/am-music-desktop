package app.ammusic.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

private const val LineMillis = 120

val OutputFormat = AudioFormat(SampleRate.toFloat(), 16, Channels, true, false)

interface AudioOutput {
    val queuedFrames: Int
    val isRunning: Boolean

    fun start()

    fun stop()

    fun flush()

    fun drain()

    fun write(data: ByteArray, length: Int)

    fun close()
}

class SpeakerOutput(device: String?) : AudioOutput {
    private val line: SourceDataLine = run {
        val info = device?.let { name -> AudioSystem.getMixerInfo().firstOrNull { it.name == name } }
        val line = if (info != null) AudioSystem.getSourceDataLine(OutputFormat, info) else AudioSystem.getSourceDataLine(OutputFormat)
        line.open(OutputFormat, SampleRate * LineMillis / 1000 * OutputFormat.frameSize)
        line
    }

    override val queuedFrames: Int get() = (line.bufferSize - line.available()) / OutputFormat.frameSize
    override val isRunning: Boolean get() = line.isRunning

    override fun start() = line.start()

    override fun stop() = line.stop()

    override fun flush() = line.flush()

    override fun drain() = line.drain()

    override fun write(data: ByteArray, length: Int) {
        line.write(data, 0, length)
    }

    override fun close() = line.close()
}

object AudioDevices {
    fun names(): List<String> = AudioSystem.getMixerInfo()
        .filter { info ->
            runCatching { AudioSystem.getMixer(info).isLineSupported(DataLine.Info(SourceDataLine::class.java, OutputFormat)) }.getOrDefault(false)
        }
        .map { it.name }
        .filterNot { it.startsWith("Port ") }
        .distinct()
}
