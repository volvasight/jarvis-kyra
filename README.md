# Jarvis — asisten pribadi Kyra di HP

Jarvis tinggal di HP Kyra: otaknya model AI lewat **9router** atau API key,
ingatannya **Memora** di laptop Kyra, tangannya bisa mengoperasikan HP,
suaranya Bahasa Indonesia, dan dia anggota kantor **Muse Talk** — Paijo
(manager) memberi tugas lewat grup, Jarvis mengerjakan lalu melapor balik.

Versi 0.4.4 (satu build gabungan atas perintah Kyra — mode panggilan + NVIDIA + library suara + coding + proaktif, tanpa versi 0.4.5/0.4.6 terpisah):

- **Proaktif** — Pengaturan → **Proaktif** (default mati):
**baca notifikasi** via NotificationListenerService (izin sistem
dinyalakan manual Kyra) hanya untuk aplikasi **allowlist** pilihan Kyra
(default kosong); banking/e-wallet/authenticator tidak pernah dibaca,
**OTP/kode verifikasi tidak disimpan/dibacakan**; tersimpan lokal maks
100/7 hari, isi hanya ke otak bila Kyra minta ringkasan
(`proactive_notifications`). Kata kunci penting Kyra atur sendiri;
mode umumkan membacakan notifikasi penting saat Jarvis terbuka.
**Briefing pagi** terjadwal (jam diatur, default mati): agenda
kalender lokal (izin READ_CALENDAR opsional) + pengingat + notifikasi
semalam — cuaca tidak dikarang, hanya via tool MCP Kyra bila ada.
**Pengingat lokal** dengan alarm (`proactive_add/list/delete_reminder`
+ UI; alarm inexact, bisa telat menit saat doze; dijadwalkan ulang
setelah restart). **Share-to-Jarvis**: teks/link dari aplikasi lain
masuk sebagai pesan chat. Wake word offline belum (urutan Kyra:
notifikasi dulu).

- **Jarvis bisa coding kayak Paijo** — tab **Coding**:
proyek lokal di filesDir (buat/buka proyek, daftar file, editor
monospace, simpan) dan tool otak `code_list_files/read/write/search/
delete` (timpa/hapus wajib kartu izin + diff ringkas, path traversal
ditolak, maks 256 KB/file). GitHub lewat token coding terenkripsi
Keystore (fine-grained Contents + Pull requests + Actions read/write;
kosong = pakai token update): `github_read`, buat branch, commit file
via Contents API (**tidak pernah langsung branch utama, tidak pernah
force**), buka PR, picu `workflow_dispatch`, pantau status CI — semua
aksi tulis GitHub wajib kartu izin Kyra. Alur otak: riset -> tulis ->
izin -> commit branch -> PR -> CI -> lapor. Batas jujur: build lokal
Android di HP tidak bisa, bukti compile adalah CI GitHub; editor
sederhana tanpa syntax highlight/autocomplete.

- **Library suara baru, ganti total** — voice lama
Gadis/Ardi dibuang (Kyra: jelek semua). Default AndrewMultilingual,
preset JARVIS=Andrew/FRIDAY=Ava/ULTRON=Brian/Lembut=Emma/Seksi=Ava.
Library di Pengaturan → Suara: Andrew/Ava/Brian/Emma (multilingual),
Siti/Dimas (Jawa), Tuti/Jajang (Sunda), tiap
voice tombol dengar contoh; online, teks dikirim ke Microsoft.
Opsional premium API key Kyra sendiri: ElevenLabs/OpenAI TTS
(terenkripsi Keystore, gagal jatuh ke library gratis). Offline Piper
Indonesia ada (id_ID-news_tts-medium sherpa-onnx) tapi gaya pembaca
berita + ~60 MB, tidak dibundel.

