package com.qiubyz.wastikeraudio

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.concurrent.Executors

/** Manage the sticker pack and add it to WhatsApp through the official intent. */
class PackActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var nameEdit: EditText
    private lateinit var publisherEdit: EditText
    private lateinit var emojiEdit: EditText
    private lateinit var countText: TextView
    private lateinit var grid: GridLayout

    private val pickImages =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) addImages(uris)
        }

    private val addToWhatsApp =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                toast("Paket ditambahkan ke WhatsApp.")
            } else {
                val err = result.data?.getStringExtra("validation_error")
                if (err != null) toast("WhatsApp menolak paket: $err")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, root) = Ui.page(this)
        val pack = StickerPackStore.load(this)

        root.addView(Ui.label(this, "Paket stiker", 24f, true))
        root.addView(
            Ui.label(
                this,
                "Gambar otomatis diubah ke WebP 512x512 (maks. 100 KB). Paket butuh minimal " +
                    "3 stiker. Stiker di jalur ini tanpa suara; untuk stiker bersuara pakai menu " +
                    "\"Siapkan klip stiker bersuara\".",
            ),
        )

        nameEdit = Ui.edit(this, "Nama paket", pack.name)
        publisherEdit = Ui.edit(this, "Nama pembuat", pack.publisher)
        emojiEdit = Ui.edit(this, "Emoji untuk stiker yang ditambahkan", "😀")
        root.addView(nameEdit)
        root.addView(publisherEdit)
        root.addView(emojiEdit)

        root.addView(Ui.button(this, "Tambah gambar") { pickImages.launch("image/*") })

        countText = Ui.label(this, "")
        root.addView(countText)

        grid = GridLayout(this).apply { columnCount = 3 }
        root.addView(grid)

        root.addView(Ui.button(this, "Tambahkan paket ke WhatsApp") { addPackToWhatsApp() })

        setContentView(scroll)
        refresh()
    }

    private fun refresh() {
        val pack = StickerPackStore.load(this)
        countText.text =
            "Stiker: ${pack.stickers.size}/${StickerPackStore.MAX_STICKERS} " +
            "(minimal ${StickerPackStore.MIN_STICKERS}). Ketuk stiker untuk menghapus."
        grid.removeAllViews()
        val size = Ui.dp(this, 96)
        val margin = Ui.dp(this, 4)
        pack.stickers.forEach { sticker ->
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeFile(
                File(StickerPackStore.dir(this), sticker.fileName).path,
                opts,
            )
            val view = ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(0x22888888)
                setOnClickListener { confirmDelete(sticker) }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = size
                height = size
                setMargins(margin, margin, margin, margin)
            }
            grid.addView(view, lp)
        }
    }

    private fun confirmDelete(sticker: StickerItem) {
        AlertDialog.Builder(this)
            .setMessage("Hapus stiker ini dari paket?")
            .setPositiveButton("Hapus") { _, _ ->
                StickerPackStore.removeSticker(this, sticker.fileName)
                refresh()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun addImages(uris: List<Uri>) {
        val emoji = emojiEdit.text.toString().trim().ifEmpty { "😀" }.take(8)
        countText.text = "Memproses ${uris.size} gambar..."
        executor.execute {
            var ok = 0
            var firstError: String? = null
            for (uri in uris) {
                if (StickerPackStore.load(this).stickers.size >= StickerPackStore.MAX_STICKERS) {
                    firstError = "Batas ${StickerPackStore.MAX_STICKERS} stiker tercapai."
                    break
                }
                try {
                    val webp = StickerImageProcessor.toStickerWebp(this, uri)
                    StickerPackStore.addSticker(this, webp, emoji)
                    ok++
                } catch (e: Exception) {
                    if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                }
            }
            runOnUiThread {
                refresh()
                if (firstError != null) toast("Berhasil $ok. Masalah: $firstError")
            }
        }
    }

    private fun addPackToWhatsApp() {
        StickerPackStore.updateInfo(this, nameEdit.text.toString(), publisherEdit.text.toString())
        val pack = StickerPackStore.load(this)
        if (pack.stickers.size < StickerPackStore.MIN_STICKERS) {
            toast("Minimal ${StickerPackStore.MIN_STICKERS} stiker (sekarang ${pack.stickers.size}).")
            return
        }
        if (!StickerPackStore.writeTray(this)) {
            toast("Gagal membuat ikon paket.")
            return
        }
        val intent = Intent().apply {
            action = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
            putExtra("sticker_pack_id", pack.identifier)
            putExtra("sticker_pack_authority", "$packageName.stickercontentprovider")
            putExtra("sticker_pack_name", pack.name)
        }
        try {
            addToWhatsApp.launch(intent)
        } catch (e: ActivityNotFoundException) {
            toast("WhatsApp tidak ditemukan atau versinya terlalu lama.")
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
