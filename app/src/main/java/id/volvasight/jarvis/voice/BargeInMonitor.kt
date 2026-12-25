package id.volvasight.jarvis.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import kotlin.math.sqrt

/**
 * Barge-in: saat Jarvis bicara, mic tetap mengawasi suara Kyra menyela.
 * Pendekatan Android yang benar untuk voice call:
 * - AudioRecord VOICE_COMMUNICATION + AcousticEchoCanceler (bila HP
 *   mendukung) supaya suara TTS Jarvis sendiri teredam dari mic.
 * - Abaikan 800 ms pertama (TTS baru mulai, gema paling keras).
 * - Sela hanya bila suara keras berkelanjutan >= 400 ms di atas ambang
 *   tinggi, jadi gema sisa tidak memotong Jarvis sendiri.
 * Audio tidak disimpan/dikirim, hanya RMS untuk deteksi.
 */
class BargeInMonitor {
    @Volatile private var running = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(onBargeIn: () -> Unit) {
        stop()
        running = true
        thread = Thread {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) return@Thread
            val rec = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, minBuf * 2,
                )
            } catch (e: Exception) {
                return@Thread
            }
            var aec: AcousticEchoCanceler? = null
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }
                rec.startRecording()
                val buf = ShortArray(rate / 10) // 100 ms
                val startedAt = System.currentTimeMillis()
                var loudMs = 0
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    if (System.currentTimeMillis() - startedAt < 800) continue
                    var sum = 0.0
                    for (i in 0 until n) {
                        val v = buf[i] / 32768.0
                        sum += v * v
                    }
                    val rms = sqrt(sum / n)
                    // Ambang tinggi: suara Kyra dekat HP jauh lebih keras
                    // dari gema TTS yang sudah diredam AEC.
                    if (rms > 0.18) {
                        loudMs += 100
                        if (loudMs >= 400) {
                            running = false
                            onBargeIn()
                            break
                        }
                    } else {
                        loudMs = 0
                    }
                }
            } catch (e: Exception) {
                // Mic tidak bisa dibuka paralel di OEM ini: barge-in suara
                // mati diam-diam, STOP tombol/gestur tetap jalan.
            } finally {
                try { rec.stop() } catch (e: Exception) {}
                rec.release()
                aec?.release()
            }
        }.apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        thread = null
    }
}