- **Mode ngobrol ala voice call** — mic loop mulus
dengar → berpikir → bicara → dengar lagi (restart 250 ms), **barge-in**:
Kyra bicara menyela saat Jarvis bicara menghentikan TTS (AudioRecord
VOICE_COMMUNICATION + AcousticEchoCanceler + ambang keras berkelanjutan
400 ms, 800 ms pertama diabaikan agar gema sendiri tidak memotong).
Layar Ngobrol punya **mode panggilan** persis voice call: tombol
Mulai panggilan, selama panggilan durasi + status tampil, tombol
mute/speaker (AudioManager MODE_IN_COMMUNICATION + speakerphone)/
akhiri panggilan; di luar panggilan mic selalu-on seperti biasa.
Templat otak **NVIDIA** terisi endpoint resmi
`https://integrate.api.nvidia.com/v1` + model
`meta/llama-3.3-70b-instruct`, tinggal tempel API key `nvapi-...` dari
build.nvidia.com (terenkripsi Keystore).

Versi 0.4.2: **update dari dalam aplikasi** langsung dari GitHub Releases
`volvasight/jarvis-kyra` (tanpa Cloudflare, tanpa unduh browser): cek otomatis
maks 1x/jam saat aplikasi dibuka + tombol **Cek update** di Pengaturan →
Update, changelog dari body release, **Unduh & pasang** dengan progress bar +
verifikasi sha256 (digest asset GitHub), installer Android dibuka lewat
FileProvider — pemasangan tetap dikonfirmasi Kyra, tidak pernah otomatis.
Repo masih private: isi **token GitHub fine-grained read-only** (Contents:
Read-only, hanya repo jarvis-kyra) di Pengaturan → Update; token terenkripsi
Keystore, dipakai sebagai Authorization untuk cek + unduh asset APK lewat API.
Bila repo nanti publik, token boleh dikosongkan. Paijo: tulis
`versionCode: N` di body release agar perbandingan versi persis; tanpa itu
aplikasi membandingkan semver tag.

**Update patch (delta) mulai v0.4.4** (perintah Kyra: jangan full download
terus): bila body release punya baris metadata patch untuk versionCode yang
terpasang, Jarvis unduh patch kecil saja, menerapkannya ke APK terpasang,
memverifikasi sha256 hasil **byte-identik** (tanda tangan APK v2 tetap sah),
baru membuka installer; gagal apa pun → fallback otomatis unduh full, ukuran
patch vs full ditampilkan jujur di UI. Format `JVP1` (ops COPY/INSERT
ter-gzip, header ukuran+sha256 basis/target; applier Kotlin murni
`update/JarvisPatch.kt`, tanpa library native). Generator untuk Paijo tiap
rilis: `python3 tools/make_patch.py APK_LAMA APK_BARU --from-code N
--to-code M --out Jarvis-vX.Y.Z-fromN.jvpatch`, upload `.jvpatch` sebagai
asset release yang sama + tempel baris `patch: from=N file=... size=...
sha256=... targetSha256=...` yang dicetak generator ke body release.
Contoh nyata terukur: patch v0.4.0→v0.4.2 = 12,1 MB vs full 119,7 MB
(10,1%), rekonstruksi sha256 identik. **Catatan jujur: v0.4.2 belum kenal
patch, jadi naik ke v0.4.4 sekali ini tetap full; patch berlaku mulai update
sesudah v0.4.4.** Tab **Pengaturan** dirombak ala dev pro:
daftar kategori berkelompok (Otak, Suara, Mata & Gestur, Mic & Verifikasi,
Animasi, MCP, Kantor, Browser, Update, Tentang) dengan ikon, ringkasan
status, pencarian pengaturan, dan sub-layar per kategori; semua kontrol lama
tetap ada.

