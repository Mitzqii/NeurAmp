package com.mitz.neuramp

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Playlist(val id: Long, var name: String, val tracks: ArrayList<Track>) {
    fun totalMs(): Long = tracks.sumOf { it.duration }
}

/** Playlists salvas num JSON privado do app. Cada faixa guarda uma "foto" dos dados,
 *  então arquivos avulsos continuam aparecendo mesmo fora da biblioteca. */
object Playlists {
    val all = ArrayList<Playlist>()
    private var file: File? = null

    fun init(c: Context) {
        if (file != null) return
        file = File(c.applicationContext.filesDir, "playlists.json")
        load()
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        try {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ts = ArrayList<Track>()
                val ja = o.optJSONArray("t") ?: JSONArray()
                for (k in 0 until ja.length()) {
                    val t = ja.getJSONObject(k)
                    ts.add(
                        Track(
                            t.optLong("id"),
                            Uri.parse(t.optString("u")),
                            t.optString("ti", "Sem título"),
                            t.optString("ar", ""),
                            t.optString("al", ""),
                            t.optLong("d")
                        )
                    )
                }
                all.add(Playlist(o.optLong("id"), o.optString("n", "Playlist"), ts))
            }
        } catch (e: Exception) {
            // arquivo corrompido: começa do zero sem derrubar o app
        }
    }

    fun save() {
        val f = file ?: return
        val arr = JSONArray()
        for (p in all) {
            val ja = JSONArray()
            for (t in p.tracks) {
                ja.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("u", t.uri.toString())
                        .put("ti", t.title)
                        .put("ar", t.artist)
                        .put("al", t.album)
                        .put("d", t.duration)
                )
            }
            arr.put(JSONObject().put("id", p.id).put("n", p.name).put("t", ja))
        }
        try {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(f)) {
                f.writeText(arr.toString())
                tmp.delete()
            }
        } catch (e: Exception) {
        }
    }

    fun create(name: String): Playlist {
        val p = Playlist(System.currentTimeMillis(), name, ArrayList())
        all.add(p)
        save()
        return p
    }

    fun rename(p: Playlist, name: String) {
        p.name = name
        save()
    }

    fun delete(p: Playlist) {
        all.remove(p)
        save()
    }

    /** Adiciona pulando repetidas. Devolve quantas entraram. */
    fun add(p: Playlist, tracks: List<Track>): Int {
        val have = HashSet<String>()
        p.tracks.forEach { have.add(it.uri.toString()) }
        var n = 0
        for (t in tracks) {
            if (have.add(t.uri.toString())) {
                p.tracks.add(t)
                n++
            }
        }
        if (n > 0) save()
        return n
    }

    fun removeAt(p: Playlist, i: Int) {
        if (i in p.tracks.indices) {
            p.tracks.removeAt(i)
            save()
        }
    }

    fun move(p: Playlist, i: Int, dir: Int) {
        val j = i + dir
        if (i !in p.tracks.indices || j !in p.tracks.indices) return
        val t = p.tracks[i]
        p.tracks[i] = p.tracks[j]
        p.tracks[j] = t
        save()
    }

    /** Troca as "fotos" pelas versões atuais da biblioteca, quando existem. */
    fun resolve(p: Playlist): List<Track> {
        val byId = HashMap<Long, Track>()
        for (t in Player.library) byId[t.id] = t
        return p.tracks.map { t -> if (t.id >= 0) byId[t.id] ?: t else t }
    }
}
