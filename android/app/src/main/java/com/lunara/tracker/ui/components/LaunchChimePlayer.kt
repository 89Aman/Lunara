package com.lunara.tracker.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Plays a gentle, warm celestial chord on app launch using synthesized sine harmonics.
 * Respects silent/vibrate ringer modes and fails safely on devices without audio output.
 */
object LaunchChimePlayer {

    suspend fun playWarmLaunchChime(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return@runCatching
            }

            val sampleRate = 22_050
            val durationSec = 0.95
            val numSamples = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(numSamples)

            // Warm Cmaj7-inspired celestial bell tones (C5, E5, G5, B5) with staggered soft entries.
            val notes = listOf(
                Triple(523.25, 0.00, 0.34),
                Triple(659.25, 0.07, 0.26),
                Triple(783.99, 0.14, 0.22),
                Triple(987.77, 0.21, 0.16)
            )

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                for ((freq, startSec, amp) in notes) {
                    val localT = t - startSec
                    if (localT >= 0.0) {
                        val attack = (localT / 0.035).coerceAtMost(1.0)
                        val decay = exp(-localT * 4.2)
                        val fundamental = sin(2.0 * PI * freq * localT)
                        val warmOvertone = 0.22 * sin(2.0 * PI * (freq * 2.0) * localT) * exp(-localT * 6.5)
                        sample += amp * attack * decay * (fundamental + warmOvertone)
                    }
                }
                val scaled = (sample * 0.45 * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i] = scaled.toShort()
            }

            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf, pcm.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((durationSec * 1000).toLong() + 80L)
            track.stop()
            track.release()
        }
    }
}