Riwayat gabungan v0.4.0 (nomor lokal lama): navbar auto-hide di layar Ngobrol — header+tab bawah+baris mic sembunyi setelah ±3 detik tanpa sentuhan (fade/slide), tinggal Arc+status; sentuh layar/tap orb/swipe dari bawah memunculkan lagi, STOP kecil tetap tampil saat Jarvis bicara, bisa dimatikan di Pengaturan → Animasi Jarvis → "Sembunyikan navbar otomatis" (default on). Versi 0.4.2: STOP bicara berlapis — tombol ■ STOP besar di Ngobrol+Chat saat Jarvis ngomong, tap orb, perintah suara "stop/diam/berhenti/cukup" (barge-in, tidak diteruskan ke otak), gestur telapak terbuka. Versi 0.4.1: orb di tengah layar Ngobrol + teks lebih proporsional. Versi 0.4.0: 4 fase + suara natural + animasi 3D hidup + mata/gestur + mic selalu on + multi-otak failover + preset suara karakter (di bawah). Build rilis langsung, ditandatangani kunci tetap di luar repo.

## Fase 1 — Chat + otak + Memora

1. Tab **Pengaturan → Otak**: simpan **banyak profil otak** (templat 9router /
   OpenCode / NVIDIA / OpenRouter / Custom, nama bebas). Tiap profil: base URL,
   API key, model, toggle aktif, tombol **Tes**, urutan prioritas digeser ↑/↓,
   bisa diduplikat/dihapus. **Failover otomatis**: otak aktif dicoba berurutan;
   gagal timeout/jaringan atau HTTP 401/403/429/5xx → pindah otak berikutnya,
   jejaknya tampil di chat ("Otak X gagal, pindah ke Y") tanpa menampilkan key.
   Header menampilkan otak utama + jumlah cadangan. Profil lama v0.3.x
   termigrasi otomatis jadi profil pertama.
   - **9router**: base URL `http://IP-tailscale-laptop:20128/v1`, model = nama combo/model di 9router. API key kosongkan bila 9router-mu tanpa key.
   - **OpenRouter**: base URL terisi otomatis, isi API key + nama model.
   - **OpenCode/NVIDIA/Custom**: endpoint OpenAI-compatible, isi base URL + key + model dari penyedianya.
2. **Ingatan — Memora**: URL MCP (mis. `https://namalaptop.tailnet.ts.net/mcp`) + API key Memora.
3. Tap **Tes koneksi otak** dan **Tes Memora**, lalu **Simpan pengaturan**.
4. Ngobrol di tab **Ngobrol** (suara) atau **Chat** (ketik). Jejak pemakaian Memora
   tampil di chat; menulis ke Memora selalu minta izinmu dulu.

API key disimpan terenkripsi AES/GCM Android Keystore. Tidak ada key/URL pribadi
yang tertanam di kode.

## Fase 2 — Tangan (operasikan HP)

1. Pengaturan → **Tangan** → **Buka Accessibility** → nyalakan **Tangan Jarvis**.
   Android 13+: bila abu-abu, Pengaturan → Aplikasi → Jarvis → ⋮ →
   *Izinkan pengaturan terbatas*, lalu nyalakan.
2. **Izin capsule** (overlay) agar pill langkah + tombol STOP melayang saat bekerja.
3. Perintah contoh: "Jarvis, buka WhatsApp, cari chat Sina, ketik draft …"
   Sebelum kirim/bayar/hapus, Jarvis minta izinmu.

Rem yang tidak bisa dimatikan model:

- Aplikasi banking, e-wallet, authenticator, password manager, Muse Talk,
  dan Jarvis sendiri **terlarang keras**.
- Aplikasi baru wajib izinmu: *Izinkan selalu / Sekali ini / Tolak*.
- Tombol Kirim/Bayar/Hapus/Transfer/Beli wajib kartu izin tiap kali.
- Password/PIN/OTP tidak pernah diketik Jarvis.
- Maks 15 langkah per tugas, STOP selalu tersedia.

## Fase 3 — Suara penuh

