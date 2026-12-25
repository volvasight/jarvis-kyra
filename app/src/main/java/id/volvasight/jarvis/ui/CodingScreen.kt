package id.volvasight.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.volvasight.jarvis.code.CodeWorkspace
import id.volvasight.jarvis.data.JarvisSettings
import java.io.File

/**
 * Tab Coding: workspace proyek lokal + editor monospace sederhana.
 * Jarvis mengedit file yang sama lewat tool code_*; GitHub lewat token
 * coding terenkripsi (branch -> commit -> PR -> CI, semua kartu izin).
 */
@Composable
fun CodingScreen(
    accent: Color,
    accentSoft: Color,
    settings: JarvisSettings,
    onSaveSettings: (JarvisSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val ws = remember { CodeWorkspace(File(context.filesDir, "coding")) }
    var projects by remember { mutableStateOf(ws.projects()) }
    var project by remember { mutableStateOf(projects.firstOrNull() ?: "") }
    var files by remember { mutableStateOf(if (project.isBlank()) emptyList() else ws.listFiles(project)) }
    var path by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var newProject by remember { mutableStateOf("") }
    var token by remember(settings.codingGithubToken) { mutableStateOf(settings.codingGithubToken) }

    fun refresh() {
        projects = ws.projects()
        files = if (project.isBlank()) emptyList() else ws.listFiles(project)
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(14.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Coding", color = accentSoft, fontSize = 20.sp)
        Text(
            "Suruh Jarvis lewat suara/chat: \"buatkan proyek X\", \"tulis file ...\", " +
                "\"commit ke branch ... di repo ...\", \"cek CI\". Timpa/hapus/commit/PR selalu minta izinmu.",
            color = Color(0xFF9FB3C8), fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newProject, onValueChange = { newProject = it },
                label = { Text("Proyek baru") }, singleLine = true,
                modifier = Modifier.weight(1f),
                colors = fieldColors(accent),
            )
            Button(
                onClick = {
                    runCatching { ws.createProject(newProject) }
                        .onSuccess { project = it; newProject = ""; path = ""; content = ""; refresh() }
                        .onFailure { onNotice(it.message ?: "Nama proyek tidak valid.") }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E2A33)),
            ) { Text("Buat", color = accentSoft) }
        }
        if (projects.isNotEmpty()) {
            Text("Proyek", color = accentSoft, fontSize = 14.sp)
            projects.forEach { p ->
                Text(
                    (if (p == project) "▸ " else "  ") + p,
                    color = if (p == project) accent else Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { project = p; path = ""; content = ""; refresh() }
                        .padding(vertical = 4.dp),
                )
            }
        }
        if (project.isNotBlank()) {
            Text("File di $project", color = accentSoft, fontSize = 14.sp)
            if (files.isEmpty()) Text("(kosong)", color = Color(0xFF9FB3C8), fontSize = 12.sp)
            files.forEach { f ->
                Text(
                    (if (f == path) "▸ " else "  ") + f,
                    color = if (f == path) accent else Color.White,
                    fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth()
                        .clickable {
                            path = f
                            content = runCatching { ws.readFile(project, f) }
                                .getOrElse { onNotice(it.message ?: "Gagal baca."); "" }
                        }
                        .padding(vertical = 3.dp),
                )
            }
            OutlinedTextField(
                value = path, onValueChange = { path = it },
                label = { Text("Path file (mis. src/Main.kt)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = fieldColors(accent),
            )
            OutlinedTextField(
                value = content, onValueChange = { content = it },
                label = { Text("Isi file") },
                modifier = Modifier.fillMaxWidth().height(280.dp),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color.White,
                ),
                colors = fieldColors(accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (path.isBlank()) { onNotice("Isi path file dulu Kyra."); return@Button }
                        runCatching { ws.writeFile(project, path, content) }
                            .onSuccess { onNotice("Tersimpan: $it"); refresh() }
                            .onFailure { onNotice(it.message ?: "Gagal simpan.") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E2A33)),
                ) { Text("Simpan", color = accentSoft) }
                OutlinedButton(onClick = { refresh() }) { Text("Muat ulang", color = accentSoft) }
            }
        }
        Text("Token GitHub coding", color = accentSoft, fontSize = 14.sp)
        Text(
            "Fine-grained token: Contents + Pull requests + Actions (read/write) " +
                "untuk repo pilihanmu. Kosong = pakai token update. Tersimpan terenkripsi Keystore.",
            color = Color(0xFF9FB3C8), fontSize = 12.sp,
        )
        OutlinedTextField(
            value = token, onValueChange = { token = it },
            label = { Text("Token GitHub coding") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), colors = fieldColors(accent),
            shape = RoundedCornerShape(10.dp),
        )
        Button(
            onClick = { onSaveSettings(settings.copy(codingGithubToken = token.trim())) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E2A33)),
        ) { Text("Simpan token", color = accentSoft) }
    }
}

@Composable
private fun fieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = Color(0xFF33505C),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = accent,
    unfocusedLabelColor = Color(0xFF9FB3C8),
    cursorColor = accent,
)
