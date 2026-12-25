package id.volvasight.jarvis.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Orb Jarvis pseudo-3D sungguhan di Compose Canvas: titik-titik 3D diputar
 * (rotasi sumbu X/Y/Z) lalu diproyeksi perspektif ke layar. Kedalaman (z)
 * menentukan alpha dan ukuran titik, jadi bagian belakang tampak redup/kecil
 * dan bagian depan terang/besar — bukan lingkaran datar.
 *
 * Latar transparan (hitam OLED dari layar pemanggil), ukuran default 260dp
 * (modifier pemanggil tetap menang bila memberi ukuran sendiri).
 */
enum class OrbStyle(val label: String, val accent: Color, val accentSoft: Color) {
    ARC_REACTOR("Arc Reactor", Color(0xFFFF8A00), Color(0xFFFFC46B)),
    ORB_HOLOGRAM("Orb Hologram", Color(0xFF22D3EE), Color(0xFF7EE7F9)),
    INTI_PARTIKEL("Inti Partikel", Color(0xFFD946EF), Color(0xFFF5D0FE)),
}

enum class OrbMood { SIAGA, MENDENGARKAN, BERPIKIR, BEKERJA }

@Composable
fun JarvisOrb(
    style: OrbStyle,
    mood: OrbMood,
    modifier: Modifier = Modifier,
    // Amplitudo suara 0..1 (bicara Jarvis / mic Kyra), dibaca per frame di
    // fase draw supaya orb hidup mengikuti kata tanpa recompose layar.
    amplitude: () -> Float = { 0f },
) {
    val clock = remember { OrbClock() }
    var frame by remember { mutableLongStateOf(0L) }
    val moodNow by rememberUpdatedState(mood)
    val amplitudeNow by rememberUpdatedState(amplitude)

    // Satu-satunya frame clock: fase diintegrasikan dari dt, jadi ganti mood
    // hanya mengubah kecepatan (di-lerp halus), tidak pernah melompat.
    LaunchedEffect(Unit) {
        var lastMs = -1L
        while (true) {
            withFrameMillis { ms ->
                if (lastMs >= 0L) {
                    val dt = ((ms - lastMs) / 1000f).coerceIn(0f, 0.05f)
                    clock.advance(dt, moodNow, amplitudeNow().coerceIn(0f, 1f))
                }
                lastMs = ms
                frame = ms
            }
        }
    }

    Canvas(
        modifier
            .size(260.dp)
            .semantics { contentDescription = "Orb Jarvis ${style.label}, ${mood.name.lowercase()}" },
    ) {
        frame // baca state di fase draw: redraw tiap frame tanpa recompose
        val amp = clock.amp
        // Napas pelan saat diam; membesar per suku kata saat ada suara.
        val breath = 1f + 0.015f * sin(clock.pulse * 0.5f) + amp * 0.10f
        val proj = Projector(center.x, center.y, size.minDimension * 0.31f * breath)

        if ((mood == OrbMood.MENDENGARKAN || amp > 0.08f) && style != OrbStyle.INTI_PARTIKEL) {
            drawWaveRings(proj, style, clock, count = 3, baseRadius = 0.95f, reach = 0.62f,
                strength = 0.35f + amp)
        }
        when (style) {
            OrbStyle.ARC_REACTOR -> drawArcReactor(proj, style, clock, mood)
            OrbStyle.ORB_HOLOGRAM -> drawHologram(proj, style, clock)
            OrbStyle.INTI_PARTIKEL -> drawParticleCore(proj, style, clock, mood)
        }
        if (mood == OrbMood.BEKERJA) drawStepRing(proj, style, clock)
    }
}

// ---------------------------------------------------------------------------
// Jam animasi: semua fase + kecepatan saat ini (di-lerp ke target mood).
// ---------------------------------------------------------------------------

