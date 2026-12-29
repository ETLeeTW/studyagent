package com.example.desktop

import com.example.ui.pomodoro.WhiteNoiseMode
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

interface PomodoroAudioEngine {
  fun start(mode: WhiteNoiseMode)

  fun setVolume(newVolume: Float)

  fun playCompletionChime()

  fun stop()

  fun release()
}

/**
 * Pure JVM audio synthesizer using [javax.sound.sampled] for white/pink/brown focus noise
 * and a soft completion chime. Gracefully no-ops in headless environments without audio lines.
 */
class DesktopAudioPlayer : PomodoroAudioEngine {
  private val isPlaying = AtomicBoolean(false)
  @Volatile private var currentMode: WhiteNoiseMode = WhiteNoiseMode.OFF
  @Volatile private var volume: Float = 0.28f
  private var audioThread: Thread? = null
  @Volatile private var activeLine: SourceDataLine? = null

  override fun start(mode: WhiteNoiseMode) {
    if (mode == WhiteNoiseMode.OFF) {
      stop()
      return
    }
    if (currentMode == mode && isPlaying.get()) return
    stop()
    currentMode = mode
    isPlaying.set(true)

    audioThread =
      thread(start = true, isDaemon = true, name = "DesktopPomodoroNoise") {
        val sampleRate = 22050f
        val format = AudioFormat(sampleRate, 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val line =
          runCatching {
            if (!AudioSystem.isLineSupported(info)) return@runCatching null
            (AudioSystem.getLine(info) as SourceDataLine).apply {
              open(format, 4096)
              start()
            }
          }.getOrNull()

        if (line == null) {
          isPlaying.set(false)
          return@thread
        }

        activeLine = line
        val samples = 1024
        val bytes = ByteArray(samples * 2)
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        var brownLast = 0.0

        try {
          while (isPlaying.get() && !Thread.currentThread().isInterrupted) {
            val vol = volume.coerceIn(0f, 1f)
            val modeNow = currentMode
            for (i in 0 until samples) {
              val white = Random.nextDouble() * 2.0 - 1.0
              val sample =
                when (modeNow) {
                  WhiteNoiseMode.WHITE -> white * 0.45
                  WhiteNoiseMode.PINK -> {
                    b0 = 0.997 * b0 + white * 0.029
                    b1 = 0.985 * b1 + white * 0.032
                    b2 = 0.950 * b2 + white * 0.048
                    (b0 + b1 + b2 + white * 0.184) * 0.35
                  }
                  WhiteNoiseMode.BROWN -> {
                    brownLast = (brownLast + (0.02 * white)) / 1.02
                    (brownLast * 3.5).coerceIn(-1.0, 1.0)
                  }
                  WhiteNoiseMode.OFF -> 0.0
                }
              val pcm =
                (sample * vol * Short.MAX_VALUE)
                  .toInt()
                  .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
              bytes[i * 2] = (pcm and 0xFF).toByte()
              bytes[i * 2 + 1] = ((pcm ushr 8) and 0xFF).toByte()
            }
            val written = runCatching { line.write(bytes, 0, bytes.size) }.getOrDefault(-1)
            if (written < 0) break
          }
        } finally {
          runCatching {
            line.stop()
            line.flush()
            line.close()
          }
          if (activeLine === line) {
            activeLine = null
          }
        }
      }
  }

  override fun setVolume(newVolume: Float) {
    volume = newVolume.coerceIn(0f, 1f)
  }

  override fun playCompletionChime() {
    thread(start = true, isDaemon = true, name = "DesktopPomodoroChime") {
      runCatching {
        val sampleRate = 22050
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) return@runCatching
        val durationMs = 420
        val count = (sampleRate * durationMs) / 1000
        val bytes = ByteArray(count * 2)
        for (i in 0 until count) {
          val t = i.toDouble() / sampleRate
          val freq = if (i < count / 2) 660.0 else 880.0
          val env = (1.0 - i.toDouble() / count).coerceIn(0.0, 1.0)
          val pcm =
            (sin(2.0 * PI * freq * t) * env * 0.25 * Short.MAX_VALUE)
              .toInt()
              .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          bytes[i * 2] = (pcm and 0xFF).toByte()
          bytes[i * 2 + 1] = ((pcm ushr 8) and 0xFF).toByte()
        }
        val line = AudioSystem.getLine(info) as SourceDataLine
        line.open(format, bytes.size)
        line.start()
        line.write(bytes, 0, bytes.size)
        line.drain()
        line.stop()
        line.close()
      }
    }
  }

  override fun stop() {
    isPlaying.set(false)
    currentMode = WhiteNoiseMode.OFF
    val t = audioThread
    audioThread = null
    t?.interrupt()
    val line = activeLine
    activeLine = null
    if (line != null) {
      runCatching {
        line.stop()
        line.flush()
      }
    }
  }

  override fun release() {
    stop()
  }
}
