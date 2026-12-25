package id.volvasight.jarvis.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Preset otak. Base URL/model tetap bisa diedit Kyra di Pengaturan. */
enum class BrainPreset(val label: String, val defaultBaseUrl: String, val baseHint: String, val modelHint: String) {
    NINE_ROUTER("9router", "", "http://IP-tailscale-laptop:20128/v1", "nama combo/model di 9router"),
    OPEN_ROUTER("OpenRouter", "https://openrouter.ai/api/v1", "https://openrouter.ai/api/v1", "mis. deepseek/deepseek-chat"),
    CUSTOM("Custom", "", "https://…/v1", "nama model"),
}

data class JarvisSettings(
    val preset: BrainPreset = BrainPreset.NINE_ROUTER,
    val baseUrl: String = "",
    val brainApiKey: String = "",
    val model: String = "",
    val memoraUrl: String = "",
    val memoraApiKey: String = "",
    val ttsOn: Boolean = true,
    /** "cewek" atau "cowok". */
    val voiceGender: String = "cewek",
    /** "online" = suara neural Microsoft Edge (teks dikirim ke Microsoft); selain itu TTS bawaan HP. */
    val voiceEngine: String = "online",
    val voiceRate: Float = 0.98f,
    val voicePitch: Float = 1.0f,
    val orbStyle: Int = 1,
    val dengarTerus: Boolean = false,
    /** Hanya tanggapi suara pemilik (verifikasi pembicara sherpa-onnx). Default mati. */
    val hanyaSuaraSaya: Boolean = false,
    /** Threshold cosine verifikasi suara; bawaan contoh resmi sherpa-onnx 0.6. */
    val speakerThreshold: Float = 0.6f,
    val micSelaluOn: Boolean = true,
    val officeBaseUrl: String = "https://musetalk-room.untolds.workers.dev",
    val officeName: String = "jarvis",
    val officeToken: String = "",
    val pantauGrup: Boolean = false,
) {
    val brainReady: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank()
    val memoraReady: Boolean get() = memoraUrl.isNotBlank()
}

/**
 * Enkripsi secret dengan AES/GCM, kuncinya di Android Keystore (tidak bisa diekspor).
 * Pola dari SecretCipher Maid Native (MIT), ditulis ulang: kalau Keystore gagal,
 * penyimpanan DITOLAK — jangan pernah diam-diam menyimpan key polos.
 */