private class OrbClock {
    var amp = 0f       // amplitudo suara tersmoothing 0..1 (attack cepat, decay lambat)
    var time = 0f      // detik, untuk bobbing/sway
    var spin = 0f      // putaran utama (rad)
    var pulse = 0f     // denyut (rad)
    var wave = 0f      // gelombang keluar (siklus)
    var orbit = 0f     // satelit / langkah kerja (rad)

    private var spinSpeed = 0.45f
    private var pulseSpeed = 1.8f
    private var waveSpeed = 0.25f
    private var orbitSpeed = 0.6f

    fun advance(dt: Float, mood: OrbMood, ampTarget: Float) {
        val (spinT, pulseT, waveT, orbitT) = when (mood) {
            //            spin   pulse  wave   orbit
            OrbMood.SIAGA -> Speeds(0.45f, 1.8f, 0.25f, 0.6f)          // napas pelan
            OrbMood.MENDENGARKAN -> Speeds(0.8f, 7.0f, 1.4f, 1.2f)     // denyut cepat + gelombang
            OrbMood.BERPIKIR -> Speeds(2.6f, 3.2f, 0.5f, 2.0f)        // putaran cepat
            OrbMood.BEKERJA -> Speeds(1.5f, 4.0f, 0.8f, 5.0f)         // langkah orbit cepat
        }
        // Amplitudo: naik cepat mengikuti suku kata, turun lebih lambat.
        val ampCoeff = if (ampTarget > amp) (dt * 18f) else (dt * 6f)
        amp += (ampTarget - amp) * ampCoeff.coerceAtMost(1f)
        if (amp < 0.001f && ampTarget == 0f) amp = 0f

        val k = (dt * 3f).coerceAtMost(1f)
        // Diam = rotasi melambat (napas siaga); bersuara = hidup berdenyut.
        val spinLive = spinT * (0.45f + amp * 1.15f)
        val pulseLive = pulseT + amp * 6f
        val waveLive = waveT + amp * 1.6f
        spinSpeed += (spinLive - spinSpeed) * k
        pulseSpeed += (pulseLive - pulseSpeed) * k
        waveSpeed += (waveLive - waveSpeed) * k
        orbitSpeed += (orbitT - orbitSpeed) * k

        time += dt
        spin += dt * spinSpeed
        pulse += dt * pulseSpeed
        wave += dt * waveSpeed
        orbit += dt * orbitSpeed
    }

    private data class Speeds(val spin: Float, val pulse: Float, val wave: Float, val orbit: Float)
}

// ---------------------------------------------------------------------------
// Matematika 3D kecil: titik, rotasi sumbu, proyeksi perspektif.
// ---------------------------------------------------------------------------

private data class P3(val x: Float, val y: Float, val z: Float) {
    fun rotX(a: Float): P3 {
        val c = cos(a); val s = sin(a)
        return P3(x, y * c - z * s, y * s + z * c)
    }

    fun rotY(a: Float): P3 {
        val c = cos(a); val s = sin(a)
        return P3(x * c + z * s, y, -x * s + z * c)
    }

    fun rotZ(a: Float): P3 {
        val c = cos(a); val s = sin(a)
        return P3(x * c - y * s, x * s + y * c, z)
    }

    operator fun plus(o: P3) = P3(x + o.x, y + o.y, z + o.z)
    fun scaled(k: Float) = P3(x * k, y * k, z * k)
}

/** Hasil proyeksi: posisi layar, kedalaman 0 (jauh)..1 (dekat), skala perspektif. */
private data class Proj(val o: Offset, val depth: Float, val scale: Float)

private class Projector(private val cx: Float, private val cy: Float, val radius: Float) {
    val center = Offset(cx, cy)

    fun project(p: P3): Proj {
        val persp = CAMERA / (CAMERA - p.z)
        return Proj(
            o = Offset(cx + p.x * persp * radius, cy - p.y * persp * radius),
            depth = (((p.z / 1.6f) + 1f) * 0.5f).coerceIn(0f, 1f),
            scale = persp,
        )
    }

    private companion object { const val CAMERA = 3.6f }
}

