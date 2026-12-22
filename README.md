# Auto Trading Crypto + Gold (Android, PAPER)

Aplikasi Android native buat belajar auto trading crypto (BTC, ETH, SOL, XRP, ADA, LINK, AVAX, DOGE) + emas (PAXG).
**Mode paper**: duit bohongan, harga asli dari API publik Kraken. Nggak ada eksekusi uang asli,
nggak ada kolom seed phrase/private key/password/API key. Bukan nasihat keuangan.

## Tampilan (redesign profesional v1.1.0, tab Live v1.3.0)
Bottom navigation 7 tab: **Dashboard** (hero portofolio + status mesin + sinyal teratas),
**Live** (candlestick chart + harga live + arah terdeteksi + posisi PnL live, lihat bawah),
**Scanner** (kartu 9 aset + sparkline + chip arah NAIK/TURUN/SIDEWAYS, badge skor, ketuk kartu
buat papan 9 syarat centang/silang, urut Skor/%24j/Syarat), **Posisi** (bar SL–impas–TP + PnL +
tutup manual), **Wallet** (hubungkan akun real, lihat bawah), **Jurnal** (filter Semua/Long/Short/Close/Info),
**Atur/Pengaturan** (modal/risiko, mesin, update GitHub, kill switch, keamanan).
Dark theme premium satu aksen emas; hijau/merah hanya buat naik/turun/sinyal.

## Mode sensitivitas gerbang (v1.4.0)
Pilihan di Pengaturan, tampil di Dashboard + papan syarat Scanner (tag INTI/pendukung):
- **Seimbang (default)**: minimal **7/9 syarat DAN 5 syarat inti wajib lolos semua** —
  skor, tren EMA, TF 1j/4j/harian searah, RSI sehat, tanpa divergensi berlawanan.
  Yang boleh kendor cuma pendukung: ADX, volume, ruang gerak, stabil cukup 2 putaran.
  Jadi aset oversold (RSI jebol) tetap tidak bisa masuk SHORT walau totalnya 7/9.
- **Ketat**: wajib **9/9** semua syarat (stabil 3 putaran), jarang masuk, paling aman.
Syarat adalah filter peluang, bukan jaminan hasil; SL/TP + risk manager tetap berlaku.

## Deteksi arah otomatis + Live (v1.3.0)
- Mesin mendeteksi arah tiap aset dari skor dua arah (-100..+100), EMA9/EMA21, tren
  1 jam/4 jam/harian, ADX, RSI, volume, divergensi: **lagi naik pasang LONG, lagi turun
  pasang SHORT (paper), sideways TUNGGU**.
- Gerbang kualitas 9 syarat berlaku cerminan buat kedua arah. Short: skor ≤-60, EMA turun,
  TF 1j/4j/harian turun searah, ADX ≥20, RSI 28–55 (sehat buat turun, belum oversold),
  volume mendukung, tanpa divergensi bullish, ruang turun cukup, stabil 3 putaran
  (hitungan stabil per arah; arah berbalik = reset).
- SL/TP/trailing menyesuaikan arah: long TP di atas/SL di bawah, short TP di bawah/SL di atas,
  TP = 2× jarak SL. Risk manager modal otomatis (v1.2.0) tetap membatasi maks posisi,
  eksposur, dan cadangan cash buat long+short gabungan. Cooldown 24 jam + kill switch tetap.
- **SHORT di sini simulasi paper buat belajar, bukan margin/futures asli**, nggak ada likuidasi.
- Tab **Live**: candlestick chart canvas (pilih 9 aset, timeframe 1j/4j/harian, overlay
  EMA9 emas + EMA21 biru, garis + label harga terakhir), harga live 9 aset berkedip
  hijau/merah saat berubah (refresh 15 detik selama tab dibuka), panel arah terdeteksi
  per aset, dan posisi terbuka dengan PnL live bergerak + tombol tutup manual.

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

## Cara kerja auto long/short
- Scanner menilai arah + 9 syarat per arah (long: skor ≥60, EMA naik, TF searah naik, ADX ≥20,
  RSI 45–72, volume, tanpa divergensi bearish, ruang naik, stabil 3 putaran; short cerminannya).
- Mesin buka posisi paper searah tren kalau lolos mode sensitivitas aktif (Seimbang 7/9+inti / Ketat 9/9, lihat atas). SL dari ATR/support-resistance (maks 4%), TP = 2× jarak SL,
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
KS_PASS=<password keystore lokal> bash build.sh
# hasil: ~/workspace/your_files/auto-trading-android/auto-trading-crypto-gold.apk
```

## Batasan jujur
- Paper trading saja; hasil simulasi bukan jaminan hasil uang asli (fee/slippage asli, emosi, likuiditas beda).
- Sinyal teknikal sederhana (EMA/RSI/ADX/volume), bukan prediksi pasti.
- Background dibatasi Android (Doze/optimasi baterai OEM); scan bisa telat.
- Update dari repo hajinaka44-boop/auto-trading-crypto; aplikasi tidak mengunduh dari sumber lain.
- Kurs USD/IDR diatur manual di Pengaturan (default Rp16.000).

## Menu Wallet (v1.3.2) — koneksi akun real, order real belum aktif
- Pilihan: **Binance, Bybit, OKX** (API key + secret, OKX + passphrase) dan
  **wallet Web3/DEX watch-only** (alamat publik EVM/Solana).
- API key wajib **trade-only tanpa izin withdraw** (+ whitelist IP). Tersimpan
  **terenkripsi Android Keystore (AES-GCM)** di HP, tidak pernah di-log/di-push,
  hanya dikirim ke exchange pemiliknya saat tes saldo.
- Tombol tes koneksi **read-only** mengambil saldo (Binance spot / Bybit Unified /
  OKX trading) dengan tanda tangan HMAC resmi masing-masing exchange. Saldo Web3
  dibaca dari RPC publik (ETH/SOL). **Eksekusi order real TIDAK diaktifkan** di
  rilis ini; mode trading tetap paper.
- Aplikasi tidak pernah meminta seed phrase / private key / password akun.
- **Keamanan & privasi:** seluruh data koneksi tersimpan aman di perangkat
  pengguna saja. API key terenkripsi dengan Android Keystore dan tidak pernah
  dikirim ke server kami — owner, admin, maupun pihak lain tidak dapat melihat
  atau mengaksesnya. Hanya pengguna yang memegang kendali penuh atas data
  tersebut. Mode trading saat ini paper/simulasi; koneksi akun hanya untuk
  melihat saldo dan kesiapan, eksekusi order real belum diaktifkan.
