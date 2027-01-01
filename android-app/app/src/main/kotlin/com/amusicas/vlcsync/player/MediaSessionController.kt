package com.amusicas.vlcsync.player

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.amusicas.vlcsync.MainActivity
import com.amusicas.vlcsync.data.TrackArtworkCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * Integrates A58 Player with Android's system MediaSession:
 * - Bluetooth / wired headset buttons (play/pause, next, previous)
 * - Lock screen & Quick Settings native media player widget with seek bar & cover art
 * - Audio focus & auto-pause when headphones disconnect (ACTION_AUDIO_BECOMING_NOISY)
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaSessionController(
    context: Context,
    private val router: PlaybackRouter,
    private val localEngine: LibVlcAudioEngine
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val mediaSession: MediaSessionCompat
    private val audioFocusRequest: AudioFocusRequest

    private var lastNotifKey: String? = null
    private var lastArtworkPath: String? = null
    private var lastArtworkBitmap: Bitmap? = null
    private var lastPlaybackStateKey: String? = null
    private var lastStateUpdateMs: Long = 0L

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PREV -> router.prev()
                ACTION_PLAY_PAUSE -> router.togglePlayPause()
                ACTION_NEXT -> router.next()
                ACTION_STOP -> {
                    if (router.outputTarget.value == OutputTarget.PHONE) {
                        localEngine.stop()
                    } else if (router.pcState.value.isPlaying) {
                        router.togglePlayPause()
                    }
                    dismissNotification()
                }
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    if (router.outputTarget.value == OutputTarget.PHONE && localEngine.state.value.isPlaying) {
                        localEngine.pause()
                    }
                }
            }
        }
    }

    init {
        createNotificationChannel()

        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                when (focusChange) {
                    AudioManager.AUDIOFOCUS_LOSS,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        if (router.outputTarget.value == OutputTarget.PHONE && localEngine.state.value.isPlaying) {
                            localEngine.pause()
                        }
                    }
                }
            }
            .build()

        mediaSession = MediaSessionCompat(appContext, "A58PlayerSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    val state = currentActiveState()
                    if (!state.isPlaying) {
                        router.togglePlayPause()
                    }
                }

                override fun onPause() {
                    val state = currentActiveState()
                    if (state.isPlaying) {
                        router.togglePlayPause()
                    }
                }

                override fun onSkipToNext() {
                    router.next()
                }

                override fun onSkipToPrevious() {
                    router.prev()
                }

                override fun onSeekTo(pos: Long) {
                    router.seekTo(pos)
                }

                override fun onStop() {
                    if (router.outputTarget.value == OutputTarget.PHONE) {
                        localEngine.stop()
                    } else if (router.pcState.value.isPlaying) {
                        router.togglePlayPause()
                    }
                    dismissNotification()
                }
            })
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_PREV)
            addAction(ACTION_PLAY_PAUSE)
            addAction(ACTION_NEXT)
            addAction(ACTION_STOP)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        ContextCompat.registerReceiver(
            appContext,
            actionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        observePlayback()
    }

    private fun currentActiveState(): UnifiedPlaybackState {
        return if (router.outputTarget.value == OutputTarget.PC) {
            router.pcState.value
        } else {
            router.localState.value
        }
    }

    private fun observePlayback() {
        scope.launch {
            router.outputTarget
                .flatMapLatest { target ->
                    if (target == OutputTarget.PC) router.pcState else router.localState
                }
                .collect { state ->
                    handleStateUpdate(state)
                }
        }
    }

    private fun handleStateUpdate(state: UnifiedPlaybackState) {
        val track = state.currentTrack
        if (track == null) {
            if (mediaSession.isActive) {
                mediaSession.isActive = false
            }
            audioManager.abandonAudioFocusRequest(audioFocusRequest)
            dismissNotification()
            return
        }

        if (!mediaSession.isActive) {
            mediaSession.isActive = true
        }

        if (state.isPlaying && state.outputTarget == OutputTarget.PHONE) {
            audioManager.requestAudioFocus(audioFocusRequest)
        }

        // Update PlaybackStateCompat (throttled for routine time ticks so we don't spam Binder)
        val now = System.currentTimeMillis()
        val stateKey = "${track.relPath}|${state.isPlaying}|${state.outputTarget}"
        if (stateKey != lastPlaybackStateKey || now - lastStateUpdateMs >= 1000L) {
            lastPlaybackStateKey = stateKey
            lastStateUpdateMs = now
            val pbState = if (state.isPlaying) {
                PlaybackStateCompat.STATE_PLAYING
            } else {
                PlaybackStateCompat.STATE_PAUSED
            }
            val actions = PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_STOP

            mediaSession.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(actions)
                    .setState(pbState, state.positionMs.coerceAtLeast(0L), if (state.isPlaying) 1.0f else 0.0f)
                    .build()
            )
        }

        // Load artwork asynchronously whenever track path changes
        val cachedArt = TrackArtworkCache.getCached(track.localPath)
        if (track.localPath != lastArtworkPath) {
            lastArtworkPath = track.localPath
            lastArtworkBitmap = cachedArt
            if (cachedArt == null) {
                val targetPath = track.localPath
                scope.launch {
                    val loaded = TrackArtworkCache.load(targetPath)
                    if (loaded != null && lastArtworkPath == targetPath) {
                        lastArtworkBitmap = loaded
                        val latest = currentActiveState()
                        if (latest.currentTrack?.localPath == targetPath) {
                            updateMetadataAndNotification(latest, loaded, force = true)
                        }
                    }
                }
            }
        }

        updateMetadataAndNotification(state, lastArtworkBitmap, force = false)
    }

    private fun updateMetadataAndNotification(
        state: UnifiedPlaybackState,
        artwork: Bitmap?,
        force: Boolean
    ) {
        val track = state.currentTrack ?: return
        val duration = state.durationMs.coerceAtLeast(track.durationMs)
        val notifKey = "${track.relPath}|${state.isPlaying}|${state.outputTarget}|${artwork != null}|$duration"
        if (!force && notifKey == lastNotifKey) return
        lastNotifKey = notifKey

        val subtitle = if (state.outputTarget == OutputTarget.PC) {
            "${track.artist} • PC"
        } else {
            track.artist
        }

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, subtitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork)
        }
        mediaSession.setMetadata(metaBuilder.build())

        postMediaNotification(track.title, subtitle, state.isPlaying, artwork)
    }

    private fun postMediaNotification(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        artwork: Bitmap?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(appContext, 100, openIntent, piFlags)

        val prevPi = actionPendingIntent(ACTION_PREV, 101)
        val playPausePi = actionPendingIntent(ACTION_PLAY_PAUSE, 102)
        val nextPi = actionPendingIntent(ACTION_NEXT, 103)

        val playPauseIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseLabel = if (isPlaying) "Pausar" else "Reproduzir"

        val builder = NotificationCompat.Builder(appContext, MEDIA_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentPi)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setShowWhen(false)
            .addAction(android.R.drawable.ic_media_previous, "Anterior", prevPi)
            .addAction(playPauseIcon, playPauseLabel, playPausePi)
            .addAction(android.R.drawable.ic_media_next, "Próxima", nextPi)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        if (artwork != null) {
            builder.setLargeIcon(artwork)
        }

        try {
            NotificationManagerCompat.from(appContext).notify(MEDIA_NOTIF_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(appContext.packageName)
        return PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dismissNotification() {
        lastNotifKey = null
        NotificationManagerCompat.from(appContext).cancel(MEDIA_NOTIF_ID)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            MEDIA_CHANNEL_ID,
            "Controles de Mídia (A58 Player)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Player de mídia na barra de notificações, tela de bloqueio e fone de ouvido"
            setShowBadge(false)
        }
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    fun release() {
        try {
            appContext.unregisterReceiver(actionReceiver)
        } catch (_: Exception) {
        }
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
        dismissNotification()
        mediaSession.isActive = false
        mediaSession.release()
    }

    companion object {
        private const val MEDIA_CHANNEL_ID = "a58_media_playback_channel"
        private const val MEDIA_NOTIF_ID = 47825
        private const val ACTION_PREV = "com.amusicas.vlcsync.MEDIA_PREV"
        private const val ACTION_PLAY_PAUSE = "com.amusicas.vlcsync.MEDIA_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.amusicas.vlcsync.MEDIA_NEXT"
        private const val ACTION_STOP = "com.amusicas.vlcsync.MEDIA_STOP"
    }
}
