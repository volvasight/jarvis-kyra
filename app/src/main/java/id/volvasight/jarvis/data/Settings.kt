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

/**
 * Satu profil otak tersimpan. Kyra bisa menyimpan banyak (OpenCode, NVIDIA,
 * 9router, OpenRouter, Custom, …); urutan daftar = urutan prioritas failover.
 * API key hanya hidup di memori + terenkripsi Keystore saat disimpan.
 */
data class BrainProfile(
    val id: String,
    val name: String = "Otak baru",
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val enabled: Boolean = true,
) {
    val ready: Boolean get() = enabled && baseUrl.isNotBlank() && model.isNotBlank()
    val displayName: String get() = name.ifBlank { "Otak" }
}

/**
 * Preset gaya suara karakter. JUJUR: ini preset gaya (voice neural Gadis/Ardi
 * + pitch/rate) yang terinspirasi karakter film, BUKAN kloning suara aktornya.
 * KUSTOM = gender/pitch/rate manual dari slider Kyra.
 */
enum class VoicePreset(
    val label: String, val desc: String,
    val gender: String, val pitch: Float, val rate: Float, val edgeVoice: String,
) {
    JARVIS("JARVIS", "Cowok tenang berwibawa (Andrew)", "cowok", 0.92f, 0.97f, "en-US-AndrewMultilingualNeural"),
    FRIDAY("FRIDAY", "Cewek cerdas sigap (Ava)", "cewek", 1.0f, 1.05f, "en-US-AvaMultilingualNeural"),
    ULTRON("ULTRON", "Cowok dalam dingin (Brian)", "cowok", 0.78f, 0.9f, "en-US-BrianMultilingualNeural"),
    LEMBUT("Lembut", "Cewek lembut pelan (Emma)", "cewek", 1.04f, 0.93f, "en-US-EmmaMultilingualNeural"),
    SEKSI("Seksi", "Cewek dewasa percaya diri (Ava)", "cewek", 0.94f, 0.94f, "en-US-AvaMultilingualNeural"),
    KUSTOM("Kustom", "Voice library + slider manual", "", 1.0f, 1.0f, ""),
}

/**
 * Satu server MCP tersimpan (Streamable HTTP). Memora adalah entri pertama
 * hasil migrasi; Kyra bisa menambah MCP lain. API key/bearer hanya hidup di
 * memori + terenkripsi Keystore. [safeTools] = tool yang Kyra tandai boleh
 * langsung (tool berisiko tetap selalu minta izin, lihat McpRisk).
 * [knownTools] = nama tool terakhir terlihat saat Tes, untuk UI izin per tool.
 */
data class McpServer(
    val id: String,
    val name: String = "MCP baru",
    val url: String = "",
    val apiKey: String = "",
    val enabled: Boolean = true,
    val isMemora: Boolean = false,
    val safeTools: Set<String> = emptySet(),
    val knownTools: List<String> = emptyList(),
) {
    val ready: Boolean get() = enabled && url.isNotBlank()
    val displayName: String get() = name.ifBlank { "MCP" }
    /** Prefix nama tool ke otak, mis. memora__search_memory. */
    val slug: String get() = displayName.lowercase()
        .replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "mcp" }
}


/**
 * Library suara neural Microsoft Edge (readaloud) yang bisa dipilih Kyra.
 * Riset 2026-12-25: id-ID resmi hanya Gadis/Ardi; tetangga serumpun
 * (Jawa/Sunda) + multilingual en-US bisa membaca teks Indonesia
 * (aksennya beda-beda, Kyra dengar contohnya lalu pilih). Nama voice
 * diverifikasi dari daftar voice Microsoft/edge-tts.
 */
