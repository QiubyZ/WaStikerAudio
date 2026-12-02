package com.qiubyz.wastikeraudio

import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Prepares a short MP4 clip (with sound) and saves it to the gallery, so it can be picked in
 * WhatsApp's own sticker editor ("Create sticker"), which is the only place sound stickers
 * can be made today.
 */
class SoundActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private var videoUri: Uri? = null
    private var audioUri: Uri? = null
    private var videoDurationMs = 0L

    private lateinit var videoInfo: TextView
    private lateinit var audioInfo: TextView
    private lateinit var status: TextView
    private lateinit var startEdit: EditText
    private lateinit var audioStartEdit: EditText
    private lateinit var group: RadioGroup
    private lateinit var radio10: RadioButton
    private lateinit var makeButton: MaterialButton

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onVideoPicked(uri)
    }
    private val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            audioUri = uri
            audioInfo.text = "Audio pengganti: dipilih (harus AAC/.m4a)"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, root) = Ui.page(this)

        root.addView(Ui.label(this, "Klip stiker bersuara", 24f, true))
        root.addView(
            Ui.label(
                this,
                "1. Pilih video. 2. (Opsional) pilih audio AAC/.m4a untuk mengganti suara video. " +
                    "3. Atur titik mulai dan durasi. 4. Buat klip, lalu buka WhatsApp > ikon stiker > " +
                    "Buat stiker > pilih klip ini > tombol audio > Suara asli.",
            ),
        )

        videoInfo = Ui.label(this, "Video: belum dipilih")
        audioInfo = Ui.label(this, "Audio pengganti: tidak dipakai (suara asli video)")
        root.addView(Ui.button(this, "Pilih video") { pickVideo.launch("video/*") })
        root.addView(videoInfo)
        root.addView(Ui.button(this, "Pilih audio pengganti (opsional)") { pickAudio.launch("audio/*") })
        root.addView(audioInfo)
        root.addView(
            Ui.button(this, "Hapus audio pengganti") {
                audioUri = null
                audioInfo.text = "Audio pengganti: tidak dipakai (suara asli video)"
            },
        )

        root.addView(Ui.label(this, "Mulai dari detik ke- (video)"))
        startEdit = Ui.edit(this, "0", "0", decimal = true)
        root.addView(startEdit)
        root.addView(Ui.label(this, "Mulai dari detik ke- (audio pengganti)"))
        audioStartEdit = Ui.edit(this, "0", "0", decimal = true)
        root.addView(audioStartEdit)

        root.addView(Ui.label(this, "Durasi klip"))
        group = RadioGroup(this)
        val radio5 = RadioButton(this).apply {
            text = "5 detik"
            id = View.generateViewId()
        }
        radio10 = RadioButton(this).apply {
            text = "10 detik"
            id = View.generateViewId()
        }
        group.addView(radio5)
        group.addView(radio10)
        group.check(radio5.id)
        root.addView(group)

        makeButton = Ui.button(this, "Buat klip & simpan ke Galeri") { makeClip() }
        root.addView(makeButton)
        status = Ui.label(this, "")
        root.addView(status)
        root.addView(Ui.button(this, "Buka WhatsApp") { openWhatsApp() })

        setContentView(scroll)
    }

    private fun onVideoPicked(uri: Uri) {
        videoUri = uri
        videoDurationMs = VideoClipper.videoDurationMs(this, uri)
        videoInfo.text = if (videoDurationMs > 0) {
            "Video: dipilih, durasi %.1f detik".format(Locale.US, videoDurationMs / 1000.0)
        } else {
            "Video: dipilih (durasi tidak terbaca)"
        }
    }

    private fun seconds(edit: EditText): Double? =
        edit.text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

    private fun makeClip() {
        val video = videoUri
        if (video == null) {
            toast("Pilih video dulu.")
            return
        }
        val startSec = seconds(startEdit)
        val audioStartSec = seconds(audioStartEdit)
        if (startSec == null || audioStartSec == null) {
            toast("Isi titik mulai dengan angka (detik).")
            return
        }
        val startMs = (startSec * 1000).toLong()
        if (videoDurationMs > 0 && startMs >= videoDurationMs) {
            toast("Titik mulai melewati akhir video.")
            return
        }
        val durationMs = if (group.checkedRadioButtonId == radio10.id) 10_000L else 5_000L
        val audioStartMs = (audioStartSec * 1000).toLong()
        val audio = audioUri

        makeButton.isEnabled = false
        status.text = "Memproses..."
        executor.execute {
            val result = runCatching {
                val tmp = File(cacheDir, "clip_${System.currentTimeMillis()}.mp4")
                try {
                    VideoClipper.clip(applicationContext, video, audio, startMs, durationMs, audioStartMs, tmp)
                    saveToGallery(tmp)
                } finally {
                    tmp.delete()
                }
            }
            runOnUiThread {
                makeButton.isEnabled = true
                result.fold(
                    onSuccess = { name ->
                        status.text = "Selesai: $name tersimpan di Galeri (Movies/WaStikerAudio). " +
                            "Buka WhatsApp > ikon stiker > Buat stiker, lalu pilih klip ini."
                    },
                    onFailure = { e ->
                        status.text = "Gagal: ${e.message ?: e.javaClass.simpleName}"
                    },
                )
            }
        }
    }

    private fun saveToGallery(src: File): String {
        val name = "WaStikerAudio_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/WaStikerAudio")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Gagal membuat berkas di Galeri.")
        val out = resolver.openOutputStream(uri) ?: error("Gagal menulis berkas di Galeri.")
        out.use { o -> src.inputStream().use { it.copyTo(o) } }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return name
    }

    private fun openWhatsApp() {
        val intent = packageManager.getLaunchIntentForPackage("com.whatsapp")
            ?: packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
        if (intent == null) {
            toast("WhatsApp tidak ditemukan.")
        } else {
            startActivity(intent)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