/** Putar titik lokal (X lalu Y lalu Z) dan proyeksikan. */
private fun Projector.place(p: P3, ax: Float, ay: Float, az: Float): Proj =
    project(p.rotX(ax).rotY(ay).rotZ(az))

// ---------------------------------------------------------------------------
// Geometri precomputed (sekali, dipakai semua frame & gaya).
// ---------------------------------------------------------------------------

/** ~350 titik bola Fibonacci untuk Inti Partikel. */
private val FIBONACCI: List<P3> by lazy {
    val n = 350
    val golden = (PI * (3.0 - sqrt(5.0))).toFloat()
    List(n) { i ->
        val y = 1f - (i.toFloat() / (n - 1)) * 2f
        val r = sqrt((1f - y * y).coerceAtLeast(0f))
        val theta = golden * i
        P3(cos(theta) * r, y, sin(theta) * r)
    }
}

/** Garis latitude/longitude bola wireframe untuk Orb Hologram. */
private val WIREFRAME: List<List<P3>> by lazy {
    val lines = mutableListOf<List<P3>>()
    val seg = 44
    for (latDeg in intArrayOf(-60, -30, 0, 30, 60)) {
        val lat = latDeg * PI.toFloat() / 180f
        val r = cos(lat); val y = sin(lat)
        lines += List(seg) { i ->
            val th = i.toFloat() / seg * TAU
            P3(cos(th) * r, y, sin(th) * r)
        }
    }
    for (m in 0 until 8) {
        val phi = m.toFloat() / 8f * TAU
        lines += List(seg) { i ->
            val th = i.toFloat() / seg * TAU
            P3(sin(th) * cos(phi), cos(th), sin(th) * sin(phi))
        }
    }
    lines
}

/** Partikel melayang deterministik (hash sinus, tanpa Random per frame). */
private val PARTICLES: List<P3> by lazy {
    List(64) { i ->
        val a = i * 2.399963f // sudut emas
        val y = -0.9f + 1.8f * frac(sin(i * 12.9898f) * 43758.5453f)
        val shell = 1.02f + 0.45f * frac(sin(i * 78.233f) * 12543.123f)
        val r = sqrt((1f - y * y).coerceAtLeast(0f)) * shell
        P3(cos(a) * r, y * shell, sin(a) * r)
    }
}

private const val TAU = (PI * 2).toFloat()
private val VIOLET = Color(0xFF8B5CF6)

private fun frac(v: Float): Float = v - floor(v)

// ---------------------------------------------------------------------------
// Helper gambar bersama.
// ---------------------------------------------------------------------------

private fun DrawScope.drawGlow(proj: Projector, style: OrbStyle, radiusMul: Float, alpha: Float) {
    val r = proj.radius * radiusMul
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(style.accent.copy(alpha = alpha), Color.Transparent),
            center = proj.center,
            radius = r,
        ),
        radius = r,
        center = proj.center,
    )
}

/** Poliline 3D tertutup; alpha tiap segmen mengikuti kedalaman rata-ratanya. */
private fun DrawScope.drawPolyline3D(
    proj: Projector,
    points: List<P3>,
    scale: Float,
    ax: Float, ay: Float, az: Float,
    color: Color,
    widthPx: Float,
    alphaFar: Float,
    alphaNear: Float,
) {
    if (points.size < 2) return
    var prev = proj.place(points[0].scaled(scale), ax, ay, az)
    for (i in 1..points.size) {
        val cur = proj.place(points[i % points.size].scaled(scale), ax, ay, az)
        val depth = (prev.depth + cur.depth) * 0.5f
        drawLine(
            color = color.copy(alpha = (alphaFar + (alphaNear - alphaFar) * depth).coerceIn(0f, 1f)),
            start = prev.o, end = cur.o,
            strokeWidth = widthPx * (0.7f + 0.5f * depth),
            cap = StrokeCap.Round,
        )
        prev = cur
    }
}

/**
 * Cincin orbit miring: backbone garis + titik-titik di sepanjang cincin +
 * satelit terang yang berjalan. [phase] menggerakkan satelit & titik.
 */
