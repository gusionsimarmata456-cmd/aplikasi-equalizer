# Aplikasi Equalizer — Source Code

## Struktur
- `web/index.html` — aplikasi equalizer lengkap (HTML + CSS + JavaScript dalam satu file, memakai Web Audio API). Buka langsung di browser, atau edit pakai VS Code.
- `pc/` — versi desktop Windows (Electron). Jalankan: `npm install` lalu `npm start`. File utamanya `main.js` dan `index.html`.
- `android/` — versi Android (WebView native). `AndroidManifest.xml`, kode Java di `src/com/rajul/equalizer/MainActivity.java`, dan halaman equalizer di `assets/index.html`.

## Cara edit
Ubah `web/index.html` untuk mengubah tampilan/fitur equalizer, lalu salin file yang sama ke `pc/index.html` dan `android/assets/index.html` supaya semua versi ikut berubah.

## Android — Mode Sistem & Latar Belakang
Versi Android 2.0 punya Mode Sistem: foreground service menjaga equalizer tetap jalan di latar belakang, dan efek audio global Android (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer pada session 0) menerapkan setelan fader ke aplikasi media lain sejauh perangkat mengizinkan. Android tidak menjamin semua aplikasi terpengaruh; hasilnya tergantung perangkat dan aplikasi.

## Versi 3.0
Penyempurnaan: setelan otomatis tersimpan, tombol A/B bypass, limiter anti-pecah, ekspor/impor preset JSON, playlist, shortcut keyboard, dan timer tidur. Android naik ke versionName 3.0 (versionCode 3), PC Windows ke 3.0.0.

## Versi 3.1
Panel Pengaturan (tema terang/gelap/ikut sistem, bahasa Indonesia/English, kualitas visualizer, ekspor/impor/reset setelan) dan Akun lokal (daftar/masuk/keluar, preset & setelan terpisah per akun, tersimpan hanya di perangkat — bukan cloud, tidak sinkron antar perangkat, kata sandi tidak bisa dipulihkan), plus menu Download APK & PC. Android naik ke versionName 3.1 (versionCode 4), PC Windows ke 3.1.0.

## Versi 3.2
Menu utama lengkap per menu: Beranda, Preset, Playlist, Efek, Mode Sistem, Pengaturan, Akun, Download, Bantuan, dan Tentang. Di APK Android, sakelar Mode Sistem sekarang berada di dalam menu Mode Sistem. Android naik ke versionName 3.2 (versionCode 5), PC Windows dan package web ke 3.2.0.

## Versi 3.3
Tampilan baru terinspirasi aplikasi equalizer mobile: kartu EQ besar dengan fader titik + kurva, tiga kenop Bass Dalam / Detail Jernih / Ruang Virtual, kartu Volume, aksen ungu-cyan. Fitur Cek Update memeriksa rilis terbaru via GitHub API (perlu internet). Di APK, kenop Bass Dalam mengatur kekuatan BassBoost Mode Sistem; Detail Jernih dan Ruang Virtual tersinkron lewat slider clarity/reverb ke efek sistem. PC Windows dan package web 3.3.0.

### Versi 3.3 final
Perbaikan spektrum: data analyser float dB (`getFloatFrequencyData`), puncak per band, dan meter level dari time-domain. Sumber baru "Nada Tes" (sapuan nada 20 Hz–16 kHz berputar terus buat mengecek spektrum dan efek tiap band) dan tab/sumber "Suara Latar" (mikrofon menangkap suara sekitar lalu memprosesnya pakai EQ dan menampilkannya di spektrum; perlu izin mikrofon, pakai headphone agar tidak feedback, dan mic hanya membaca suara sekitar — bukan suara aplikasi lain). Android versionName 3.3 (versionCode 7, update dari build 3.3 awal versionCode 6), PC Windows dan package web tetap 3.3.0.

### Versi 3.3 final (rebuild)
- Tautan download di aplikasi mengarah ke rilis v3.3.
- Judul lagu dari HP/file audio ditampilkan lebih benar.
- APK versionCode 8 / versionName 3.3; PC 3.3.0.

### Versi 3.3 final (menu Download di APK)
- Menu Download disembunyikan saat berjalan di APK (deteksi `window.AndroidBridge`); download APK lewat link web resmi. Di web/PC menu Download tetap tampil.
- APK versionCode 9 / versionName 3.3; PC 3.3.0.

## Versi 3.4
Pengaturan atur tema (Gelap Neon, Ungu-Cyan, Hitam Minimalis, Terang, Ikut Sistem) dan pilihan latar keren ala equalizer (Bar Spektrum bergerak, Kurva Frekuensi, Gradasi, Polos), tersimpan otomatis. Menu Download tetap disembunyikan di APK (deteksi `window.AndroidBridge`); di web/PC tetap tampil. Android versionName 3.4 (versionCode 10), PC Windows dan package web 3.4.0.

## Versi 3.5
Fitur canggih: analisis spektrum otomatis dengan rekomendasi preset, normalisasi loudness otomatis, stereo widener, crossfeed headphone, fine-tuning parametrik per band (frekuensi & Q), tes pendengaran nada, mode hemat baterai visualizer, dan chip preset cepat. Cek Update hanya tampil di APK (di web/PC disembunyikan karena versi web selalu terbaru); menu Download tetap disembunyikan di APK. Android versionName 3.5 (versionCode 11), PC Windows dan package web 3.5.0.

## Versi 3.6
Sumber "Suara Sistem": spektrum mengikuti musik dari aplikasi lain. Di APK, bridge native membaca `android.media.audiofx.Visualizer` output sistem (session 0, perlu izin RECORD_AUDIO) dan mengirim FFT (array dB) ke halaman via `window.EqSystemBridge.onSpectrum(...)`, plus polling `AndroidBridge.getSystemSpectrum()`; metode bridge: `requestAudioPermission()`, `startSystemVisualizer()`, `stopSystemVisualizer()`. Di PC, Electron menyediakan source-id desktop (`ElectronEQ.getSystemAudioSourceId()` via preload/IPC `desktopCapturer`) untuk tangkapan loopback `getUserMedia` chromeMediaSource desktop, dan `setDisplayMediaRequestHandler` dengan audio `loopback` tanpa dialog pemilih. Di web, `getDisplayMedia` tab/layar dengan izin pengguna. Batas jujur: aplikasi ber-DRM/yang memblokir perekaman output dan sebagian HP bisa membuat musik tidak terbaca. Kenop diputar (sentuh di HP, drag/scroll di PC, keyboard panah). Cek Update hanya di APK, menu Download disembunyikan di APK. Android versionName 3.6 (versionCode 12), PC Windows dan package web 3.6.0.

## PC Windows (Installer)

Selain versi portable ZIP, tersedia installer `Equalizer-Setup.exe` (NSIS, script di `pc/installer.nsi`): klik dua kali, ikuti wizard, aplikasi terpasang di folder pengguna dengan shortcut Desktop + Start Menu dan uninstaller di Settings > Apps. Installer belum ditandatangani digital, jadi SmartScreen mungkin muncul (More info > Run anyway).