object SecretCipher {
    private const val ALIAS = "jarvis-secret-key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    class Unavailable(cause: Throwable) : Exception(
        "Keystore HP tidak bisa melindungi secret, jadi API key tidak disimpan. Coba lagi ya Kyra.",
        cause,
    )

    fun encode(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = cipher.iv
            val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(iv + body, Base64.NO_WRAP)
        } catch (e: Exception) {
            throw Unavailable(e)
        }
    }

    fun decode(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, 12)
            val body = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (e: Exception) {
            // Key lama tidak terbaca (mis. Keystore ter-reset): anggap kosong,
            // Kyra isi ulang. Jangan crash.
            ""
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis-settings", Context.MODE_PRIVATE)

    fun load(): JarvisSettings = JarvisSettings(
        preset = runCatching {
            BrainPreset.valueOf(prefs.getString(KEY_PRESET, BrainPreset.NINE_ROUTER.name)!!)
        }.getOrDefault(BrainPreset.NINE_ROUTER),
        baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
        brainApiKey = SecretCipher.decode(prefs.getString(KEY_BRAIN_KEY, "") ?: ""),
        model = prefs.getString(KEY_MODEL, "") ?: "",
        memoraUrl = prefs.getString(KEY_MEMORA_URL, "") ?: "",
        memoraApiKey = SecretCipher.decode(prefs.getString(KEY_MEMORA_KEY, "") ?: ""),
        ttsOn = prefs.getBoolean(KEY_TTS, true),
        voiceGender = prefs.getString(KEY_VOICE_GENDER, "cewek") ?: "cewek",
        voiceEngine = prefs.getString(KEY_VOICE_ENGINE, "online") ?: "online",
        voiceRate = prefs.getFloat(KEY_VOICE_RATE, 0.98f),
        voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f),
        orbStyle = prefs.getInt(KEY_ORB_STYLE, 1),
        dengarTerus = prefs.getBoolean(KEY_DENGAR, false),
        hanyaSuaraSaya = prefs.getBoolean(KEY_HANYA_SUARA, false),
        speakerThreshold = prefs.getFloat(KEY_SPEAKER_THRESHOLD, 0.6f),
        micSelaluOn = prefs.getBoolean(KEY_MIC_SELALU, true),
        officeBaseUrl = prefs.getString(KEY_OFFICE_URL, "https://musetalk-room.untolds.workers.dev")
            ?: "https://musetalk-room.untolds.workers.dev",
        officeName = prefs.getString(KEY_OFFICE_NAME, "jarvis") ?: "jarvis",
        officeToken = SecretCipher.decode(prefs.getString(KEY_OFFICE_TOKEN, "") ?: ""),
        pantauGrup = prefs.getBoolean(KEY_PANTAU, false),
    )

    /** Melempar [SecretCipher.Unavailable] kalau enkripsi gagal; tidak ada yang tersimpan. */
    fun save(settings: JarvisSettings) {
        val brainKey = SecretCipher.encode(settings.brainApiKey.trim())
        val memoraKey = SecretCipher.encode(settings.memoraApiKey.trim())
        val officeToken = SecretCipher.encode(settings.officeToken.trim())
        prefs.edit()
            .putString(KEY_PRESET, settings.preset.name)
            .putString(KEY_BASE_URL, settings.baseUrl.trim().trimEnd('/'))
            .putString(KEY_BRAIN_KEY, brainKey)
            .putString(KEY_MODEL, settings.model.trim())
            .putString(KEY_MEMORA_URL, settings.memoraUrl.trim())
            .putString(KEY_MEMORA_KEY, memoraKey)
            .putBoolean(KEY_TTS, settings.ttsOn)
            .putString(KEY_VOICE_GENDER, settings.voiceGender)
            .putString(KEY_VOICE_ENGINE, settings.voiceEngine)
            .putFloat(KEY_VOICE_RATE, settings.voiceRate)
            .putFloat(KEY_VOICE_PITCH, settings.voicePitch)
            .putInt(KEY_ORB_STYLE, settings.orbStyle)
            .putBoolean(KEY_DENGAR, settings.dengarTerus)
            .putBoolean(KEY_HANYA_SUARA, settings.hanyaSuaraSaya)
            .putFloat(KEY_SPEAKER_THRESHOLD, settings.speakerThreshold)
            .putBoolean(KEY_MIC_SELALU, settings.micSelaluOn)
            .putString(KEY_OFFICE_URL, settings.officeBaseUrl.trim().trimEnd('/'))
            .putString(KEY_OFFICE_NAME, settings.officeName.trim().ifBlank { "jarvis" })
            .putString(KEY_OFFICE_TOKEN, officeToken)
            .putBoolean(KEY_PANTAU, settings.pantauGrup)
            .apply()
    }

    /**
     * Embedding suara pemilik, terenkripsi AES/GCM Keystore (SecretCipher).
     * Rekaman mentah tidak pernah disimpan. Format polos sebelum enkripsi:
     * float dipisah koma.
     */
    fun saveOwnerEmbedding(embedding: FloatArray) {
        val plain = embedding.joinToString(",")
        prefs.edit().putString(KEY_OWNER_EMBEDDING, SecretCipher.encode(plain)).apply()
    }

    fun ownerEmbedding(): FloatArray? {
        val plain = SecretCipher.decode(prefs.getString(KEY_OWNER_EMBEDDING, "") ?: "")
        if (plain.isBlank()) return null
        val values = plain.split(",").mapNotNull { it.toFloatOrNull() }
        return if (values.isEmpty()) null else values.toFloatArray()
    }

    fun hasOwnerEmbedding(): Boolean =
        (prefs.getString(KEY_OWNER_EMBEDDING, "") ?: "").isNotBlank()

    fun clearOwnerEmbedding() {
        prefs.edit().remove(KEY_OWNER_EMBEDDING)
            .putBoolean(KEY_HANYA_SUARA, false).apply()
    }

    fun allowedApps(): Set<String> =
        prefs.getStringSet(KEY_ALLOWED_APPS, emptySet()) ?: emptySet()

    fun allowApp(pkg: String) {
        prefs.edit().putStringSet(KEY_ALLOWED_APPS, allowedApps() + pkg).apply()
    }

    fun resetAllowedApps() {
        prefs.edit().remove(KEY_ALLOWED_APPS).apply()
    }

    fun officeCursor(): Long = prefs.getLong(KEY_OFFICE_CURSOR, 0L)

    fun saveOfficeCursor(cursor: Long) {
        prefs.edit().putLong(KEY_OFFICE_CURSOR, cursor).apply()
    }

    private companion object {
        const val KEY_ALLOWED_APPS = "allowed_apps"
        const val KEY_OFFICE_CURSOR = "office_cursor"
        const val KEY_PRESET = "preset"
        const val KEY_BASE_URL = "base_url"
        const val KEY_BRAIN_KEY = "brain_key_enc"
        const val KEY_MODEL = "model"
        const val KEY_MEMORA_URL = "memora_url"
        const val KEY_MEMORA_KEY = "memora_key_enc"
        const val KEY_TTS = "tts_on"
        const val KEY_VOICE_GENDER = "voice_gender"
        const val KEY_VOICE_ENGINE = "voice_engine"
        const val KEY_VOICE_RATE = "voice_rate"
        const val KEY_VOICE_PITCH = "voice_pitch"
        const val KEY_ORB_STYLE = "orb_style"
        const val KEY_DENGAR = "dengar_terus"
        const val KEY_MIC_SELALU = "mic_selalu_on"
        const val KEY_OFFICE_URL = "office_url"
        const val KEY_OFFICE_NAME = "office_name"
        const val KEY_OFFICE_TOKEN = "office_token_enc"
        const val KEY_PANTAU = "pantau_grup"
        const val KEY_HANYA_SUARA = "hanya_suara_saya"
        const val KEY_SPEAKER_THRESHOLD = "speaker_threshold"
        const val KEY_OWNER_EMBEDDING = "owner_embedding_enc"
    }
}
