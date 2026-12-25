package id.volvasight.jarvis.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.toBitmap
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

// Warna lokal layar Mata (hitam OLED, panel gelap, teks putih/abu).
private val MataInk = Color(0xFFE6FBFF)
private val MataMuted = Color(0xFF9FB3BA)
private val MataPanel = Color(0xFF10181C)
private val MataLine = Color(0xFF1D2B31)
private val MataLive = Color(0xFF4ADE80)

private data class MataBarcodeResult(
    val value: String,
    val formatLabel: String,
    val isUrl: Boolean,
)

/**
 * Debounce gestur: gestur yang sama hanya memicu sekali per 2 detik.
 * Gestur berbeda boleh memicu langsung. Skor < 0.6 dan label "None"
 * disaring sebelum masuk ke sini.
 */
private class MataGestureDebouncer {
    private var lastLabel: String? = null
    private var lastFiredAtMs: Long = 0L

    @Synchronized
    fun shouldFire(label: String, nowMs: Long): Boolean {
        if (label == lastLabel && nowMs - lastFiredAtMs < 2_000L) return false
        lastLabel = label
        lastFiredAtMs = nowMs
        return true
    }
}

private fun mataGestureLabelId(raw: String): String = when (raw) {
    "Closed_Fist" -> "Kepalan tangan"
    "Open_Palm" -> "Telapak terbuka"
    "Pointing_Up" -> "Telunjuk ke atas"
    "Thumb_Down" -> "Jempol ke bawah"
    "Thumb_Up" -> "Jempol ke atas"
    "Victory" -> "Tanda V / damai"
    "ILoveYou" -> "ILoveYou"
    "None" -> "Tidak ada gestur"
    else -> raw
}

private fun mataBarcodeFormatLabel(format: Int): String = when (format) {
    Barcode.FORMAT_QR_CODE -> "QR Code"
    Barcode.FORMAT_AZTEC -> "Aztec"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_CODE_93 -> "Code 93"
    Barcode.FORMAT_CODABAR -> "Codabar"
    Barcode.FORMAT_ITF -> "ITF"
    else -> "Barcode"
}

