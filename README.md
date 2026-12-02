# WaStikerAudio

Aplikasi Android untuk membuat paket stiker WhatsApp dan menyiapkan klip untuk **stiker bersuara** (sound sticker).

## Status stiker audio

Per 2 Desember 2026, API resmi stiker pihak ketiga WhatsApp (ContentProvider + intent
`com.whatsapp.intent.action.ENABLE_STICKER_PACK`) **belum mendukung audio**
(lihat [WhatsApp/stickers#1163](https://github.com/WhatsApp/stickers/issues/1163)).
Karena itu aplikasi ini memakai dua jalur resmi:

1. **Paket stiker** (menu "Paket stiker"): gambar diubah ke WebP statis 512x512 (maks. 100 KB), disusun
   menjadi satu paket (min. 3, maks. 30 stiker) dan ditambahkan ke koleksi WhatsApp lewat API resmi.
   Stiker pada jalur ini **tanpa suara**.
2. **Klip stiker bersuara** (menu "Siapkan klip stiker bersuara"): memotong video 5 atau 10 detik tanpa
   encode ulang (MediaExtractor/MediaMuxer), dengan suara asli video atau audio pengganti berformat AAC (.m4a),
   lalu menyimpannya ke Galeri (`Movies/WaStikerAudio`). Setelah itu buat stikernya di editor bawaan WhatsApp:
   *ikon stiker > Buat stiker > pilih klip > tombol audio > Suara asli*.
   Fitur stiker bersuara di WhatsApp sendiri masih bertahap (beta Android 2.26.47.1).

Begitu WhatsApp merilis API audio untuk pihak ketiga, jalur 1 bisa diperluas supaya stiker bersuara masuk
ke koleksi langsung.

## Build

Persyaratan: Android Studio (JDK 17), minSdk 29.

```
# dari Android Studio: Open project > Run
# atau dengan Gradle 8.9+
gradle assembleDebug
```

CI (GitHub Actions) membangun APK debug di setiap push; unduh dari tab *Actions > Artifacts*.
Push tag `v*` (mis. `v0.1.0`) untuk menerbitkan APK ke *Releases*.

## Catatan teknis

- Provider: `StickerContentProvider` (authority `<applicationId>.stickercontentprovider`, `readPermission=com.whatsapp.sticker.READ`).
- Klip dimulai dari keyframe terdekat sebelum titik mulai yang diminta, jadi bisa sedikit lebih awal.
- Belum ada dukungan stiker animasi (butuh encoder WebP animasi).
