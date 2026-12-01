# Lantang — Penguat Volume (Xiaomi 13T)

## Cara membuat APK
1. Ekstrak ZIP, lalu buka folder `Lantang` di Android Studio (File > Open).
2. Tunggu proses *Gradle Sync* selesai (pertama kali butuh internet untuk mengunduh Gradle dan pustaka).
3. Menu **Build > Build App Bundle(s) / APK(s) > Build APK(s)**.
4. APK ada di `app/build/outputs/apk/debug/app-debug.apk`. Salin ke HP lalu pasang
   (izinkan "Instal aplikasi tak dikenal").
   Alternatif: sambungkan HP dengan USB debugging, tekan tombol Run ▶.

## Cara pakai
1. Buka Lantang, aktifkan sakelar "Aktifkan penguat", izinkan notifikasi.
2. Geser penguatan mulai +6 dB, naikkan bertahap (maks. +15 dB).
3. Pada Xiaomi: Setelan > Aplikasi > Lantang > Mulai otomatis = ON,
   Penghemat baterai = Tanpa batasan.

## Cara kerja
- Memakai efek bawaan Android `LoudnessEnhancer` (tanpa root).
- Jalur global (sesi 0) memperkuat semua audio media bila sistem mengizinkan.
- Jalur per-sesi menempel pada pemutar yang mengumumkan sesi audionya
  (mis. Spotify, YouTube Music, VLC, pemutar musik bawaan).
- Tidak memengaruhi volume panggilan telepon biasa.