private fun DrawScope.drawOrbitRing(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    ringRadius: Float,
    ax: Float, ay: Float, az: Float,
    phase: Float,
    satellites: Int,
    segments: Int = 72,
) {
    var prev: Proj? = null
    var first: Proj? = null
    for (i in 0..segments) {
        val th = i.toFloat() / segments * TAU
        val cur = proj.place(P3(cos(th) * ringRadius, sin(th) * ringRadius, 0f), ax, ay, az)
        if (first == null) first = cur
        prev?.let { p ->
            val depth = (p.depth + cur.depth) * 0.5f
            drawLine(
                color = style.accent.copy(alpha = 0.10f + 0.45f * depth),
                start = p.o, end = cur.o,
                strokeWidth = proj.radius * (0.012f + clock.amp * 0.010f) * (0.7f + 0.5f * depth),
                cap = StrokeCap.Round,
            )
        }
        if (i % 6 == 0 && i < segments) {
            drawCircle(
                color = lerp(style.accent, style.accentSoft, cur.depth)
                    .copy(alpha = 0.25f + 0.65f * cur.depth),
                radius = proj.radius * (0.016f + clock.amp * 0.012f) * cur.scale * (0.6f + 0.7f * cur.depth),
                center = cur.o,
            )
        }
        prev = cur
    }
    for (s in 0 until satellites) {
        val th = phase + s.toFloat() / satellites * TAU
        val sat = proj.place(P3(cos(th) * ringRadius, sin(th) * ringRadius, 0f), ax, ay, az)
        drawCircle(
            color = style.accentSoft.copy(alpha = 0.25f + 0.55f * sat.depth),
            radius = proj.radius * 0.055f * sat.scale,
            center = sat.o,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.35f + 0.6f * sat.depth),
            radius = proj.radius * 0.022f * sat.scale,
            center = sat.o,
        )
    }
}

/** Gelombang cincin keluar berkala di bidang ekuator miring. */
private fun DrawScope.drawWaveRings(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    count: Int,
    baseRadius: Float,
    reach: Float,
    strength: Float = 1f,
) {
    for (w in 0 until count) {
        val f = frac(clock.wave + w.toFloat() / count)
        val r = baseRadius + reach * f
        val alpha = (1f - f) * (1f - f) * 0.55f * strength.coerceIn(0f, 1.3f)
        if (alpha < 0.01f) continue
        val segments = 56
        var prev: Proj? = null
        for (i in 0..segments) {
            val th = i.toFloat() / segments * TAU
            val cur = proj.place(
                P3(cos(th) * r, sin(th) * r, 0f),
                ax = 1.18f, ay = clock.spin * 0.15f, az = 0f,
            )
            prev?.let { p ->
                val depth = (p.depth + cur.depth) * 0.5f
                drawLine(
                    color = style.accentSoft.copy(alpha = alpha * (0.35f + 0.65f * depth)),
                    start = p.o, end = cur.o,
                    strokeWidth = proj.radius * 0.014f,
                    cap = StrokeCap.Round,
                )
            }
            prev = cur
        }
    }
}

/** Langkah BEKERJA: 12 titik orbit miring, satu aktif berjalan cepat + jejak. */
private fun DrawScope.drawStepRing(proj: Projector, style: OrbStyle, clock: OrbClock) {
    val steps = 12
    val active = floor(clock.orbit / TAU * steps).toInt()
    for (i in 0 until steps) {
        val th = i.toFloat() / steps * TAU + clock.orbit * 0.12f
        val p = proj.place(P3(cos(th) * 1.36f, sin(th) * 1.36f, 0f), ax = 1.05f, ay = 0f, az = 0.25f)
        val behind = ((active - i) % steps + steps) % steps
        val glow = when (behind) {
            0 -> 1f
            1 -> 0.55f
            2 -> 0.3f
            else -> 0.12f
        }
        drawCircle(
            color = lerp(style.accent, Color.White, glow * 0.7f)
                .copy(alpha = (0.25f + 0.75f * glow) * (0.4f + 0.6f * p.depth)),
            radius = proj.radius * (0.018f + 0.026f * glow) * p.scale,
            center = p.o,
        )
    }
}

