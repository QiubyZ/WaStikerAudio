package com.qiubyz.wastikeraudio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/**
 * Cuts a short MP4 clip without re-encoding (remux only), keeping the video's own audio
 * or replacing it with an AAC audio track from another file.
 *
 * Note: the video starts at the keyframe at or before the requested start time, so the clip
 * may begin slightly earlier than asked. Audio is aligned to the video's actual start.
 */
object VideoClipper {
    private const val BUFFER_SIZE = 4 * 1024 * 1024

    fun videoDurationMs(context: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    fun clip(
        context: Context,
        videoUri: Uri,
        audioUri: Uri?,
        startMs: Long,
        durationMs: Long,
        audioStartMs: Long,
        out: File,
    ) {
        val videoEx = MediaExtractor()
        val audioEx = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            videoEx.setDataSource(context, videoUri, null)
            val vIdx = findTrack(videoEx, "video/")
            if (vIdx < 0) throw IllegalStateException("Berkas ini tidak berisi gambar video.")
            val vFormat = videoEx.getTrackFormat(vIdx)

            audioEx.setDataSource(context, audioUri ?: videoUri, null)
            val aIdx = findTrack(audioEx, "audio/")
            if (aIdx < 0) {
                throw IllegalStateException(
                    if (audioUri == null) {
                        "Video ini tidak punya suara. Pilih file audio (AAC/.m4a)."
                    } else {
                        "File audio tidak dikenali."
                    },
                )
            }
            val aFormat = audioEx.getTrackFormat(aIdx)
            val aMime = aFormat.getString(MediaFormat.KEY_MIME)
            if (aMime != MediaFormat.MIMETYPE_AUDIO_AAC) {
                throw IllegalStateException(
                    "Audio harus berformat AAC (.m4a). Format berkas ini: $aMime. " +
                        "Konversi dulu ke .m4a, atau tambahkan audio langsung di editor stiker WhatsApp.",
                )
            }

            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val rotation = rotation(context, videoUri)
            if (rotation != 0) muxer.setOrientationHint(rotation)
            val vOut = muxer.addTrack(vFormat)
            val aOut = muxer.addTrack(aFormat)
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocateDirect(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()
            val durationUs = durationMs * 1000L

            // ---- video ----
            videoEx.selectTrack(vIdx)
            videoEx.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var videoBase = -1L
            while (true) {
                val t = videoEx.sampleTime
                if (t < 0) break
                if (videoBase < 0) videoBase = t
                if (t - videoBase > durationUs) break
                buffer.clear()
                val size = videoEx.readSampleData(buffer, 0)
                if (size < 0) break
                val flags = if ((videoEx.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                info.set(0, size, (t - videoBase).coerceAtLeast(0L), flags)
                muxer.writeSampleData(vOut, buffer, info)
                videoEx.advance()
            }
            if (videoBase < 0) throw IllegalStateException("Tidak ada frame pada titik mulai itu.")

            // ---- audio ----
            val audioBase = if (audioUri != null) audioStartMs * 1000L else videoBase
            audioEx.selectTrack(aIdx)
            audioEx.seekTo(audioBase, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var wroteAudio = false
            while (true) {
                val t = audioEx.sampleTime
                if (t < 0) break
                if (t < audioBase) {
                    audioEx.advance()
                    continue
                }
                if (t - audioBase > durationUs) break
                buffer.clear()
                val size = audioEx.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, t - audioBase, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(aOut, buffer, info)
                wroteAudio = true
                audioEx.advance()
            }
            if (!wroteAudio) throw IllegalStateException("Tidak ada audio pada titik mulai itu.")
        } finally {
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (e: Exception) {
                    // ignore: muxer may fail to stop if nothing was written
                }
            }
            try {
                muxer?.release()
            } catch (e: Exception) {
                // ignore
            }
            videoEx.release()
            audioEx.release()
        }
    }

    private fun findTrack(ex: MediaExtractor, prefix: String): Int {
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun rotation(context: Context, uri: Uri): Int {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (e: Exception) {
            0
        } finally {
            r.release()
        }
    }
}