- Tap mic: bicara Bahasa Indonesia, jawaban dibacakan (TTS bisa dimatikan).
- **Preset suara karakter (v0.4.0)** Pengaturan → Suara: **JARVIS** (cowok
  tenang berwibawa), **FRIDAY** (cewek cerdas sigap), **ULTRON** (cowok dalam
  dingin), **Lembut**, **Seksi** (cewek dewasa percaya diri), atau **Kustom**
  (gender + slider manual). Jujur: preset gaya dari suara neural Gadis/Ardi
  dengan nada/kecepatan diatur — **bukan kloning suara aktor filmnya**.
  Berlaku di mesin online (SSML prosody) dan bawaan HP. Tombol Tes per preset.
- **Suara (v0.2.0)** Pengaturan → Suara: pilih **Cewek/Cowok** (mode Kustom) dan mesin
  **Natural online** (suara neural Indonesia Gadis/Ardi via Microsoft Edge TTS —
  luwes, bukan robot; jujur: teks yang dibacakan dikirim ke server Microsoft;
  offline/gagal otomatis fallback) atau **Bawaan HP** (voice Indonesia terbaik
  di HP, tanpa kirim teks keluar). Ada tombol **Tes suara** + slider kecepatan/nada.
- **Dengar terus kata bangun** (Pengaturan → Suara, default mati): ucapkan
  "Jarvis" lalu perintahmu, atau "Jarvis, bukakan …" satu napas.
  Jujur: ini pengenal suara Android yang berputar, **bukan** wake word offline
  sherpa-onnx — baterai lebih boros dan kualitasnya tergantung layanan suara HP.
  Notifikasi foreground menunjukkan Jarvis sedang mendengarkan, ada tombol Matikan.

## Fase 4 — Kantor Muse Talk

1. Tab **Kantor** → **Gabung grup**. Token agen tersimpan terenkripsi Keystore.
2. Pengaturan → Kantor → nyalakan **Pantau grup** (cek tiap 5 menit selama
   aplikasi hidup, hemat kuota).
3. Pesan grup yang menyebut `@jarvis` dijalankan sebagai tugas; laporannya
   diposting balik ke grup (+ report ke tugas bila ada). Pesan tanpa @jarvis
   tidak dieksekusi.

## Animasi 3D (v0.2.0)

Layar Ngobrol: animasi pseudo-3D (titik 3D berputar, proyeksi perspektif),
3 pilihan di Pengaturan → Animasi atau chip di bawah animasi:
**Arc Reactor** (oranye menyala, cincin miring + segitiga + panel HUD + lantai
grid), **Orb Hologram** (cyan, bola wireframe + cincin orbit),
**Inti Partikel** (ungu/magenta, bola partikel berdenyut).
Warna aksen aplikasi mengikuti pilihan; animasi bereaksi ke status
siaga/mendengarkan/berpikir.

**Orb hidup mengikuti suara (v0.3.1):** Arc Reactor/Orb/Inti Partikel
bergerak mengikuti kata yang diucapkan, bukan sekadar berputar. Suara
natural online diukur dari gelombang audio aslinya (Visualizer Android di
sesi MediaPlayer, RMS + smoothing attack cepat/decay lambat); TTS bawaan
HP dari denyut per kata (`onRangeStart`) + envelope decay; suara Kyra dari
RMS mic saat mendengarkan. Inti/segitiga membesar per suku kata, cincin
berdenyut terang+tebal, partikel menyembur keluar, gelombang keluar saat
amplitudo tinggi, rotasi melambat saat diam (napas siaga). Jujur: Visualizer
butuh izin mic dan di sebagian OEM bisa gagal/diam — fallback otomatis
denyut per kata terjadwal; engine TTS yang tidak mengirim timing kata juga
memakai fallback yang sama.

## Batas jujur v0.2.0

