package id.volvasight.jarvis.phone

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Capsule melayang saat tugas HP berjalan: pill hitam di atas tengah,
 * teks langkah + tombol STOP. Pola capsule ClosePaw (Apache-2.0), ditulis ulang.
 */
object Capsule {
    private var view: View? = null
    private var label: TextView? = null
    @Volatile var onStop: (() -> Unit)? = null

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    suspend fun show(context: Context, text: String) = withContext(Dispatchers.Main) {
        if (!canShow(context)) return@withContext
        if (view != null) {
            label?.text = text
            return@withContext
        }
        val wm = context.getSystemService(WindowManager::class.java) ?: return@withContext
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.BLACK)
                setStroke(dp(1), Color.parseColor("#155E6B"))
            }
            setPadding(dp(16), dp(9), dp(10), dp(9))
        }
        val textView = TextView(context).apply {
            setTextColor(Color.parseColor("#DFF8FF"))
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            this.text = text
        }
        val stop = TextView(context).apply {
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 12f
            this.text = "  STOP  "
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#3B1114"))
            }
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { onStop?.invoke() }
        }
        pill.addView(
            textView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        pill.addView(stop)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            (context.resources.displayMetrics.widthPixels * 0.88f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44)
        }
        runCatching { wm.addView(pill, params) }
            .onSuccess { view = pill; label = textView }
    }

    suspend fun update(text: String) = withContext(Dispatchers.Main) {
        label?.text = text
    }

    suspend fun hide(context: Context) = withContext(Dispatchers.Main) {
        val v = view ?: return@withContext
        val wm = context.getSystemService(WindowManager::class.java)
        runCatching { wm?.removeView(v) }
        view = null
        label = null
    }
}