private fun mataRotateBitmap(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees % 360 == 0) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/**
 * Layar "Mata" Jarvis: pratinjau kamera + pengenal gestur tangan (MediaPipe,
 * LIVE_STREAM) + OCR teks & pemindai QR/barcode (ML Kit), semua di perangkat.
 * Frame tidak disimpan dan tidak dikirim ke mana pun; hasil hanya keluar
 * lewat tombol Salin / Kirim ke chat yang ditekan Kyra sendiri.
 *
 * @param onGesture dipanggil dengan label mentah MediaPipe (mis. "Open_Palm")
 *   saat gestur terdeteksi dengan skor >= 0.6 (ter-debounce 2 detik).
 * @param onSendToChat dipanggil dengan teks hasil OCR/QR beserta konteksnya.
 * @param onNotice pesan singkat untuk ditampilkan ke Kyra (izin ditolak, dsb).
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun MataScreen(
    accent: Color,
    accentSoft: Color,
    onGesture: (String) -> Unit,
    onSendToChat: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    // Callback terbaru tanpa membuat ulang recognizer/analyzer.
    val onGestureState = rememberUpdatedState(onGesture)
    val onNoticeState = rememberUpdatedState(onNotice)

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var cameraActive by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    // Hasil terakhir yang ditampilkan.
    val gestureLabelState = remember { mutableStateOf<String?>(null) }
    val gestureScoreState = remember { mutableFloatStateOf(0f) }
    val ocrTextState = remember { mutableStateOf("") }
    val barcodeState = remember { mutableStateOf<MataBarcodeResult?>(null) }

    val disposed = remember { AtomicBoolean(false) }
    val debouncer = remember { MataGestureDebouncer() }
    val lastTimestampMs = remember { AtomicLong(0L) }
    val lastMlKitAtMs = remember { AtomicLong(0L) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            onNoticeState.value(
                "Izin kamera ditolak Kyra. Mata Jarvis tidak bisa melihat, " +
                    "tapi chat ketik tetap jalan.",
            )
        }
    }

    // --- MediaPipe GestureRecognizer (LIVE_STREAM) ---
    val gestureErrorState = remember { mutableStateOf<String?>(null) }
    val gestureRecognizer = remember {
        runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("gesture_recognizer.task")
                .build()
            val options = GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(1)
                .setResultListener { result, _ ->
                    val top = result.gestures().firstOrNull()?.firstOrNull()
                    val label = top?.categoryName()
                    val score = top?.score() ?: 0f
                    mainHandler.post {
                        if (label.isNullOrBlank() || label == "None") {
                            gestureLabelState.value = null
                            gestureScoreState.floatValue = 0f
                        } else {
                            gestureLabelState.value = label
                            gestureScoreState.floatValue = score
                            if (score >= 0.6f &&
                                debouncer.shouldFire(label, SystemClock.elapsedRealtime())
                            ) {
                                onGestureState.value(label)
                            }
                        }
                    }
                }
                .setErrorListener { error ->
                    mainHandler.post {
                        gestureErrorState.value =
                            "Pengenal gestur error: ${error.message ?: "tidak diketahui"}"
                    }
                }
                .build()
            GestureRecognizer.createFromOptions(context, options)
        }.onFailure { e ->
            gestureErrorState.value =
                "Model gestur gagal dimuat (${e.message ?: "error"}). " +
                    "Kamera, OCR, dan QR tetap bisa dipakai."
        }.getOrNull()
    }
    LaunchedEffect(gestureErrorState.value) {
        gestureErrorState.value?.let { onNoticeState.value(it) }
    }

    // --- ML Kit: OCR Latin + barcode/QR ---
    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val barcodeScanner = remember { BarcodeScanning.getClient() }

    // Tutup semua mesin saat layar ditinggalkan.
    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching { gestureRecognizer?.close() }
            runCatching { textRecognizer.close() }
            runCatching { barcodeScanner.close() }
            analysisExecutor.shutdown()
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // --- Bind kamera (Preview + ImageAnalysis) ---
    DisposableEffect(hasPermission, lensFacing) {
        if (!hasPermission) {
            cameraActive = false
            return@DisposableEffect onDispose { }
        }
        var cancelled = false
        var providerRef: ProcessCameraProvider? = null

        val analyzer = ImageAnalysis.Analyzer { proxy: ImageProxy ->
            if (disposed.get()) {
                proxy.close()
                return@Analyzer
            }
            val rotationDegrees = proxy.imageInfo.rotationDegrees

            // 1) Gestur: setiap frame, konversi ke Bitmap (salinan), rotasi
            //    sesuai orientasi sensor, kirim ke MediaPipe LIVE_STREAM.
            val recognizer = gestureRecognizer
            if (recognizer != null) {
                runCatching {
                    val bitmap = mataRotateBitmap(proxy.toBitmap(), rotationDegrees)
                    val mpImage = BitmapImageBuilder(bitmap).build()
                    // Timestamp harus naik monoton untuk LIVE_STREAM.
                    val now = SystemClock.uptimeMillis()
                    val timestamp = lastTimestampMs.updateAndGet { prev ->
                        if (now > prev) now else prev + 1
                    }
                    recognizer.recognizeAsync(mpImage, timestamp)
                }
                // Kegagalan satu frame gestur tidak mematikan kamera/OCR.
            }

            // 2) OCR + barcode: throttled ~1x/detik dari frame yang sama.
            val mediaImage = proxy.image
            val nowElapsed = SystemClock.elapsedRealtime()
            val mlDue = mediaImage != null &&
                nowElapsed - lastMlKitAtMs.get() >= 1_000L &&
                lastMlKitAtMs.compareAndSet(lastMlKitAtMs.get(), nowElapsed)
            if (!mlDue || mediaImage == null) {
                proxy.close()
                return@Analyzer
            }

            // ImageProxy baru ditutup setelah OCR DAN barcode selesai,
            // karena InputImage.fromMediaImage meminjam image di dalamnya.
            val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)
            val pending = AtomicInteger(2)
            fun finishOne() {
                if (pending.decrementAndGet() == 0) proxy.close()
            }

            runCatching {
                textRecognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val text = visionText.text.trim()
                        if (text.isNotEmpty()) ocrTextState.value = text
                    }
                    .addOnCompleteListener { finishOne() }
            }.onFailure { finishOne() }

            runCatching {
                barcodeScanner.process(inputImage)
                    .addOnSuccessListener { barcodes ->
                        val found = barcodes.firstOrNull {
                            !it.rawValue.isNullOrBlank() || !it.displayValue.isNullOrBlank()
                        }
                        if (found != null) {
                            barcodeState.value = MataBarcodeResult(
                                value = (found.rawValue ?: found.displayValue).orEmpty(),
                                formatLabel = mataBarcodeFormatLabel(found.format),
                                isUrl = found.valueType == Barcode.TYPE_URL,
                            )
                        }
                    }
                    .addOnCompleteListener { finishOne() }
            }.onFailure { finishOne() }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (cancelled || disposed.get()) {
                    runCatching { providerFuture.get().unbindAll() }
                    return@addListener
                }
                runCatching {
                    val provider = providerFuture.get()
                    providerRef = provider
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, analyzer) }
                    val selector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    cameraActive = true
                    cameraError = null
                }.onFailure { e ->
                    cameraActive = false
                    val msg = "Kamera gagal dibuka Kyra: ${e.message ?: "error tidak diketahui"}. " +
                        "Coba ganti kamera depan/belakang."
                    cameraError = msg
                    onNoticeState.value(msg)
                }
            },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            cancelled = true
            cameraActive = false
            runCatching { providerRef?.unbindAll() }
        }
    }

    // --- UI ---
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "MATA",
                color = MataInk,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                fontSize = 15.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                    "Kamera depan"
                } else {
                    "Kamera belakang"
                },
                color = MataMuted,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(10.dp))

        // Pratinjau kamera / placeholder izin.
        Box(
            Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MataPanel)
                .border(1.dp, MataLine, RoundedCornerShape(20.dp)),
        ) {
            if (hasPermission) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )
                // Indikator privasi, selalu terlihat saat kamera jalan.
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (cameraActive) MataLive else MataMuted),
                    )
                    Text(
                        if (cameraActive) {
                            "Kamera aktif — frame tidak disimpan/dikirim"
                        } else {
                            "Menyalakan kamera…"
                        },
                        color = MataInk,
                        fontSize = 11.sp,
                    )
                }
                // Label gestur langsung di atas pratinjau.
                val label = gestureLabelState.value
                if (label != null) {
                    val percent = (gestureScoreState.floatValue * 100).roundToInt()
                    Text(
                        "${mataGestureLabelId(label)} · $percent%",
                        color = accentSoft,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "Mata Jarvis butuh izin kamera Kyra.",
                        color = MataInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Dipakai untuk membaca gestur tangan, teks, dan QR " +
                            "langsung di HP. Frame tidak disimpan dan tidak dikirim.",
                        color = MataMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color.Black,
                        ),
                    ) { Text("Izinkan kamera", fontWeight = FontWeight.Bold) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                },
                enabled = hasPermission,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accentSoft),
            ) {
                Text(
                    if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        "Ganti ke kamera depan"
                    } else {
                        "Ganti ke kamera belakang"
                    },
                )
            }
            cameraError?.let { err ->
                Text(err, color = MataMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Panel hasil, bisa digulir.
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Gestur
            MataPanelCard(title = "Gestur tangan", accentSoft = accentSoft) {
                val label = gestureLabelState.value
                if (label == null) {
                    Text(
                        "Belum ada gestur terbaca. Tunjukkan tangan ke kamera: " +
                            "telapak terbuka, kepalan, jempol ke atas/bawah, " +
                            "telunjuk ke atas, tanda V, atau ILoveYou.",
                        color = MataMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                } else {
                    val percent = (gestureScoreState.floatValue * 100).roundToInt()
                    Text(
                        "${mataGestureLabelId(label)} ($label) — $percent%",
                        color = MataInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        if (gestureScoreState.floatValue >= 0.6f) {
                            "Skor cukup, gestur diteruskan ke Jarvis (maks. 1x per 2 detik untuk gestur yang sama)."
                        } else {
                            "Skor masih di bawah 60%, belum diteruskan ke Jarvis."
                        },
                        color = MataMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }

            // OCR
            MataPanelCard(title = "Teks terbaca (OCR)", accentSoft = accentSoft) {
                val ocr = ocrTextState.value
                if (ocr.isEmpty()) {
                    Text(
                        "Belum ada teks terbaca. Arahkan kamera ke tulisan, " +
                            "hasil terakhir akan muncul di sini.",
                        color = MataMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                } else {
                    Text(ocr, color = MataInk, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(10.dp))
                    MataResultButtons(
                        accent = accent,
                        accentSoft = accentSoft,
                        onCopy = {
                            clipboard.setText(AnnotatedString(ocr))
                            onNotice("Teks hasil OCR disalin Kyra.")
                        },
                        onSend = {
                            onSendToChat(
                                "Dari kamera Jarvis (OCR), teks yang terbaca:\n" +
                                    ocr +
                                    "\n\nTolong bantu jelaskan / tindak lanjuti teks ini.",
                            )
                        },
                    )
                }
            }

            // QR / barcode
            MataPanelCard(title = "QR / barcode", accentSoft = accentSoft) {
                val barcode = barcodeState.value
                if (barcode == null) {
                    Text(
                        "Belum ada QR/barcode terbaca. Arahkan kamera ke kodenya.",
                        color = MataMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                } else {
                    Text(
                        barcode.formatLabel,
                        color = accentSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(barcode.value, color = MataInk, fontSize = 14.sp, lineHeight = 20.sp)
                    if (barcode.isUrl) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ini tautan URL. Tidak dibuka otomatis demi keamanan — " +
                                "salin atau kirim ke chat dulu kalau mau dicek.",
                            color = MataMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    MataResultButtons(
                        accent = accent,
                        accentSoft = accentSoft,
                        onCopy = {
                            clipboard.setText(AnnotatedString(barcode.value))
                            onNotice("Isi ${barcode.formatLabel} disalin Kyra.")
                        },
                        onSend = {
                            onSendToChat(
                                "Dari kamera Jarvis, ${barcode.formatLabel} terbaca:\n" +
                                    barcode.value +
                                    "\n\nTolong bantu jelaskan / tindak lanjuti isi kode ini. " +
                                    "Jangan buka tautannya tanpa izinku.",
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MataPanelCard(
    title: String,
    accentSoft: Color,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MataPanel)
            .border(1.dp, MataLine, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(
            title,
            color = accentSoft,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun MataResultButtons(
    accent: Color,
    accentSoft: Color,
    onCopy: () -> Unit,
    onSend: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onCopy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accentSoft),
        ) { Text("Salin") }
        Button(
            onClick = onSend,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = Color.Black,
            ),
        ) { Text("Kirim ke chat", fontWeight = FontWeight.Bold) }
    }
}
