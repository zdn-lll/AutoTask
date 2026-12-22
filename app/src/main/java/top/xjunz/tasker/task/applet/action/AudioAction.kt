/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import kotlin.coroutines.resume

/**
 * Plays, stops and adjusts the volume of audio owned by this app.
 *
 * The bridge is deliberately a process-wide singleton: an audio started by one task must remain
 * reachable from another task's "stop all audios" action even after the first task finished.
 */
object AudioBridge {

    /** Audio streams in the same order as `R.array.audio_stream_types`. */
    val STREAM_TYPES = intArrayOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM
    )

    const val ADJUST_MAX_VOLUME = -2

    /** Directions in the same order as `R.array.audio_adjust_directions`. */
    val ADJUST_DIRECTIONS = intArrayOf(
        AudioManager.ADJUST_RAISE,
        AudioManager.ADJUST_LOWER,
        ADJUST_MAX_VOLUME,
        AudioManager.ADJUST_MUTE,
        AudioManager.ADJUST_UNMUTE
    )

    private val lock = Any()

    private var soundPool: SoundPool? = null

    private val sampleIds = mutableMapOf<String, Int>()

    private val sampleLoads = mutableMapOf<Int, CompletableDeferred<Boolean>>()

    private val assetDescriptors = mutableListOf<android.content.res.AssetFileDescriptor>()

    private val activePlayers = mutableSetOf<MediaPlayer>()

    private val stopCallbacks = mutableMapOf<MediaPlayer, () -> Unit>()

    private var currentRingtone: Ringtone? = null

    private fun audioManager(): AudioManager? {
        return ContextBridge.getContext().getSystemService(AudioManager::class.java)
    }

    /** Adjusts [stream] by a direction from [ADJUST_DIRECTIONS]. */
    fun adjustVolume(stream: Int, direction: Int): Boolean {
        return runCatching {
            val manager = audioManager() ?: return false
            when (direction) {
                ADJUST_MAX_VOLUME -> manager.setStreamVolume(
                    stream, manager.getStreamMaxVolume(stream), AudioManager.FLAG_SHOW_UI
                )

                AudioManager.ADJUST_RAISE,
                AudioManager.ADJUST_LOWER,
                AudioManager.ADJUST_MUTE,
                AudioManager.ADJUST_UNMUTE -> manager.adjustStreamVolume(
                    stream, direction, AudioManager.FLAG_SHOW_UI
                )

                else -> return false
            }
            true
        }.getOrDefault(false)
    }

    /** Sets [stream] to [percent] (0..100) of its maximum volume. */
    fun setVolumePercent(stream: Int, percent: Int): Boolean {
        return runCatching {
            val manager = audioManager() ?: return false
            val max = manager.getStreamMaxVolume(stream)
            val index = (percent.coerceIn(0, 100) / 100f * max).toInt()
            manager.setStreamVolume(stream, index, AudioManager.FLAG_SHOW_UI)
            true
        }.getOrDefault(false)
    }

    /** Shows the system volume panel by issuing a no-op volume adjustment with FLAG_SHOW_UI. */
    fun showVolumePanel(): Boolean {
        return runCatching {
            val manager = audioManager() ?: return false
            manager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI
            )
            true
        }.getOrDefault(false)
    }

    private fun ensureSoundPool(): SoundPool {
        val existing = soundPool
        if (existing != null) return existing
        val pool = SoundPool.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setMaxStreams(3)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            val deferred = synchronized(lock) { sampleLoads.remove(sampleId) }
            deferred?.complete(status == 0)
        }
        soundPool = pool
        return pool
    }

    private fun loadSample(pool: SoundPool, path: String): Int {
        val context = ContextBridge.getContext()
        if (path.startsWith("/android_asset/")) {
            val fd = context.assets.openFd(path.removePrefix("/android_asset/"))
            synchronized(lock) { assetDescriptors.add(fd) }
            return pool.load(fd, 1)
        }
        return pool.load(path, 1)
    }

    /**
     * Loads (if needed) and plays a short sound effect. The call returns once the sample has been
     * handed to SoundPool; playback itself is asynchronous, matching the short-audio action.
     */
    suspend fun playShortAudio(path: String): Boolean {
        val pool: SoundPool
        val sampleId: Int
        var pending: CompletableDeferred<Boolean>? = null
        synchronized(lock) {
            pool = ensureSoundPool()
            val cached = sampleIds[path]
            if (cached != null) {
                sampleId = cached
                pending = sampleLoads[sampleId]
            } else {
                val loaded = runCatching { loadSample(pool, path) }.getOrDefault(0)
                if (loaded <= 0) return false
                sampleId = loaded
                sampleIds[path] = sampleId
                pending = CompletableDeferred<Boolean>().also { sampleLoads[sampleId] = it }
            }
        }
        val deferred = pending
        if (deferred != null) {
            val loaded = withTimeoutOrNull(5_000) { deferred.await() } ?: return false
            if (!loaded) return false
        }
        return withContext(Dispatchers.Main) {
            runCatching {
                pool.play(sampleId, 1f, 1f, 1, 0, 1f) != 0
            }.getOrDefault(false)
        }
    }

    private fun setMediaDataSource(player: MediaPlayer, context: Context, path: String) {
        when {
            path.startsWith("/android_asset/") -> {
                context.assets.openFd(path.removePrefix("/android_asset/")).use { fd ->
                    player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
            }

            path.startsWith("content://") -> player.setDataSource(context, Uri.parse(path))

            else -> player.setDataSource(path)
        }
    }

    private fun releasePlayer(player: MediaPlayer) {
        synchronized(lock) {
            activePlayers.remove(player)
            stopCallbacks.remove(player)
        }
        runCatching { player.release() }
    }

    /**
     * Plays a file with MediaPlayer.
     *
     * @param waitForCompletion when true, suspends until playback ends or fails. When false, the
     * player keeps running in the background until it ends or [stopAll] is called.
     */
    suspend fun playMedia(path: String, waitForCompletion: Boolean): Boolean {
        val context = ContextBridge.getContext()
        val player = MediaPlayer()
        try {
            withContext(Dispatchers.IO) {
                setMediaDataSource(player, context, path)
                player.prepare()
            }
        } catch (th: Throwable) {
            runCatching { player.release() }
            return false
        }
        if (!waitForCompletion) {
            synchronized(lock) { activePlayers.add(player) }
            player.setOnCompletionListener { releasePlayer(it) }
            player.setOnErrorListener { mp, _, _ ->
                releasePlayer(mp)
                true
            }
            return runCatching { player.start() }.isSuccess
        }
        return awaitMediaCompletion(player)
    }

    private suspend fun awaitMediaCompletion(player: MediaPlayer): Boolean {
        return suspendCancellableCoroutine { cont ->
            var finished = false

            fun complete(succeeded: Boolean) {
                val first = synchronized(lock) {
                    if (finished) {
                        false
                    } else {
                        finished = true
                        true
                    }
                }
                if (!first) return
                synchronized(lock) {
                    activePlayers.remove(player)
                    stopCallbacks.remove(player)
                }
                runCatching { player.release() }
                if (cont.isActive) cont.resume(succeeded)
            }

            synchronized(lock) {
                activePlayers.add(player)
                stopCallbacks[player] = { complete(false) }
            }
            cont.invokeOnCancellation { complete(false) }
            player.setOnCompletionListener { complete(true) }
            player.setOnErrorListener { _, _, _ ->
                complete(false)
                true
            }
            runCatching { player.start() }.onFailure { complete(false) }
        }
    }

    /** Plays a system ringtone Uri. A previously started ringtone is stopped first. */
    fun playRingtone(uri: String): Boolean {
        return runCatching {
            val context = ContextBridge.getContext()
            val ringtone = RingtoneManager.getRingtone(context, Uri.parse(uri)) ?: return false
            val previous = synchronized(lock) {
                currentRingtone.also { currentRingtone = ringtone }
            }
            runCatching { previous?.stop() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { ringtone.isLooping = false }
            }
            ringtone.play()
            true
        }.getOrDefault(false)
    }

    /** Stops every audio started through this bridge and releases its resources. */
    fun stopAll() {
        val pool: SoundPool?
        val pending: List<CompletableDeferred<Boolean>>
        val descriptors: List<android.content.res.AssetFileDescriptor>
        synchronized(lock) {
            pool = soundPool
            soundPool = null
            sampleIds.clear()
            pending = sampleLoads.values.toList()
            sampleLoads.clear()
            descriptors = assetDescriptors.toList()
            assetDescriptors.clear()
        }
        pending.forEach { it.complete(false) }
        descriptors.forEach { runCatching { it.close() } }
        runCatching { pool?.release() }

        val callbacks: List<() -> Unit>
        val players: List<MediaPlayer>
        val ringtone: Ringtone?
        synchronized(lock) {
            callbacks = stopCallbacks.values.toList()
            players = activePlayers.toList()
            stopCallbacks.clear()
            ringtone = currentRingtone
            currentRingtone = null
        }
        callbacks.forEach { runCatching { it() } }
        players.forEach { player ->
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        synchronized(lock) { activePlayers.clear() }
        runCatching { ringtone?.stop() }
    }
}

/** Adjusts a stream volume by one of the five supported directions. */
class AdjustStreamVolumeAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val stream = values[0] as? Int
        val direction = values[1] as? Int
        if (stream == null || direction == null) return AppletResult.EMPTY_FAILURE
        return AppletResult.emptyResult(AudioBridge.adjustVolume(stream, direction))
    }
}