// ---------------------------------------------------------------------------
// Gaya 1: Arc Reactor oranye — torus miring, segitiga, panel HUD, lantai grid.
// ---------------------------------------------------------------------------

private fun DrawScope.drawArcReactor(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    mood: OrbMood,
) {
    drawFloorGrid(proj, style, clock)
    drawGlow(proj, style, radiusMul = 1.25f + clock.amp * 0.25f, alpha = 0.30f + clock.amp * 0.35f)

    // Tiga cincin torus, masing-masing miring & berputar di sumbu berbeda.
    drawTorus(proj, style, clock, ringR = 1.18f, tube = 0.045f,
        ax = 1.45f + 0.15f * sin(clock.time * 0.5f), ay = clock.spin * 0.55f + 2f, az = -0.35f,
        phase = clock.spin * 1.4f, dots = 84)
    drawTorus(proj, style, clock, ringR = 1.02f, tube = 0.07f,
        ax = 1.25f + 0.18f * sin(clock.time * 0.6f), ay = clock.spin * 0.9f, az = 0f,
        phase = -clock.spin * 2.0f, dots = 84)
    drawTorus(proj, style, clock, ringR = 0.86f, tube = 0.055f,
        ax = 0.5f, ay = -clock.spin * 1.25f, az = 0.6f,
        phase = clock.spin * 2.6f, dots = 72)

    drawHudTicks(proj, style, clock)
    drawHudPanel(proj, style, clock, mood, side = -1f)
    drawHudPanel(proj, style, clock, mood, side = 1f)
    drawReactorTriangle(proj, style, clock)
}

/** Titik-titik permukaan torus (anyaman phi berjalan) + backbone cincin. */
private fun DrawScope.drawTorus(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    ringR: Float,
    tube: Float,
    ax: Float, ay: Float, az: Float,
    phase: Float,
    dots: Int,
) {
    // Backbone: lingkaran mayor.
    val segments = 72
    var prev: Proj? = null
    for (i in 0..segments) {
        val th = i.toFloat() / segments * TAU
        val cur = proj.place(P3(cos(th) * ringR, sin(th) * ringR, 0f), ax, ay, az)
        prev?.let { p ->
            val depth = (p.depth + cur.depth) * 0.5f
            drawLine(
                color = style.accent.copy(alpha = 0.12f + 0.5f * depth),
                start = p.o, end = cur.o,
                strokeWidth = proj.radius * (0.014f + clock.amp * 0.014f) * (0.7f + 0.5f * depth),
                cap = StrokeCap.Round,
            )
        }
        prev = cur
    }
    // Titik torus: phi berputar mengelilingi tabung sambil theta berjalan.
    for (i in 0 until dots) {
        val th = i.toFloat() / dots * TAU
        val phi = th * 6f + phase
        val rr = ringR + tube * cos(phi)
        val p = proj.place(P3(cos(th) * rr, sin(th) * rr, tube * sin(phi)), ax, ay, az)
        drawCircle(
            color = lerp(style.accent, style.accentSoft, p.depth)
                .copy(alpha = ((0.20f + 0.75f * p.depth) * (0.75f + clock.amp * 0.45f)).coerceIn(0f, 1f)),
            radius = proj.radius * (0.020f + clock.amp * 0.016f) * p.scale * (0.55f + 0.8f * p.depth),
            center = p.o,
        )
    }
}

