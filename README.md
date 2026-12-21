# Auto Trading Crypto + Gold (Android, PAPER)

Aplikasi Android native buat belajar auto trading crypto (BTC, ETH, SOL, XRP, ADA, LINK, AVAX, DOGE) + emas (PAXG).
**Mode paper**: duit bohongan, harga asli dari API publik Kraken. Nggak ada eksekusi uang asli,
nggak ada kolom seed phrase/private key/password/API key. Bukan nasihat keuangan.

## Tampilan v1.1.0 (redesign profesional)
Bottom navigation 5 tab: **Dashboard** (hero portofolio + status mesin + sinyal teratas),
**Scanner** (kartu 9 aset + sparkline, badge skor, ketuk kartu buat papan 9 syarat centang/silang,
urut Skor/%24j/Syarat), **Posisi** (bar SL–impas–TP + PnL), **Jurnal** (filter Semua/Buy/Sell/Info),
**Pengaturan** (modal/risiko, mesin, update GitHub, kill switch, keamanan).
Dark theme premium satu aksen emas; hijau/merah hanya buat naik/turun/sinyal.

## Cara install di HP
1. Unduh `auto-trading-crypto-gold.apk` ke HP (TECNO POVA 6 / Android 8+).
2. Buka file-nya, izinkan "Install aplikasi tidak dikenal" untuk file manager/browser yang dipakai.
3. Install, buka aplikasi, izinkan notifikasi.
4. Tekan **Scan sekarang** buat lihat sinyal, lalu **Nyalakan mesin latar belakang** biar scan berkala jalan.
5. Atur modal paper + risiko % di Pengaturan. SL/TP dihitung otomatis dari modal.

## Risk manager otomatis (v1.2.0)
Ketik modal di Pengaturan, rencana aman langsung dihitung + preview live:
- Modal kecil (<Rp500rb): risiko 1%/posisi, maks 2 posisi, eksposur maks 60%, cadangan cash 40%.
- Modal menengah (Rp500rb–<Rp5jt): risiko 1,5%, maks 3 posisi, eksposur 75%.
- Modal besar (≥Rp5jt): risiko maks 2%, maks 4 posisi, eksposur 80%.
- Contoh modal Rp100.000: risiko maks Rp1.000/posisi, maks 2 posisi, eksposur maks Rp60.000,
  cadangan Rp40.000, cap Rp30.000/posisi. SL -3% → pasang Rp30.000 (kena cap), rugi maks Rp900,
  TP +6% target +Rp1.800. SL -4% → pasang Rp25.000, rugi maks Rp1.000, TP +8% target +Rp2.000.
- Ukuran posisi = risiko Rp / jarak SL (ATR/support, maks 4%), dibatasi cap per posisi,
  sisa eksposur, dan cash di atas cadangan. TP = 2× jarak SL (R:R 1:2).
- Risiko % bisa diisi manual buat override; kosongkan = otomatis aman mengikuti modal.
- Dashboard + kartu aset Scanner menampilkan ringkasan/rencana posisi dengan angka Rupiah.

## Cara kerja auto buy/sell
- Scanner menilai 9 syarat: skor ≥60, tren EMA naik, timeframe 1j/4j/harian searah, ADX ≥20,
  RSI 45–72, volume mendukung, tanpa divergensi bearish, ruang naik cukup, sinyal stabil 3 putaran.
- Cuma kalau 9/9 lolos mesin auto-buy paper. SL dari ATR/support (maks 4%), TP = 2× jarak SL,
  ukuran posisi dari risk manager otomatis mengikuti modal (lihat atas), trailing ke impas, cooldown 24 jam, kill switch.
- Mesin jalan sebagai foreground service + notifikasi, scan tiap 15–240 menit (default 30).
  Android bisa menunda scan demi baterai; matikan optimasi baterai untuk aplikasi ini kalau mau lebih rajin.

## Update dari GitHub (auto-update, v1.0.1+, tampilan baru v1.1.0)
Repo update **hardcoded di kode** (hajinaka44-boop/auto-trading-crypto) dan sejak v1.1.2
**tidak tampil/tidak bisa diedit dari Pengaturan** — di aplikasi cuma ada versi terpasang +
tombol Cek update. Aplikasi membaca `version.json` di branch `main`
(raw.githubusercontent.com) + commit terbaru, membandingkan versi, lalu mengunduh APK
hanya dari repo itu (`releases/auto-trading-crypto-gold.apk`), fallback GitHub Releases.
Di aplikasi: Pengaturan -> **Cek update** -> **Unduh & install update**.
APK update wajib keystore yang sama (`release.keystore` di folder source lokal, TIDAK ada di repo).
Backup file itu; kalau hilang, update tidak bisa menimpa aplikasi lama.

Catatan setup 21 Des 2026: repo tersebut belum berhasil dibuat otomatis karena GitHub App
Muse tidak punya izin membuat repository (403). Buat repo publik dengan nama persis
`auto-trading-crypto` di akun hajinaka44-boop, beri akses Muse GitHub App ke repo itu,
lalu Astro push source + version.json + APK dan auto-update langsung jalan.

## Build ulang
Butuh JDK 17 + Android SDK (platform android-34, build-tools 34.0.0), tanpa Gradle:

```bash
cd ~/workspace/auto-trading-android-src
bash build.sh
# hasil: ~/workspace/your_files/auto-trading-android/auto-trading-crypto-gold.apk
```

## Batasan jujur
- Paper trading saja; hasil simulasi bukan jaminan hasil uang asli (fee/slippage asli, emosi, likuiditas beda).
- Sinyal teknikal sederhana (EMA/RSI/ADX/volume), bukan prediksi pasti.
- Background dibatasi Android (Doze/optimasi baterai OEM); scan bisa telat.
- Update dari repo hajinaka44-boop/auto-trading-crypto; aplikasi tidak mengunduh dari sumber lain.
- Kurs USD/IDR diatur manual di Pengaturan (default Rp16.000).
