package com.example.ui.pomodoro

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class WhiteNoiseMode(val label: String) {
  OFF("關閉"),
  WHITE("白噪音"),
  PINK("粉紅"),
  BROWN("褐噪音"),
}

/**
 * Pure local noise & completion chime synthesizer using [AudioTrack] with zero streaming or
 * external media dependencies. Gracefully degrades on headless/Robolectric environments.
 */
class PomodoroWhiteNoisePlayer {
  private val isPlaying = AtomicBoolean(false)
  @Volatile private var currentMode: WhiteNoiseMode = WhiteNoiseMode.OFF
  @Volatile private var volume: Float = 0.28f
  private var audioThread: Thread? = null
  private var audioTrack: AudioTrack? = null

  fun start(mode: WhiteNoiseMode) {
    if (mode == WhiteNoiseMode.OFF) {
      stop()
      return
    }
    if (currentMode == mode && isPlaying.get()) return
    stop()
    currentMode = mode
    isPlaying.set(true)

    audioThread =
      thread(start = true, isDaemon = true, name = "PomodoroNoiseSynth") {
        val sampleRate = 22050
        val minBuf =
          runCatching {
            AudioTrack.getMinBufferSize(
              sampleRate,
              AudioFormat.CHANNEL_OUT_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            )
          }.getOrDefault(0)
        if (minBuf <= 0) {
          isPlaying.set(false)
          return@thread
        }

        val track =
          runCatching {
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(sampleRate)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setBufferSizeInBytes(minBuf * 2)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()
          }.getOrNull()

        if (track == null) {
          isPlaying.set(false)
          return@thread
        }

        audioTrack = track
        runCatching { track.play() }

        val buffer = ShortArray(1024)
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        var brownLast = 0.0

        while (isPlaying.get()) {
          val vol = volume.coerceIn(0f, 1f)
          for (i in buffer.indices) {
            val white = Random.nextDouble() * 2.0 - 1.0
            val sample =
              when (currentMode) {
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
            buffer[i] = (sample * vol * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
          }
          val written = runCatching { track.write(buffer, 0, buffer.size) }.getOrDefault(-1)
          if (written < 0) break
        }

        runCatching {
          track.stop()
          track.release()
        }
        if (audioTrack === track) {
          audioTrack = null
        }
      }
  }

  fun setVolume(newVolume: Float) {
    volume = newVolume.coerceIn(0f, 1f)
  }

  fun playCompletionChime() {
    thread(start = true, isDaemon = true, name = "PomodoroChime") {
      runCatching {
        val sampleRate = 22050
        val durationMs = 420
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        for (i in 0 until count) {
          val t = i.toDouble() / sampleRate
          val freq = if (i < count / 2) 660.0 else 880.0
          val env = (1.0 - i.toDouble() / count).coerceIn(0.0, 1.0)
          samples[i] = (sin(2.0 * PI * freq * t) * env * 0.25 * Short.MAX_VALUE).toInt().toShort()
        }
        val track =
          AudioTrack.Builder()
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            )
            .setAudioFormat(
              AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.play()
        Thread.sleep(durationMs + 100L)
        track.stop()
        track.release()
      }
    }
  }

  fun stop() {
    isPlaying.set(false)
    currentMode = WhiteNoiseMode.OFF
    val t = audioThread
    audioThread = null
    t?.interrupt()
    val tr = audioTrack
    audioTrack = null
    if (tr != null) {
      runCatching {
        tr.pause()
        tr.flush()
      }
    }
  }

  fun release() {
    stop()
  }
}