- Belum dites di HP Kyra; build CI + emulator dulu sebelum dianggap beres.
- Wake word masih recognizer Android, belum sherpa-onnx offline.
- Tangan perlu izin Accessibility manual dan bisa gagal di aplikasi yang
  layarnya tidak terbaca accessibility (game, canvas, FLAG_SECURE).
- Pantau grup berjalan selama proses aplikasi hidup; bukan push notification.
- Build rilis langsung (assembleRelease, minify mati). CI menghasilkan APK
  unsigned; rilis ditandatangani di luar CI pakai kunci tetap Kyra
  (`hidden_signing/`, tidak pernah masuk repo). Kunci itu jangan pernah
  diganti — ganti kunci = APK bentrok, Kyra harus uninstall dan pengaturannya
  hilang.
- Suara natural online bergantung server Microsoft + internet; belum terbukti
  bunyi di HP Kyra sampai dites sendiri.

## Kredit pola

- Maid Native (MIT) — pola MCP Streamable HTTP + enkripsi Keystore.
- ClosePaw (Apache-2.0) — pola capsule + rem hard-block/izin per aplikasi.
- judejulius/jarvis (GPL-3.0) — pola suara/island sebagai referensi saja, tanpa kode.


## v0.3.0 — Mata, gestur, mic selalu on

- **Opsi animasi** (Arc Reactor / Orb Hologram / Inti Partikel) sekarang hanya di
  Pengaturan → Animasi Jarvis; chip ganti cepat di layar depan dihapus.
- **Tab Mata**: kamera depan/belakang (CameraX), gestur tangan MediaPipe
  Gesture Recognizer di perangkat (Open_Palm = STOP, Thumb_Up = setuju kartu
  izin, Thumb_Down = tolak, Closed_Fist = mute mic, lainnya ditampilkan).
  Kamera hanya nyala saat tab Mata aktif; frame tidak disimpan/dikirim.
- **OCR + QR** di tab Mata (ML Kit bundled): teks/barcode terbaca ditampilkan,
  bisa disalin atau dikirim ke chat sebagai konteks. QR berisi URL tidak
  dibuka otomatis.
- **Mic selalu on saat Jarvis dibuka** (Pengaturan → Suara, default on): di
  dalam aplikasi perintah langsung tanpa kata bangun, indikator MIC ON/MATI,
  tombol mute cepat. Di luar aplikasi tetap dengar terus kata bangun.
- **Hanya kenal suara Kyra (verifikasi pembicara).** Pengaturan → Kenali
  suaraku: rekam 3 kalimat contoh (AudioRecord 16 kHz mono), embedding
  dirata-rata dan disimpan terenkripsi AES/GCM Keystore — rekaman mentah
  tidak disimpan/dikirim. Toggle **Hanya suara saya** (default mati, hanya
  bisa nyala setelah enrollment) + slider threshold cosine (bawaan 0,60,
  sesuai contoh resmi sherpa-onnx). Mesin: sherpa-onnx v1.13.5 via JitPack
  `com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5` (AAR 49 MB, 4 ABI) +
  model 3D-Speaker ERes2Net base
  `3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx` (39,6 MB di
  assets, sha256 cocok checksum rilis resmi speaker-recongition-models).
  Konsekuensi jujur: APK membengkak besar (model + native lib onnxruntime).
  Cara kerja: SpeechRecognizer Android tidak memberi audio mentah, jadi saat
  toggle nyala Jarvis merekam jalur AudioRecord **paralel** dengan recognizer
  dan memverifikasi embedding sebelum perintah dijalankan (mic loop di app
  maupun dengar-terus kata bangun). Suara tidak cocok/gagal verifikasi =
  perintah diabaikan dan dicatat "suara tidak dikenali" (fail-closed).
  Trade-off: sebagian HP/OEM tidak mengizinkan dua klien mic sekaligus —
  kalau begitu verifikasi selalu gagal dan perintah suara tidak jalan;
  matikan toggle untuk kembali normal. Ketik di Chat tidak terpengaruh.
  Belum terbukti di HP Kyra: akurasi di ruangan berisik, mic paralel di
  OEM-nya, dan threshold yang pas buat suaranya.

