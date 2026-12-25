# Jarvis — asisten pribadi Kyra di HP

Jarvis tinggal di HP Kyra: otaknya model AI lewat **9router** atau API key,
ingatannya **Memora** di laptop Kyra, tangannya bisa mengoperasikan HP,
suaranya Bahasa Indonesia, dan dia anggota kantor **Muse Talk** — Paijo
(manager) memberi tugas lewat grup, Jarvis mengerjakan lalu melapor balik.

Versi 0.2.1: 4 fase + suara natural + animasi 3D (di bawah).

## Fase 1 — Chat + otak + Memora

1. Tab **Pengaturan → Otak**: pilih preset.
   - **9router**: base URL `http://IP-tailscale-laptop:20128/v1`, model = nama combo/model di 9router. API key kosongkan bila 9router-mu tanpa key.
   - **OpenRouter**: base URL terisi otomatis, isi API key + nama model.
   - **Custom**: endpoint OpenAI-compatible apa pun.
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
- **Suara (v0.2.0)** Pengaturan → Suara: pilih **Cewek/Cowok** dan mesin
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
