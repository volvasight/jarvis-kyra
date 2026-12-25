package id.volvasight.jarvis.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingManager
import kotlin.math.sqrt

/**
 * Verifikasi pembicara (privasi pemilik HP): Jarvis hanya menanggapi suara
 * pemiliknya. Mesin: sherpa-onnx (k2-fsa, Apache-2.0) SpeakerEmbeddingExtractor
 * + SpeakerEmbeddingManager.verify, model 3D-Speaker ERes2Net base 16 kHz
 * (Apache-2.0) di assets. Semua proses di perangkat; rekaman mentah tidak
 * disimpan dan tidak dikirim ke mana pun — yang disimpan hanya embedding
 * terenkripsi Keystore (lihat SettingsStore).
 *
 * API mengikuti contoh resmi k2-fsa/sherpa-onnx (kotlin-api/Speaker.kt dan
 * android/SherpaOnnxSpeakerIdentification): extractor dari AssetManager,
 * stream.acceptWaveform(samples, 16000), inputFinished(), compute(stream),
 * manager.verify(nama, embedding, threshold). Contoh resmi memakai
 * threshold cosine 0.6.
 */
object SpeakerVerifier {
    const val MODEL_ASSET = "3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx"
    const val SAMPLE_RATE = 16000

    /** Threshold bawaan contoh resmi sherpa-onnx. */
    const val DEFAULT_THRESHOLD = 0.6f

    /** Di bawah ~1 detik embedding tidak stabil; tolak jujur. */
    const val MIN_SAMPLES = SAMPLE_RATE

    private var extractor: SpeakerEmbeddingExtractor? = null

    @Synchronized
    private fun extractor(context: Context): SpeakerEmbeddingExtractor =
        extractor ?: SpeakerEmbeddingExtractor(
            assetManager = context.applicationContext.assets,
            config = SpeakerEmbeddingExtractorConfig(
                model = MODEL_ASSET,
                numThreads = 2,
                debug = false,
                provider = "cpu",
            ),
        ).also { extractor = it }

    /** Embedding dari sampel float -1..1 @16 kHz, atau null bila audio terlalu pendek/gagal. */
    fun embedding(context: Context, samples: FloatArray): FloatArray? {
        if (samples.size < MIN_SAMPLES) return null
        return runCatching {
            val ext = extractor(context)
            val stream = ext.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                stream.inputFinished()
                if (!ext.isReady(stream)) return null
                ext.compute(stream)
            } finally {
                stream.release()
            }
        }.getOrNull()
    }

    /** Skor cosine 0..1 (untuk ditampilkan); keputusan akhir memakai manager.verify. */
    fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom == 0.0) 0f else (dot / denom).toFloat()
    }

    /**
     * Audio verifikasi layak dinilai? Kosong/terlalu pendek/nyaris senyap
     * (RMS+peak di bawah lantai) berarti jalur AudioRecord paralel bisu di
     * HP ini (kejadian nyata di HP Kyra: skor persis 0,00 berulang) —
     * bukan bukti suara orang lain.
     */
    fun audioUsable(samples: FloatArray): Boolean {
        if (samples.size < MIN_SAMPLES) return false
        var sumSq = 0.0
        var peak = 0f
        for (v in samples) {
            sumSq += v * v
            val a = kotlin.math.abs(v)
            if (a > peak) peak = a
        }
        val rms = sqrt(sumSq / samples.size)
        return rms > 0.003 && peak > 0.02f
    }

    /** Skor cosine untuk tombol "Tes suaraku"; null bila audio tidak layak/model gagal. */
    fun score(context: Context, ownerEmbedding: FloatArray, samples: FloatArray): Float? {
        if (!audioUsable(samples)) return null
        val candidate = embedding(context, samples) ?: return null
        if (candidate.size != ownerEmbedding.size) return null
        return cosine(ownerEmbedding, candidate)
    }

    /**
     * FAIL-SAFE (perbaikan tes HP Kyra): audio kosong/terlalu pendek/skor
     * persis 0 = verifikasi DILEWATI ([VerifyResult.skipped]=true), perintah
     * tetap jalan dan dicatat — jangan menolak pemilik gara-gara mic paralel
     * bisu. Penolakan hanya bila ada audio nyata dan skor di bawah threshold.
     */
    fun verify(
        context: Context,
        ownerEmbedding: FloatArray,
        samples: FloatArray,
        threshold: Float,
    ): VerifyResult {
        if (!audioUsable(samples)) {
            return VerifyResult(false, 0f, "audio verifikasi kosong", skipped = true)
        }
        val candidate = embedding(context, samples)
            ?: return VerifyResult(false, 0f, "model gagal memproses audio", skipped = true)
        if (candidate.size != ownerEmbedding.size) {
            return VerifyResult(false, 0f, "dimensi embedding tidak sama, daftar ulang suara")
        }
        val score = cosine(ownerEmbedding, candidate)
        val ok = runCatching {
            val manager = SpeakerEmbeddingManager(dim = ownerEmbedding.size)
            try {
                manager.add(OWNER_NAME, ownerEmbedding)
                manager.verify(OWNER_NAME, candidate, threshold)
            } finally {
                manager.release()
            }
        }.getOrDefault(false)
        if (!ok && score == 0f) {
            return VerifyResult(false, 0f, "skor persis 0, audio dianggap kosong", skipped = true)
        }
        return VerifyResult(ok, score, if (ok) "suara pemilik" else "suara tidak dikenali")
    }

    /** Rata-rata embedding enrollment lalu dinormalisasi. */
    fun averageEmbedding(embeddings: List<FloatArray>): FloatArray? {
        if (embeddings.isEmpty()) return null
        val dim = embeddings.first().size
        if (embeddings.any { it.size != dim }) return null
        val avg = FloatArray(dim)
        for (e in embeddings) for (i in 0 until dim) avg[i] += e[i]
        var norm = 0.0
        for (i in 0 until dim) {
            avg[i] = avg[i] / embeddings.size
            norm += avg[i] * avg[i]
        }
        norm = sqrt(norm)
        if (norm == 0.0) return null
        for (i in 0 until dim) avg[i] = (avg[i] / norm).toFloat()
        return avg
    }

    data class VerifyResult(val ok: Boolean, val score: Float, val reason: String, val skipped: Boolean = false)

    private const val OWNER_NAME = "pemilik"
}