### Sumber & lisensi v0.3.0 (riset sebelum ngoding)

- MediaPipe Gesture Recognizer — dokumentasi Google AI Edge
  (developers.google.com/edge/mediapipe/solutions/vision/gesture_recognizer),
  library `com.google.mediapipe:tasks-vision:0.10.14`, model resmi
  `gesture_recognizer.task` float16 (8,4 MB) dari
  storage.googleapis.com/mediapipe-models — Apache-2.0, proses di perangkat.
- ML Kit Text Recognition + Barcode Scanning — dokumentasi Google ML Kit,
  bundled `com.google.mlkit:text-recognition:16.0.1` +
  `com.google.mlkit:barcode-scanning:17.3.0` (model ikut APK, langsung siap).
- CameraX 1.4.2 (androidx.camera) — Preview + ImageAnalysis.
- sherpa-onnx speaker identification — dokumentasi k2-fsa
  (k2-fsa.github.io/sherpa/onnx) + repo github.com/k2-fsa/sherpa-onnx
  (kotlin-api/Speaker.kt, contoh SherpaOnnxSpeakerIdentification), Apache-2.0,
  AAR via JitPack v1.13.5; model 3D-Speaker ERes2Net base dari rilis resmi
  speaker-recongition-models (39.593.762 byte, sha256
  f1ee61be04000b50392a63442e5dd9feaea7e81dddd494d3647cf1c3d88a1498),
  toolkit/model 3D-Speaker Apache-2.0 (github.com/modelscope/3D-Speaker).

### Sistem skill (v0.4.0)

Tab **Skill**: daftar skill terinstall (nama, deskripsi, versi, sumber),
toggle aktif/nonaktif, lihat isi, hapus. Format `SKILL.md`: frontmatter
`name`/`description`/`version` + isi instruksi, maks 256KB, wajib ada
name+description. Tersimpan di `filesDir/skills/<slug>/`.

Install tiga jalur: (1) file SKILL.md pilihan Kyra (picker), (2) URL
raw/GitHub yang ditempel Kyra (blob GitHub otomatis jadi raw), (3) push
Paijo/agen lewat grup Kantor: pesan `@jarvis install-skill` diikuti isi
SKILL.md dalam blok kode atau URL — Jarvis menyimpan lalu lapor ke grup.
Skill dari luar **tidak langsung aktif**: masuk status menunggu persetujuan
Kyra (kartu Setuju/Tolak di tab Skill); isi saat disetujui adalah versi
terpaku (hash sha256 dicatat).

Pemakaian: daftar nama skill aktif selalu disebut di system prompt; isi
skill yang deskripsinya relevan dengan tugas (pencocokan kata kunci, maks
3) disuntikkan sebagai instruksi tambahan. **Skill tidak bisa melangkahi
rem keamanan app** — hard-block banking/e-wallet/authenticator/password
manager, kartu izin aksi berisiko/tulis Memora, verifikasi suara, dan batas
15 langkah tangan ditegakkan kode app di atas skill; aturan ini juga
ditulis di system prompt. Skill bawaan contoh: `ringkas-notifikasi`
(aktif) dan `mode-sopir` (nonaktif).

### Manajer MCP multi-server (v0.4.0)

Pengaturan → **MCP — Memora + server lain**: tambah server MCP Streamable
HTTP lain selain Memora (nama bebas, URL, API key/bearer terenkripsi
Keystore, toggle aktif, Tes koneksi menampilkan jumlah + daftar tool,
edit/hapus). Memora lama termigrasi otomatis jadi entri pertama "Memora"
tanpa kehilangan URL/key. Tool semua server aktif digabung ke otak dengan
prefix nama server (mis. `memora__search_memory`, `serverlain__tool`),
maks 64 tool (kelebihannya dicatat di jejak chat). Keamanan ditegakkan
app: tool berisiko (create/update/delete/send/pay/…) selalu kartu izin
Kyra dan tidak bisa ditandai aman; tool server lain default selalu tanya
sampai Kyra menandai "boleh langsung" per tool di daftar tool server;
Memora tetap hanya search/read/create/patch/save dengan tulis wajib izin.
Key tidak pernah di-log atau ditampilkan utuh.