data class EdgeVoice(val id: String, val label: String, val desc: String, val lang: String)
val EDGE_VOICE_LIBRARY = listOf(
    EdgeVoice("", "Otomatis (preset)", "Ikut preset karakter di bawah", "en-US"),
    EdgeVoice("jv-ID-SitiNeural", "Siti", "Cewek Jawa, halus", "jv-ID"),
    EdgeVoice("jv-ID-DimasNeural", "Dimas", "Cowok Jawa, halus", "jv-ID"),
    EdgeVoice("su-ID-TutiNeural", "Tuti", "Cewek Sunda, ramah", "su-ID"),
    EdgeVoice("su-ID-JajangNeural", "Jajang", "Cowok Sunda, ramah", "su-ID"),
    EdgeVoice("en-US-AvaMultilingualNeural", "Ava", "Cewek multilingual, natural modern", "en-US"),
    EdgeVoice("en-US-AndrewMultilingualNeural", "Andrew", "Cowok multilingual, hangat modern", "en-US"),
    EdgeVoice("en-US-BrianMultilingualNeural", "Brian", "Cowok multilingual, santai", "en-US"),
    EdgeVoice("en-US-EmmaMultilingualNeural", "Emma", "Cewek multilingual, ceria", "en-US"),
)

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
    /** Voice Edge pilihan dari library; kosong = otomatis Gadis/Ardi ikut preset. */
    val edgeVoiceId: String = "en-US-AndrewMultilingualNeural",
    /** TTS berbayar opsional: "elevenlabs"/"openai", key+voice id milik Kyra. */
    val ttsProvider: String = "",
    val ttsApiKey: String = "",
    val ttsVoiceId: String = "",
    val voiceRate: Float = 0.98f,
    val voicePitch: Float = 1.0f,
    val orbStyle: Int = 1,
    val dengarTerus: Boolean = false,
    /** Hanya tanggapi suara pemilik (verifikasi pembicara sherpa-onnx). Default mati. */
    val hanyaSuaraSaya: Boolean = false,
    /** Threshold cosine verifikasi suara; bawaan contoh resmi sherpa-onnx 0.6. */
    val speakerThreshold: Float = 0.6f,
    /** Enrollment sudah terbukti cocok sekali lewat "Tes suaraku" (skor >= threshold). */
    val speakerVerified: Boolean = false,
    val micSelaluOn: Boolean = true,
    /** Navbar+header+baris mic sembunyi otomatis di layar Ngobrol. Default on. */
    val navbarAutoHide: Boolean = true,
    val officeBaseUrl: String = "https://musetalk-room.untolds.workers.dev",
    val officeName: String = "jarvis",
    val officeToken: String = "",
    val pantauGrup: Boolean = false,
    /** Mode "Tanya Paijo": relay pertanyaan ke Paijo asli lewat grup Kantor. */
    val tanyaPaijo: Boolean = true,
    /** Daftar profil otak urut prioritas; yang aktif+siap dicoba berurutan (failover). */
    val brains: List<BrainProfile> = emptyList(),
    /** Server MCP tersimpan; Memora entri pertama hasil migrasi. */
    val mcpServers: List<McpServer> = emptyList(),
    val voicePreset: VoicePreset = VoicePreset.KUSTOM,
    /** Token GitHub read-only untuk update dari Releases repo private. Terenkripsi. */
    val updateGithubToken: String = "",
    /** Token GitHub coding (Contents/PR/Actions). Kosong = pakai token update. Terenkripsi. */
    val codingGithubToken: String = "",
    /** Terakhir cek update otomatis (epoch ms); maks 1x/jam saat app dibuka. */
    val lastUpdateCheckAt: Long = 0L,
    /** Baca notifikasi (NotificationListener). Default mati. */
    val notifBacaOn: Boolean = false,
    /** Aplikasi yang boleh dibaca notifikasinya. Default kosong = tidak ada. */
    val notifAllowlist: Set<String> = emptySet(),
    /** Kata kunci notifikasi penting, pisah koma. */
    val notifKataPenting: String = "",
    /** Umumkan notifikasi penting dengan suara bila Jarvis terbuka. */
    val notifUmumkanPenting: Boolean = false,
    /** Briefing pagi terjadwal. Default mati. */
    val briefingOn: Boolean = false,
    val briefingJam: Int = 7,
    val briefingMenit: Int = 0,
) {
    /** Profil yang benar-benar dicoba, urut prioritas. */
    val activeBrains: List<BrainProfile> get() = brains.filter { it.ready }
    val brainReady: Boolean get() = activeBrains.isNotEmpty()
    val activeMcpServers: List<McpServer> get() = mcpServers.filter { it.ready }
    val memoraServer: McpServer? get() = mcpServers.firstOrNull { it.isMemora }
    val memoraReady: Boolean get() = memoraServer?.ready ?: memoraUrl.isNotBlank()
    val effCodingToken: String get() = codingGithubToken.ifBlank { updateGithubToken }

    // Suara efektif: preset karakter menimpa gender/pitch/rate manual.
    val effVoiceGender: String
        get() = if (voicePreset == VoicePreset.KUSTOM) voiceGender else voicePreset.gender
    val effVoicePitch: Float
        get() = if (voicePreset == VoicePreset.KUSTOM) voicePitch else voicePreset.pitch
    val effVoiceRate: Float
        get() = if (voicePreset == VoicePreset.KUSTOM) voiceRate else voicePreset.rate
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

    fun load(): JarvisSettings {
        val legacyPreset = runCatching {
            BrainPreset.valueOf(prefs.getString(KEY_PRESET, BrainPreset.NINE_ROUTER.name)!!)
        }.getOrDefault(BrainPreset.NINE_ROUTER)
        val legacyBase = prefs.getString(KEY_BASE_URL, "") ?: ""
        val legacyModel = prefs.getString(KEY_MODEL, "") ?: ""
        val legacyKey = SecretCipher.decode(prefs.getString(KEY_BRAIN_KEY, "") ?: "")
        // Daftar profil terenkripsi; belum ada (v0.3.x) -> migrasi profil lama
        // jadi profil pertama, tanpa Kyra mengisi ulang.
        val brains = decodeBrains(
            SecretCipher.decode(prefs.getString(KEY_BRAINS, "") ?: ""),
        ).ifEmpty {
            if (legacyBase.isNotBlank() || legacyModel.isNotBlank() || legacyKey.isNotBlank()) {
                listOf(
                    BrainProfile(
                        id = "migrasi-1", name = legacyPreset.label,
                        baseUrl = legacyBase, apiKey = legacyKey, model = legacyModel,
                    ),
                )
            } else emptyList()
        }
        val legacyMemoraUrl = prefs.getString(KEY_MEMORA_URL, "") ?: ""
        val legacyMemoraKey = SecretCipher.decode(prefs.getString(KEY_MEMORA_KEY, "") ?: "")
        val mcpServers = decodeMcpServers(
            SecretCipher.decode(prefs.getString(KEY_MCP_SERVERS, "") ?: ""),
        ).ifEmpty {
            if (legacyMemoraUrl.isNotBlank() || legacyMemoraKey.isNotBlank()) {
                listOf(
                    McpServer(
                        id = "memora", name = "Memora",
                        url = legacyMemoraUrl, apiKey = legacyMemoraKey, isMemora = true,
                    ),
                )
            } else emptyList()
        }
        return JarvisSettings(
        preset = legacyPreset,
        baseUrl = legacyBase,
        brainApiKey = legacyKey,
        model = legacyModel,
        memoraUrl = legacyMemoraUrl,
        memoraApiKey = legacyMemoraKey,
        ttsOn = prefs.getBoolean(KEY_TTS, true),
        voiceGender = prefs.getString(KEY_VOICE_GENDER, "cewek") ?: "cewek",
        voiceEngine = prefs.getString(KEY_VOICE_ENGINE, "online") ?: "online",
        edgeVoiceId = prefs.getString(KEY_EDGE_VOICE, "en-US-AndrewMultilingualNeural") ?: "",
        ttsProvider = prefs.getString(KEY_TTS_PROVIDER, "") ?: "",
        ttsApiKey = SecretCipher.decode(prefs.getString(KEY_TTS_KEY, "") ?: ""),
        ttsVoiceId = prefs.getString(KEY_TTS_VOICE_ID, "") ?: "",
        voiceRate = prefs.getFloat(KEY_VOICE_RATE, 0.98f),
        voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f),
        orbStyle = prefs.getInt(KEY_ORB_STYLE, 1),
        dengarTerus = prefs.getBoolean(KEY_DENGAR, false),
        hanyaSuaraSaya = prefs.getBoolean(KEY_HANYA_SUARA, false),
        speakerThreshold = prefs.getFloat(KEY_SPEAKER_THRESHOLD, 0.6f),
        speakerVerified = prefs.getBoolean(KEY_SPEAKER_VERIFIED, false),
        micSelaluOn = prefs.getBoolean(KEY_MIC_SELALU, true),
        navbarAutoHide = prefs.getBoolean(KEY_NAVBAR_AUTO_HIDE, true),
        officeBaseUrl = prefs.getString(KEY_OFFICE_URL, "https://musetalk-room.untolds.workers.dev")
            ?: "https://musetalk-room.untolds.workers.dev",
        officeName = prefs.getString(KEY_OFFICE_NAME, "jarvis") ?: "jarvis",
        officeToken = SecretCipher.decode(prefs.getString(KEY_OFFICE_TOKEN, "") ?: ""),
        pantauGrup = prefs.getBoolean(KEY_PANTAU, false),
        tanyaPaijo = prefs.getBoolean(KEY_TANYA_PAIJO, true),
        brains = brains,
        mcpServers = mcpServers,
        voicePreset = runCatching {
            VoicePreset.valueOf(prefs.getString(KEY_VOICE_PRESET, VoicePreset.KUSTOM.name)!!)
        }.getOrDefault(VoicePreset.KUSTOM),
        updateGithubToken = SecretCipher.decode(prefs.getString(KEY_UPDATE_TOKEN, "") ?: ""),
        codingGithubToken = SecretCipher.decode(prefs.getString(KEY_CODING_TOKEN, "") ?: ""),
        lastUpdateCheckAt = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L),
        notifBacaOn = prefs.getBoolean(KEY_NOTIF_BACA, false),
        notifAllowlist = prefs.getStringSet(KEY_NOTIF_ALLOWLIST, emptySet()) ?: emptySet(),
        notifKataPenting = prefs.getString(KEY_NOTIF_KATA, "") ?: "",
        notifUmumkanPenting = prefs.getBoolean(KEY_NOTIF_UMUMKAN, false),
        briefingOn = prefs.getBoolean(KEY_BRIEFING_ON, false),
        briefingJam = prefs.getInt(KEY_BRIEFING_JAM, 7),
        briefingMenit = prefs.getInt(KEY_BRIEFING_MENIT, 0),
        )
    }

    /** Melempar [SecretCipher.Unavailable] kalau enkripsi gagal; tidak ada yang tersimpan. */
    fun save(settings: JarvisSettings) {
        val brainsEnc = SecretCipher.encode(encodeBrains(settings.brains))
        val first = settings.brains.firstOrNull()
        val brainKey = SecretCipher.encode((first?.apiKey ?: settings.brainApiKey).trim())
        val mcpEnc = SecretCipher.encode(encodeMcpServers(settings.mcpServers))
        val memoraEntry = settings.memoraServer
        val memoraKey = SecretCipher.encode((memoraEntry?.apiKey ?: settings.memoraApiKey).trim())
        val officeToken = SecretCipher.encode(settings.officeToken.trim())
        val updateToken = SecretCipher.encode(settings.updateGithubToken.trim())
        val codingToken = SecretCipher.encode(settings.codingGithubToken.trim())
        val ttsKey = SecretCipher.encode(settings.ttsApiKey.trim())
        prefs.edit()
            .putString(KEY_PRESET, settings.preset.name)
            .putString(KEY_BRAINS, brainsEnc)
            .putString(KEY_BASE_URL, (first?.baseUrl ?: settings.baseUrl).trim().trimEnd('/'))
            .putString(KEY_BRAIN_KEY, brainKey)
            .putString(KEY_MODEL, (first?.model ?: settings.model).trim())
            .putString(KEY_MCP_SERVERS, mcpEnc)
            .putString(KEY_MEMORA_URL, (memoraEntry?.url ?: settings.memoraUrl).trim())
            .putString(KEY_MEMORA_KEY, memoraKey)
            .putBoolean(KEY_TTS, settings.ttsOn)
            .putString(KEY_VOICE_GENDER, settings.voiceGender)
            .putString(KEY_VOICE_ENGINE, settings.voiceEngine)
            .putString(KEY_EDGE_VOICE, settings.edgeVoiceId)
            .putString(KEY_TTS_PROVIDER, settings.ttsProvider)
            .putString(KEY_TTS_KEY, ttsKey)
            .putString(KEY_TTS_VOICE_ID, settings.ttsVoiceId.trim())
            .putFloat(KEY_VOICE_RATE, settings.voiceRate)
            .putFloat(KEY_VOICE_PITCH, settings.voicePitch)
            .putInt(KEY_ORB_STYLE, settings.orbStyle)
            .putBoolean(KEY_DENGAR, settings.dengarTerus)
            .putBoolean(KEY_HANYA_SUARA, settings.hanyaSuaraSaya)
            .putFloat(KEY_SPEAKER_THRESHOLD, settings.speakerThreshold)
            .putBoolean(KEY_SPEAKER_VERIFIED, settings.speakerVerified)
            .putBoolean(KEY_MIC_SELALU, settings.micSelaluOn)
            .putBoolean(KEY_NAVBAR_AUTO_HIDE, settings.navbarAutoHide)
            .putString(KEY_OFFICE_URL, settings.officeBaseUrl.trim().trimEnd('/'))
            .putString(KEY_OFFICE_NAME, settings.officeName.trim().ifBlank { "jarvis" })
            .putString(KEY_OFFICE_TOKEN, officeToken)
            .putBoolean(KEY_PANTAU, settings.pantauGrup)
            .putBoolean(KEY_TANYA_PAIJO, settings.tanyaPaijo)
            .putString(KEY_VOICE_PRESET, settings.voicePreset.name)
            .putString(KEY_UPDATE_TOKEN, updateToken)
            .putString(KEY_CODING_TOKEN, codingToken)
            .putLong(KEY_LAST_UPDATE_CHECK, settings.lastUpdateCheckAt)
            .putBoolean(KEY_NOTIF_BACA, settings.notifBacaOn)
            .putStringSet(KEY_NOTIF_ALLOWLIST, settings.notifAllowlist)
            .putString(KEY_NOTIF_KATA, settings.notifKataPenting)
            .putBoolean(KEY_NOTIF_UMUMKAN, settings.notifUmumkanPenting)
            .putBoolean(KEY_BRIEFING_ON, settings.briefingOn)
            .putInt(KEY_BRIEFING_JAM, settings.briefingJam.coerceIn(0, 23))
            .putInt(KEY_BRIEFING_MENIT, settings.briefingMenit.coerceIn(0, 59))
            .apply()
    }

    /**
     * Embedding suara pemilik, terenkripsi AES/GCM Keystore (SecretCipher).
     * Rekaman mentah tidak pernah disimpan. Format polos sebelum enkripsi:
     * float dipisah koma.
     */
    fun saveOwnerEmbedding(embedding: FloatArray) {
        val plain = embedding.joinToString(",")
        prefs.edit().putString(KEY_OWNER_EMBEDDING, SecretCipher.encode(plain))
            .putBoolean(KEY_SPEAKER_VERIFIED, false).apply()
    }

    fun setSpeakerVerified(value: Boolean) {
        prefs.edit().putBoolean(KEY_SPEAKER_VERIFIED, value).apply()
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
            .putBoolean(KEY_HANYA_SUARA, false)
            .putBoolean(KEY_SPEAKER_VERIFIED, false).apply()
    }

    fun allowedApps(): Set<String> =
        prefs.getStringSet(KEY_ALLOWED_APPS, emptySet()) ?: emptySet()

    fun allowApp(pkg: String) {
        prefs.edit().putStringSet(KEY_ALLOWED_APPS, allowedApps() + pkg).apply()
    }

    fun resetAllowedApps() {
        prefs.edit().remove(KEY_ALLOWED_APPS).apply()
    }

    fun saveLastUpdateCheckAt(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, epochMs).apply()
    }

    fun officeCursor(): Long = prefs.getLong(KEY_OFFICE_CURSOR, 0L)

    fun saveOfficeCursor(cursor: Long) {
        prefs.edit().putLong(KEY_OFFICE_CURSOR, cursor).apply()
    }

    // Seluruh daftar profil (termasuk API key) di-JSON lalu dienkripsi
    // SecretCipher sebagai satu blob; tidak ada key polos di prefs/log.
    private fun encodeBrains(brains: List<BrainProfile>): String {
        val arr = org.json.JSONArray()
        brains.forEach { b ->
            arr.put(
                org.json.JSONObject()
                    .put("id", b.id).put("name", b.name)
                    .put("baseUrl", b.baseUrl.trim().trimEnd('/'))
                    .put("apiKey", b.apiKey.trim()).put("model", b.model.trim())
                    .put("enabled", b.enabled),
            )
        }
        return arr.toString()
    }

    private fun decodeBrains(json: String): List<BrainProfile> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                BrainProfile(
                    id = o.optString("id").ifBlank { "otak-$i" },
                    name = o.optString("name", "Otak"),
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    model = o.optString("model"),
                    enabled = o.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    // Seluruh daftar server MCP (termasuk API key) di-JSON lalu dienkripsi
    // SecretCipher sebagai satu blob; tidak ada key polos di prefs/log.
    private fun encodeMcpServers(servers: List<McpServer>): String {
        val arr = org.json.JSONArray()
        servers.forEach { m ->
            arr.put(
                org.json.JSONObject()
                    .put("id", m.id).put("name", m.name)
                    .put("url", m.url.trim()).put("apiKey", m.apiKey.trim())
                    .put("enabled", m.enabled).put("isMemora", m.isMemora)
                    .put("safeTools", org.json.JSONArray(m.safeTools.toList()))
                    .put("knownTools", org.json.JSONArray(m.knownTools)),
            )
        }
        return arr.toString()
    }

    private fun decodeMcpServers(json: String): List<McpServer> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                fun strings(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return List(a.length()) { a.optString(it) }.filter { it.isNotBlank() }
                }
                McpServer(
                    id = o.optString("id").ifBlank { "mcp-$i" },
                    name = o.optString("name", "MCP"),
                    url = o.optString("url"),
                    apiKey = o.optString("apiKey"),
                    enabled = o.optBoolean("enabled", true),
                    isMemora = o.optBoolean("isMemora", false),
                    safeTools = strings("safeTools").toSet(),
                    knownTools = strings("knownTools"),
                )
            }
        }.getOrDefault(emptyList())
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
        const val KEY_EDGE_VOICE = "edge_voice_id"
        const val KEY_TTS_PROVIDER = "tts_provider"
        const val KEY_TTS_KEY = "tts_api_key"
        const val KEY_TTS_VOICE_ID = "tts_voice_id"
        const val KEY_VOICE_RATE = "voice_rate"
        const val KEY_VOICE_PITCH = "voice_pitch"
        const val KEY_ORB_STYLE = "orb_style"
        const val KEY_DENGAR = "dengar_terus"
        const val KEY_MIC_SELALU = "mic_selalu_on"
        const val KEY_NAVBAR_AUTO_HIDE = "navbar_auto_hide"
        const val KEY_OFFICE_URL = "office_url"
        const val KEY_OFFICE_NAME = "office_name"
        const val KEY_OFFICE_TOKEN = "office_token_enc"
        const val KEY_PANTAU = "pantau_grup"
        const val KEY_TANYA_PAIJO = "tanya_paijo"
        const val KEY_HANYA_SUARA = "hanya_suara_saya"
        const val KEY_SPEAKER_THRESHOLD = "speaker_threshold"
        const val KEY_SPEAKER_VERIFIED = "speaker_verified"
        const val KEY_OWNER_EMBEDDING = "owner_embedding_enc"
        const val KEY_BRAINS = "brains_enc"
        const val KEY_VOICE_PRESET = "voice_preset"
        const val KEY_MCP_SERVERS = "mcp_servers_enc"
        const val KEY_UPDATE_TOKEN = "update_github_token_enc"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check_at"
        const val KEY_CODING_TOKEN = "coding_github_token"
        const val KEY_NOTIF_BACA = "notif_baca_on"
        const val KEY_NOTIF_ALLOWLIST = "notif_allowlist"
        const val KEY_NOTIF_KATA = "notif_kata_penting"
        const val KEY_NOTIF_UMUMKAN = "notif_umumkan_penting"
        const val KEY_BRIEFING_ON = "briefing_on"
        const val KEY_BRIEFING_JAM = "briefing_jam"
        const val KEY_BRIEFING_MENIT = "briefing_menit"
    }
}