/** Tanda centang HUD melingkar menghadap penonton, sedikit miring. */
private fun DrawScope.drawHudTicks(proj: Projector, style: OrbStyle, clock: OrbClock) {
    val ticks = 60
    for (i in 0 until ticks) {
        val th = i.toFloat() / ticks * TAU + clock.spin * 0.22f
        val long = i % 5 == 0
        val r0 = 1.30f
        val r1 = if (long) 1.40f else 1.35f
        val a = proj.place(P3(cos(th) * r0, sin(th) * r0, 0f), ax = 0.18f, ay = 0f, az = 0f)
        val b = proj.place(P3(cos(th) * r1, sin(th) * r1, 0f), ax = 0.18f, ay = 0f, az = 0f)
        drawLine(
            color = style.accent.copy(alpha = if (long) 0.65f else 0.30f),
            start = a.o, end = b.o,
            strokeWidth = proj.radius * 0.012f,
            cap = StrokeCap.Round,
        )
    }
}

/** Segitiga inti berdenyut (ujung ke bawah, khas arc reactor). */
private fun DrawScope.drawReactorTriangle(proj: Projector, style: OrbStyle, clock: OrbClock) {
    val pulseScale = 1f + 0.04f * sin(clock.pulse) + clock.amp * 0.30f
    val wobble = 0.06f * sin(clock.time * 0.8f)
    fun trianglePath(radius: Float): Path {
        val path = Path()
        for (i in 0 until 3) {
            val th = (PI / 2).toFloat() + wobble + i * TAU / 3f
            val o = Offset(
                proj.center.x + cos(th) * radius,
                proj.center.y + sin(th) * radius,
            )
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        path.close()
        return path
    }
    val r = proj.radius * 0.44f * pulseScale
    drawPath(trianglePath(r * 1.35f), style.accent.copy(alpha = 0.16f + clock.amp * 0.30f))
    drawPath(trianglePath(r), lerp(style.accent, style.accentSoft, 0.45f).copy(alpha = 0.92f))
    drawPath(
        trianglePath(r),
        style.accentSoft.copy(alpha = 0.95f),
        style = Stroke(width = proj.radius * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(trianglePath(r * 0.52f), Color.Black.copy(alpha = 0.38f))
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = proj.radius * (0.045f + clock.amp * 0.05f) * pulseScale,
        center = proj.center,
    )
}

/** Panel HUD kecil melayang kiri/kanan: persegi wireframe miring + bar isi. */
private fun DrawScope.drawHudPanel(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    mood: OrbMood,
    side: Float,
) {
    val bob = 0.06f * sin(clock.time * 1.1f + if (side < 0) 0f else PI.toFloat())
    val center3 = P3(side * 1.34f, 0.28f + bob, -0.25f)
    val hw = 0.27f; val hh = 0.20f
    val sway = side * -0.55f + 0.08f * sin(clock.time * 0.7f + side)
    fun corner(dx: Float, dy: Float): Proj =
        proj.project(P3(dx, dy, 0f).rotX(0.15f).rotY(sway) + center3)

    val tl = corner(-hw, hh); val tr = corner(hw, hh)
    val br = corner(hw, -hh); val bl = corner(-hw, -hh)

    val fill = Path().apply {
        moveTo(tl.o.x, tl.o.y); lineTo(tr.o.x, tr.o.y)
        lineTo(br.o.x, br.o.y); lineTo(bl.o.x, bl.o.y); close()
    }
    drawPath(fill, style.accent.copy(alpha = 0.07f))
    drawPath(
        fill, style.accent.copy(alpha = 0.75f),
        style = Stroke(width = proj.radius * 0.014f, join = StrokeJoin.Round),
    )

    // Bar isi: BEKERJA = langkah terisi berurutan, selain itu gelombang halus.
    val progress = frac(clock.orbit * 0.22f)
    for (row in 0 until 3) {
        val v = 0.62f - row * 0.42f // posisi vertikal relatif -1..1
        val left = corner(-hw * 0.78f, hh * v)
        val fillFrac = if (mood == OrbMood.BEKERJA) {
            (progress * 3f - row).coerceIn(0.06f, 1f)
        } else {
            0.35f + 0.55f * (0.5f + 0.5f * sin(clock.time * 1.6f + row * 1.7f + side * 2f))
        }
        val right = corner(-hw * 0.78f + hw * 1.56f * fillFrac, hh * v)
        drawLine(
            color = style.accentSoft.copy(alpha = 0.35f),
            start = left.o,
            end = corner(hw * 0.78f, hh * v).o,
            strokeWidth = proj.radius * 0.020f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = style.accentSoft.copy(alpha = 0.9f),
            start = left.o, end = right.o,
            strokeWidth = proj.radius * 0.020f,
            cap = StrokeCap.Round,
        )
    }

    // Garis penghubung putus-putus dari panel ke orb.
    val inner = corner(-side * hw, 0f)
    val target = Offset(proj.center.x + side * proj.radius * 0.95f, proj.center.y - proj.radius * 0.18f)
    val dashes = 6
    for (d in 0 until dashes) {
        if (d % 2 == 1) continue
        val t0 = d.toFloat() / dashes; val t1 = (d + 1).toFloat() / dashes
        drawLine(
            color = style.accent.copy(alpha = 0.45f),
            start = Offset(
                inner.o.x + (target.x - inner.o.x) * t0,
                inner.o.y + (target.y - inner.o.y) * t0,
            ),
            end = Offset(
                inner.o.x + (target.x - inner.o.x) * t1,
                inner.o.y + (target.y - inner.o.y) * t1,
            ),
            strokeWidth = proj.radius * 0.010f,
            cap = StrokeCap.Round,
        )
    }
}

/** Lantai grid perspektif di bawah orb + garis pindai berjalan. */
private fun DrawScope.drawFloorGrid(proj: Projector, style: OrbStyle, clock: OrbClock) {
    val floorY = -1.28f
    val sway = 0.10f * sin(clock.time * 0.4f)
    fun gp(x: Float, z: Float): Offset = proj.project(P3(x, floorY, z).rotY(sway)).o

    for (i in -4..4) {
        val x = i * 0.4f
        val edgeFade = 1f - abs(i) / 5f
        drawLine(
            color = style.accent.copy(alpha = 0.20f * edgeFade),
            start = gp(x, -1.2f), end = gp(x, 1.2f),
            strokeWidth = proj.radius * 0.008f,
        )
        val z = i * 0.3f
        drawLine(
            color = style.accent.copy(alpha = 0.16f * edgeFade),
            start = gp(-1.6f, z), end = gp(1.6f, z),
            strokeWidth = proj.radius * 0.008f,
        )
    }
    val scanZ = -1.2f + 2.4f * frac(clock.time * 0.14f)
    drawLine(
        color = style.accentSoft.copy(alpha = 0.45f),
        start = gp(-1.6f, scanZ), end = gp(1.6f, scanZ),
        strokeWidth = proj.radius * 0.012f,
        cap = StrokeCap.Round,
    )
}

// ---------------------------------------------------------------------------
// Gaya 2: Orb Hologram cyan — bola wireframe, cincin orbit, partikel.
// ---------------------------------------------------------------------------

private fun DrawScope.drawHologram(proj: Projector, style: OrbStyle, clock: OrbClock) {
    drawGlow(proj, style, radiusMul = 1.3f + clock.amp * 0.25f, alpha = 0.26f + clock.amp * 0.35f)

    // Partikel melayang di kulit luar, berputar lambat berlawanan.
    for ((i, p) in PARTICLES.withIndex()) {
        val bobScale = 1f + 0.05f * sin(clock.time * 1.3f + i * 1.7f) + clock.amp * 0.28f
        val q = proj.place(p.scaled(bobScale), ax = 0.35f, ay = -clock.spin * 0.35f, az = 0f)
        drawCircle(
            color = lerp(style.accent, style.accentSoft, q.depth)
                .copy(alpha = ((0.15f + 0.6f * q.depth) * (0.75f + clock.amp * 0.45f)).coerceIn(0f, 1f)),
            radius = proj.radius * (0.014f + clock.amp * 0.014f) * q.scale * (0.6f + 0.7f * q.depth),
            center = q.o,
        )
    }

    // Bola wireframe latitude/longitude berputar dengan kemiringan sumbu.
    val tilt = 0.38f + 0.08f * sin(clock.time * 0.5f)
    for ((index, line) in WIREFRAME.withIndex()) {
        val equator = index == 2
        drawPolyline3D(
            proj, line,
            scale = 0.84f + clock.amp * 0.08f,
            ax = tilt, ay = clock.spin, az = 0.12f,
            color = if (equator) style.accentSoft else style.accent,
            widthPx = proj.radius * (if (equator) 0.016f else 0.011f) * (1f + clock.amp * 0.9f),
            alphaFar = 0.07f,
            alphaNear = (if (equator) 0.85f else 0.60f) * (0.8f + clock.amp * 0.35f),
        )
    }

    // Inti terang berdenyut.
    val corePulse = 1f + 0.05f * sin(clock.pulse) + clock.amp * 0.55f
    drawCircle(
        color = style.accent.copy(alpha = 0.35f),
        radius = proj.radius * 0.20f * corePulse,
        center = proj.center,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = proj.radius * 0.075f * corePulse,
        center = proj.center,
    )

    // Dua cincin orbit miring beda arah dengan satelit.
    drawOrbitRing(
        proj, style, clock, ringRadius = 1.16f,
        ax = 1.15f, ay = clock.spin * 0.7f, az = 0f,
        phase = clock.orbit, satellites = 2,
    )
    drawOrbitRing(
        proj, style, clock, ringRadius = 1.32f,
        ax = 0.45f, ay = -clock.spin * 0.5f, az = 0.7f,
        phase = -clock.orbit * 0.8f, satellites = 1,
    )
}

// ---------------------------------------------------------------------------
// Gaya 3: Inti Partikel ungu/magenta — bola Fibonacci + gelombang cincin.
// ---------------------------------------------------------------------------

private fun DrawScope.drawParticleCore(
    proj: Projector,
    style: OrbStyle,
    clock: OrbClock,
    mood: OrbMood,
) {
    drawGlow(proj, style, radiusMul = 1.35f + clock.amp * 0.3f, alpha = 0.30f + clock.amp * 0.35f)
    drawWaveRings(
        proj, style, clock,
        count = if (mood == OrbMood.MENDENGARKAN) 4 else 3,
        baseRadius = 0.88f, reach = 0.68f,
        strength = 0.4f + clock.amp,
    )

    val tilt = 0.42f + 0.10f * sin(clock.time * 0.45f)
    val projected = FIBONACCI.mapIndexed { i, p ->
        // Riak denyut merambat dari kutub ke kutub.
        val ripple = 1f + (0.03f + clock.amp * 0.16f) * sin(clock.pulse - p.y * 2.4f) + clock.amp * 0.12f
        val q = proj.place(p.scaled(0.82f * ripple), ax = tilt, ay = clock.spin, az = 0.15f)
        Triple(i, p, q)
    }
    // Dua lintasan: belakang dulu, depan belakangan (tanpa sort per frame).
    for (frontPass in booleanArrayOf(false, true)) {
        for ((i, _, q) in projected) {
            if ((q.depth >= 0.5f) != frontPass) continue
            val base = if (i % 5 == 0) VIOLET else style.accent
            drawCircle(
                color = lerp(base, style.accentSoft, q.depth)
                    .copy(alpha = ((0.18f + 0.78f * q.depth) * (0.75f + clock.amp * 0.45f)).coerceIn(0f, 1f)),
                radius = proj.radius * (0.021f + clock.amp * 0.018f) * q.scale * (0.5f + 0.9f * q.depth),
                center = q.o,
            )
        }
    }

    val corePulse = 1f + 0.05f * sin(clock.pulse) + clock.amp * 0.60f
    drawCircle(
        color = style.accent.copy(alpha = 0.40f),
        radius = proj.radius * 0.24f * corePulse,
        center = proj.center,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = proj.radius * 0.07f * corePulse,
        center = proj.center,
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun JarvisOrbPreview() {
    JarvisOrb(style = OrbStyle.ARC_REACTOR, mood = OrbMood.SIAGA)
}