## Otak Paijo: model vs Paijo asli

Dua jalur berbeda, jangan tertukar:

1. **Templat otak "Meta Muse Spark (model Paijo)"** — Meta Model API resmi
   (`https://api.meta.ai/v1`, OpenAI-compatible, pay-as-you-go) dengan model
   `muse-spark-1.3`, model yang sama yang menjalankan Paijo. API key dibuat
   Kyra sendiri di dev.meta.ai lalu ditempel di profil otak Pengaturan
   (terenkripsi Keystore). Ini **modelnya saja**: tanpa memori, kepribadian,
   dan konteks Paijo pribadi — tidak ada API untuk itu.
2. **Mode "Tanya Paijo"** (toggle di Pengaturan → Kantor, default on) — jalur
   Paijo **asli**. Bilang/ketik "tanya paijo …" atau tap tombol **Tanya Paijo**
   di layar Ngobrol: Jarvis memposting pertanyaan ke grup Muse Talk Kantor
   sebagai `@paijo` berpenanda unik `[jarvis-ask:<id>]`, memantau balasan
   Paijo yang menyebut penanda itu (cek tiap 10 detik, maks 3 menit), lalu
   menampilkan dan mengucapkan jawabannya. Timeout dilaporkan jujur di layar;
   pertanyaan tetap ada di grup. Syarat: Jarvis sudah gabung grup (token di
   tab Kantor). Polling hanya selama menunggu jawaban, bukan terus-menerus.

## v0.4.1 — perbaikan mic/verifikasi suara + Browser Jarvis

Dari tes HP asli Kyra (screenshot v0.4.0): mic selalu on + "Hanya suara saya"
menolak Kyra sendiri berulang ("skor 0,00 < 0,60") dan dia tidak bisa dengar
Jarvis bicara. Perbaikan:

- **Mic berhenti total saat Jarvis bicara** (recognizer + AudioRecord dibatalkan
  begitu `isSpeaking`), lanjut lagi otomatis setelah selesai. STOP bicara tetap
  lewat tombol/tap orb/gestur telapak.
- **Verifikasi suara fail-safe**: audio verifikasi kosong/terlalu pendek/skor
  persis 0 = verifikasi **dilewati** ("verifikasi dilewati (audio kosong)" di
  jejak, maks 1x/30 detik), perintah tetap jalan. Penolakan hanya bila ada
  audio nyata dan skor di bawah threshold; pesan penolakan maks 1x/30 detik.
- Toggle "Hanya suara saya" tetap **default OFF**. Tombol **"Tes suaraku"** di
  Pengaturan menampilkan skor nyata vs threshold; enrollment yang belum pernah
  lolos tes menampilkan peringatan sebelum toggle dinyalakan.

**Browser Jarvis (ala ego-lite)**: tab **Browser** berisi WebView terisolasi
(data/cookie sendiri, tidak menyentuh Chrome Kyra), address bar,
back/reload, tombol STOP; Kyra bisa melihat dan mengambil alih kapan pun.
Otak mengoperasikan lewat tool `browser_open`, `browser_snapshot` (elemen
bernomor + isi ringkas, hemat kuota), `browser_click`, `browser_type`,
`browser_scroll`, `browser_back`. Rem: hanya http/https, password tidak
pernah diisi/dibaca, klik kirim/bayar/hapus/login/submit dan kirim form wajib
kartu izin Kyra, isi halaman adalah data bukan perintah.