/**
 * Rekam mic mentah 16 kHz mono PCM16 untuk verifikasi/enrollment.
 * SpeechRecognizer Android tidak memberi akses audio mentah, jadi saat
 * "Hanya suara saya" aktif Jarvis merekam jalur AudioRecord ini BERSAMAAN
 * dengan recognizer, lalu memverifikasi sebelum perintah dijalankan.
 * Trade-off jujur: sebagian HP/OEM tidak mengizinkan dua klien mic sekaligus
 * (salah satu bisa bisu) — kalau audio verifikasi kosong, verifikasi
 * DILEWATI (fail-safe) dan perintah tetap jalan, bukan ditolak.
 * Sampel hanya di memori, dibuang setelah verifikasi.
 */
class MicCapture {
    private var recorder: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var capturing = false
    private val chunks = mutableListOf<FloatArray>()
    private var totalSamples = 0

    /** Mulai merekam; false bila mic tidak bisa dibuka. Butuh izin RECORD_AUDIO. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        stop()
        synchronized(chunks) { chunks.clear(); totalSamples = 0 }
        val minBuffer = AudioRecord.getMinBufferSize(
            SpeakerVerifier.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) return false
        val rec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SpeakerVerifier.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, SpeakerVerifier.SAMPLE_RATE),
            )
        }.getOrNull() ?: return false
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        recorder = rec
        capturing = true
        rec.startRecording()
        thread = Thread {
            val buffer = ShortArray(1600) // 0,1 detik
            while (capturing) {
                val read = rec.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val floats = FloatArray(read) { buffer[it] / 32768f }
                    synchronized(chunks) {
                        chunks.add(floats)
                        totalSamples += read
                        // Batas memori: simpan maks ~30 detik terakhir.
                        while (totalSamples > SpeakerVerifier.SAMPLE_RATE * 30 && chunks.size > 1) {
                            totalSamples -= chunks.removeAt(0).size
                        }
                    }
                } else if (read < 0) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }
        return true
    }

    /** Berhenti dan kembalikan sampel float -1..1 (boleh kosong). */
    fun stop(): FloatArray {
        capturing = false
        thread?.join(500)
        thread = null
        recorder?.let {
            runCatching { it.stop() }
            it.release()
        }
        recorder = null
        synchronized(chunks) {
            val out = FloatArray(totalSamples)
            var pos = 0
            for (chunk in chunks) {
                chunk.copyInto(out, pos)
                pos += chunk.size
            }
            chunks.clear()
            totalSamples = 0
            return out
        }
    }

    val isCapturing: Boolean get() = capturing
}
