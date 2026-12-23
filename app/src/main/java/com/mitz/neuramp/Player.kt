package com.mitz.neuramp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import kotlin.random.Random

/** Motor de áudio único do app. MediaPlayer nativo: MP3, FLAC, OGG, Opus, WAV, AAC/M4A, MIDI... */
object Player {
    interface Listener {
        fun onPlayerChanged(trackChanged: Boolean)
    }

    private lateinit var app: Context
    private lateinit var am: AudioManager
    private var mp: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<Listener>()
    private val history = ArrayList<Int>()
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private var focusReq: AudioFocusRequest? = null
    private var resumeOnFocus = false
    private var errors = 0
    private var loading = false
    private var playWhenReady = false

    var sessionId = 0
        private set
    var library: List<Track> = emptyList()
        private set
    var queue: List<Track> = emptyList()
        private set
    var index = -1
        private set
    /** De onde veio a fila atual (biblioteca, playlist X, arquivos avulsos...). */
    var queueName: String? = null
        private set
    var playing = false
        private set
    var prepared = false
        private set

    var shuffle = false
        set(v) { field = v; Prefs.shuffle = v; emit(false) }
    var repeat = 0 // 0 = desligado, 1 = repetir tudo, 2 = repetir uma
        set(v) { field = v; Prefs.repeat = v; emit(false) }

    var eq: Equalizer? = null
        private set
    var bass: BassBoost? = null
        private set

    val current: Track? get() = queue.getOrNull(index)

    fun init(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        Prefs.init(app)
        am = app.getSystemService(AudioManager::class.java)
        sessionId = am.generateAudioSessionId()
        shuffle = Prefs.shuffle
        repeat = Prefs.repeat
        ensureFx()
    }

    fun addListener(l: Listener) { listeners.add(l) }
    fun removeListener(l: Listener) { listeners.remove(l) }
    private fun emit(trackChanged: Boolean) {
        for (l in listeners.toList()) l.onPlayerChanged(trackChanged)
    }