/** Sets a stream volume to a percentage of its maximum. */
class SetStreamVolumePercentAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val stream = values[0] as? Int
        val percent = values[1] as? Int
        if (stream == null || percent == null) return AppletResult.EMPTY_FAILURE
        return AppletResult.emptyResult(AudioBridge.setVolumePercent(stream, percent))
    }
}

/** Shows the system volume adjustment panel. */
class ShowVolumeAdjustUiAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        return AppletResult.emptyResult(AudioBridge.showVolumePanel())
    }
}

/** Plays a short sound effect through SoundPool. */
class PlayShortAudioAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val path = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        return AppletResult.emptyResult(AudioBridge.playShortAudio(path))
    }
}

/** Plays a long audio file through MediaPlayer, optionally waiting for it to finish. */
class PlayLongAudioAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val path = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val waitForCompletion = values[1] as? Boolean ?: true
        return AppletResult.emptyResult(AudioBridge.playMedia(path, waitForCompletion))
    }
}

/** Plays a ringtone selected through the system ringtone picker. */
class PlayRingtoneAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val uri = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        return AppletResult.emptyResult(AudioBridge.playRingtone(uri))
    }
}

/** Stops every audio played by this app. */
class StopAllAudiosAction : Applet() {
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        AudioBridge.stopAll()
        return AppletResult.EMPTY_SUCCESS
    }
}
