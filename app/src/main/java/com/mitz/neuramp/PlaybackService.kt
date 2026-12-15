package com.mitz.neuramp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.IBinder

class PlaybackService : Service(), Player.Listener {
    companion object {
        const val CH = "playback"
        const val ID = 77
        const val ACT_TOGGLE = "com.mitz.neuramp.TOGGLE"
        const val ACT_NEXT = "com.mitz.neuramp.NEXT"
        const val ACT_PREV = "com.mitz.neuramp.PREV"
        const val ACT_CLOSE = "com.mitz.neuramp.CLOSE"
    }

    private lateinit var session: MediaSession
    private var art: Bitmap? = null
    private var artFor: Uri? = null
    private var fg = false

    // Fone desconectado = pausa (ninguém merece o metal tocando no alto-falante do ônibus)
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { Player.pause() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Player.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CH, "Reprodução", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        nm.createNotificationChannel(ch)
        session = MediaSession(this, "NeurAmp")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { Player.start() }
            override fun onPause() { Player.pause() }
            override fun onSkipToNext() { Player.next() }
            override fun onSkipToPrevious() { Player.prev() }
            override fun onSeekTo(pos: Long) { Player.seek(pos.toInt()) }
            override fun onStop() { Player.pause() }
        })
        session.isActive = true
        Player.addListener(this)
        val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(noisy, f)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        update()
        return START_NOT_STICKY
    }

    override fun onPlayerChanged(trackChanged: Boolean) { update() }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Player.playing) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun update() {
        val t = Player.current
        if (t == null) {
            if (fg) { stopForeground(STOP_FOREGROUND_REMOVE); fg = false }
            return
        }
        if (artFor != t.uri) {
            artFor = t.uri
            art = null
            Art.load(this, t.uri, 256) { b ->
                if (artFor == t.uri && b != null) { art = b; update() }
            }
        }
        val meta = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, Player.duration().toLong())
        art?.let { meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        session.setMetadata(meta.build())
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
                )
                .setState(
                    if (Player.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    Player.position().toLong(),
                    if (Player.playing) 1f else 0f
                )
                .build()
        )
        val n = build(t)
        if (Player.playing) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            fg = true
        } else {
            if (fg) { stopForeground(STOP_FOREGROUND_DETACH); fg = false }
            getSystemService(NotificationManager::class.java).notify(ID, n)
        }
    }

    private fun pi(action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            this, code,
            Intent(this, ActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun act(icon: Int, title: String, action: String, code: Int): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(this, icon), title, pi(action, code)).build()

    private fun build(t: Track): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(t.title)
            .setContentText(t.artist)
            .setSubText(if (Prefs.win98) "NeurAmp 98" else "NEURAMP")
            .setContentIntent(open)
            .setDeleteIntent(pi(ACT_CLOSE, 4))
            .setOngoing(Player.playing)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(act(R.drawable.ic_prev, "Anterior", ACT_PREV, 1))
            .addAction(
                if (Player.playing) act(R.drawable.ic_pause, "Pausar", ACT_TOGGLE, 2)
                else act(R.drawable.ic_play, "Tocar", ACT_TOGGLE, 2)
            )
            .addAction(act(R.drawable.ic_next, "Próxima", ACT_NEXT, 3))
            .addAction(act(R.drawable.ic_close, "Fechar", ACT_CLOSE, 4))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
        art?.let { b.setLargeIcon(it) }
        return b.build()
    }

    override fun onDestroy() {
        Player.removeListener(this)
        try { unregisterReceiver(noisy) } catch (e: Exception) {}
        session.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(ID)
        super.onDestroy()
    }
}

/** Botões da notificação. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Player.init(c)
        when (i.action) {
            PlaybackService.ACT_TOGGLE -> Player.toggle()
            PlaybackService.ACT_NEXT -> Player.next()
            PlaybackService.ACT_PREV -> Player.prev()
            PlaybackService.ACT_CLOSE -> {
                Player.pause()
                c.stopService(Intent(c, PlaybackService::class.java))
            }
        }
    }
}