    fun hasPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return app.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    }

    fun scan(done: () -> Unit) {
        Thread {
            val l = Library.scan(app)
            main.post {
                library = l
                if (queue.isEmpty() && l.isNotEmpty()) restoreLast()
                done()
                emit(false)
            }
        }.start()
    }

    private fun restoreLast() {
        val id = Prefs.lastId
        val i = library.indexOfFirst { it.id == id }
        if (i >= 0) {
            queue = library
            queueName = null
            index = i
            load(false, Prefs.lastPos)
        }
    }

    fun playList(list: List<Track>, i: Int, name: String? = null) {
        if (list.isEmpty()) return
        queue = list
        queueName = name
        index = i.coerceIn(0, list.lastIndex)
        history.clear()
        errors = 0
        load(true)
    }

    fun playUris(uris: List<Uri>) {
        Thread {
            val tracks = uris.mapIndexed { n, u -> Library.fromUri(app, u, n) }
            main.post { playList(tracks, 0, "Arquivos avulsos") }
        }.start()
    }

    private fun load(auto: Boolean, seekTo: Int = 0) {
        val t = current ?: return
        val p = mp ?: MediaPlayer().also {
            it.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
            mp = it
        }
        prepared = false
        loading = true
        playWhenReady = auto
        try {
            p.reset()
            p.setAudioSessionId(sessionId)
            p.setAudioAttributes(attrs)
            p.setOnPreparedListener { m ->
                loading = false
                prepared = true
                errors = 0
                ensureFx()
                if (seekTo > 0) m.seekTo(seekTo)
                if (playWhenReady) start() else emit(false)
            }
            p.setOnCompletionListener { onComplete() }
            p.setOnErrorListener { _, _, _ -> onError(); true }
            p.setDataSource(app, t.uri)
            p.prepareAsync()
        } catch (e: Exception) {
            onError()
        }
        if (t.id > -1000L) Prefs.lastId = t.id
        emit(true)
    }

    private fun onError() {
        val wasPlaying = playWhenReady || playing
        loading = false
        prepared = false
        playing = false
        errors++
        Toast.makeText(app, "Não deu pra tocar: ${current?.title ?: "?"}", Toast.LENGTH_SHORT).show()
        if (errors < 5 && queue.size > 1) main.postDelayed({ step(1, wasPlaying) }, 400)
        else emit(false)
    }

    private fun onComplete() {
        when {
            repeat == 2 -> { mp?.seekTo(0); mp?.start() }
            shuffle || repeat == 1 || index < queue.lastIndex -> step(1, true)
            else -> {
                playing = false
                playWhenReady = false
                mp?.seekTo(0)
                emit(false)
            }
        }
    }

    private fun step(dir: Int, auto: Boolean) {
        if (queue.isEmpty()) return
        if (dir > 0) {
            if (shuffle && queue.size > 1) {
                history.add(index)
                if (history.size > 200) history.removeAt(0)
                var n: Int
                do { n = Random.nextInt(queue.size) } while (n == index)
                index = n
            } else {
                index = (index + 1) % queue.size
            }
        } else {
            index = if (shuffle && history.isNotEmpty()) history.removeAt(history.lastIndex)
            else if (index <= 0) queue.lastIndex else index - 1
        }
        load(auto)
    }

    fun next() { step(1, playing || playWhenReady) }

    fun prev() {
        if (position() > 3000) seek(0) else step(-1, playing || playWhenReady)
    }

    fun start() {
        if (current == null) return
        val p = mp
        if (p == null || !prepared) {
            playWhenReady = true
            if (!loading) load(true)
            return
        }
        if (!requestFocus()) return
        p.start()
        playing = true
        playWhenReady = true
        try {
            app.startForegroundService(Intent(app, PlaybackService::class.java))
        } catch (e: Exception) {
            // Android pode recusar iniciar serviço em segundo plano; a música toca mesmo assim.
        }
        emit(false)
    }

    fun pause() {
        resumeOnFocus = false
        pauseInternal()
    }

    private fun pauseInternal() {
        playWhenReady = false
        if (playing) {
            try { mp?.pause() } catch (e: Exception) {}
            playing = false
        }
        Prefs.lastPos = position()
        emit(false)
    }

    fun toggle() {
        if (queue.isEmpty()) {
            if (library.isEmpty() && hasPermission()) library = Library.scan(app)
            if (library.isNotEmpty()) playList(library, 0)
            return
        }
        if (playing) pause() else start()
    }

    fun position(): Int {
        if (!prepared) return 0
        return try { mp?.currentPosition ?: 0 } catch (e: Exception) { 0 }
    }

    fun duration(): Int {
        val d = if (!prepared) 0 else (try { mp?.duration ?: 0 } catch (e: Exception) { 0 })
        return if (d > 0) d else (current?.duration ?: 0L).toInt()
    }

    fun seek(ms: Int) {
        if (prepared) try { mp?.seekTo(ms) } catch (e: Exception) {}
        emit(false)
    }

    // ---------- foco de áudio ----------
    private val focusListener = AudioManager.OnAudioFocusChangeListener { f ->
        when (f) {
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (playing) { pauseInternal(); resumeOnFocus = true }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> mp?.setVolume(0.25f, 0.25f)
            AudioManager.AUDIOFOCUS_GAIN -> {
                mp?.setVolume(1f, 1f)
                if (resumeOnFocus) { resumeOnFocus = false; start() }
            }
        }
    }

    private fun requestFocus(): Boolean {
        val r = focusReq ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusReq = it }
        return am.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    // ---------- equalizador ----------
    var eqOn: Boolean
        get() = Prefs.eqOn
        set(v) { Prefs.eqOn = v; applyFx() }

    fun ensureFx() {
        if (eq == null) eq = try { Equalizer(0, sessionId) } catch (e: Throwable) { null }
        if (bass == null) bass = try { BassBoost(0, sessionId) } catch (e: Throwable) { null }
        applyFx()
    }

    fun bandCount(): Int = try { eq?.numberOfBands?.toInt() ?: 0 } catch (e: Throwable) { 0 }

    fun levels(): IntArray {
        val saved = Prefs.eqLevels.split(",").mapNotNull { it.toIntOrNull() }
        return IntArray(bandCount()) { saved.getOrElse(it) { 0 } }
    }

    fun setLevel(band: Int, mb: Int) {
        val l = levels()
        if (band !in l.indices) return
        l[band] = mb
        Prefs.eqLevels = l.joinToString(",")
        try { eq?.setBandLevel(band.toShort(), mb.toShort()) } catch (e: Throwable) {}
    }

    fun usePreset(i: Int) {
        val e = eq ?: return
        try {
            e.usePreset(i.toShort())
            val l = IntArray(bandCount()) { e.getBandLevel(it.toShort()).toInt() }
            Prefs.eqLevels = l.joinToString(",")
        } catch (x: Throwable) {}
        applyFx()
    }

    fun setBass(v: Int) {
        Prefs.bass = v
        applyFx()
    }

    fun applyFx() {
        val on = Prefs.eqOn
        eq?.let { e ->
            try {
                val l = levels()
                for (b in l.indices) e.setBandLevel(b.toShort(), l[b].toShort())
                e.enabled = on
            } catch (x: Throwable) {}
        }
        bass?.let { b ->
            try {
                if (b.strengthSupported) b.setStrength(Prefs.bass.toShort())
                b.enabled = on && Prefs.bass > 0
            } catch (x: Throwable) {}
        }
    }
}
