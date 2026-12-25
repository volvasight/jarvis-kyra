package id.volvasight.jarvis.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.volvasight.jarvis.browser.JarvisBrowser
import kotlinx.coroutines.launch

/**
 * Tab Browser: WebView terisolasi Jarvis (bukan Chrome Kyra). Kyra bisa
 * melihat, mengetik alamat, dan mengambil alih kapan pun; otak memakai
 * WebView yang sama lewat tool browser_*.
 */
@Composable
fun BrowserScreen(accent: Color, accentSoft: Color, onStop: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUrl by JarvisBrowser.url.collectAsState()
    val title by JarvisBrowser.title.collectAsState()
    val loading by JarvisBrowser.loading.collectAsState()
    var address by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(currentUrl) {
        if (!editing) address = currentUrl
    }

    fun go() {
        editing = false
        val target = address.trim()
        if (target.isNotBlank()) {
            scope.launch { JarvisBrowser.open(context, target) }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = { scope.launch { JarvisBrowser.back(context) } }) {
                Text("←", color = accentSoft)
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it; editing = true },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Alamat web atau kata pencarian…", color = Muted, fontSize = 13.sp) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { go() }),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink, unfocusedTextColor = Ink,
                    focusedBorderColor = accent, unfocusedBorderColor = Color(0xFF23404A),
                    cursorColor = accent,
                ),
            )
            OutlinedButton(onClick = { JarvisBrowser.reload(context) }) {
                Text("⟳", color = accentSoft)
            }
            Button(
                onClick = { JarvisBrowser.stop(); onStop() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Danger, contentColor = Color.White,
                ),
            ) { Text("STOP") }
        }
        Text(
            when {
                loading -> "Memuat… ${title.ifBlank { currentUrl }}"
                title.isNotBlank() -> title
                else -> "Browser Jarvis sendiri — terisolasi dari Chrome-mu. " +
                    "Perintah suara/ketik \"buka …\" juga bisa."
            },
            color = Muted, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            maxLines = 1,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    val view = JarvisBrowser.obtain(ctx)
                    (view.parent as? ViewGroup)?.removeView(view)
                    view
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
