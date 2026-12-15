package com.mitz.neuramp

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import java.util.concurrent.Executors

data class Track(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long
)

object Library {
    fun scan(c: Context): List<Track> {
        val out = ArrayList<Track>()
        val col = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        // Músicas marcadas como música, ou qualquer áudio com 30s+ (pega FLAC/OGG mal etiquetados)
        val sel = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 30000"
        try {
            c.contentResolver.query(col, proj, sel, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { cur ->
                val iId = cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iT = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iAr = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAl = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iD = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (cur.moveToNext()) {
                    val id = cur.getLong(iId)
                    val ar = cur.getString(iAr)
                    val artist = if (ar.isNullOrBlank() || ar == "<unknown>") "Artista desconhecido" else ar
                    val al = cur.getString(iAl)
                    out.add(
                        Track(
                            id,
                            ContentUris.withAppendedId(col, id),
                            cur.getString(iT) ?: "Sem título",
                            artist,
                            if (al.isNullOrBlank() || al == "<unknown>") "" else al,
                            cur.getLong(iD)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // sem permissão ou MediaStore indisponível: lista vazia
        }
        return out
    }

    /** Arquivo avulso (seletor ou "Abrir com"). */
    fun fromUri(c: Context, u: Uri, n: Int): Track {
        var name = u.lastPathSegment ?: "Arquivo"
        try {
            c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0)?.let { name = it }
            }
        } catch (e: Exception) {
        }
        var title = name.substringAfterLast('/').substringBeforeLast('.')
        var artist = "Arquivo avulso"
        var album = ""
        var dur = 0L
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(c, u)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { if (it.isNotBlank()) title = it }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { if (it.isNotBlank()) artist = it }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { if (it.isNotBlank()) album = it }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { dur = it }
        } catch (e: Exception) {
        } finally {
            try { r.release() } catch (e: Exception) {}
        }
        return Track(-1000L - n, u, title, artist, album, dur)
    }
}

/** Carrega capas em segundo plano, com cache pequeno. */
object Art {
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val missing = HashSet<String>()

    fun load(c: Context, uri: Uri, px: Int, cb: (Bitmap?) -> Unit) {
        val key = "$uri#$px"
        val hit = cache.get(key)
        if (hit != null) { cb(hit); return }
        if (key in missing) { cb(null); return }
        val app = c.applicationContext
        exec.execute {
            val b = thumb(app, uri, px) ?: embedded(app, uri, px)
            main.post {
                if (b != null) cache.put(key, b) else missing.add(key)
                cb(b)
            }
        }
    }

    private fun thumb(c: Context, u: Uri, px: Int): Bitmap? =
        try { c.contentResolver.loadThumbnail(u, Size(px, px), null) } catch (e: Throwable) { null }

    private fun embedded(c: Context, u: Uri, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(c, u)
            val data = r.embeddedPicture ?: return null
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeByteArray(data, 0, data.size, o)
            var ss = 1
            while (o.outWidth / (ss * 2) >= px && o.outHeight / (ss * 2) >= px) ss *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = ss
            return BitmapFactory.decodeByteArray(data, 0, data.size, o2)
        } catch (e: Throwable) {
            return null
        } finally {
            try { r.release() } catch (e: Throwable) {}
        }
    }
}
