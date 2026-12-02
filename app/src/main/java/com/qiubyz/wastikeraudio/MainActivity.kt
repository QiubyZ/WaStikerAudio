package com.qiubyz.wastikeraudio

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, root) = Ui.page(this)

        root.addView(Ui.label(this, "WaStikerAudio", 28f, true))
        root.addView(
            Ui.label(
                this,
                "Pembuat paket stiker WhatsApp dan penyiap klip untuk stiker bersuara.\n\n" +
                    "Catatan: per 2 Desember 2026, API resmi stiker pihak ketiga WhatsApp belum " +
                    "mendukung audio. Karena itu stiker bersuara dibuat lewat editor stiker bawaan " +
                    "WhatsApp (Buat stiker). Aplikasi ini menyiapkan klip video + suaranya, lalu " +
                    "menyimpannya ke Galeri supaya tinggal dipilih di editor WhatsApp.",
            ),
        )
        root.addView(
            Ui.button(this, "Paket stiker (masuk ke koleksi WhatsApp)") {
                startActivity(Intent(this, PackActivity::class.java))
            },
        )
        root.addView(
            Ui.button(this, "Siapkan klip stiker bersuara") {
                startActivity(Intent(this, SoundActivity::class.java))
            },
        )

        setContentView(scroll)
    }
}
