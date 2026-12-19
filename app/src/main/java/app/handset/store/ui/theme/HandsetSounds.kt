package app.handset.store.ui.theme

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

enum class HandsetSoundEvent {
    CLICK,
    DIAL_TICK,
    DOCK_SWITCH,
    PULL_REFRESH,
    SEARCH_ACTIVATE,
    SCREENSHOT_SCROLL,
    CAROUSEL_SCROLL,
    ROW_SCROLL,
    PLAN_ADD,
    DOWNLOAD_START,
    DOWNLOAD_END,
    UPDATE_AVAILABLE,
    APP_INSTALL,
    INSTALL_BLOCKED,
    RADAR_PING,
    APK_DELETE,
    APP_UNINSTALL,
    VOLUME_ADJUST,
    LOCK,
    PRINT,
    CHIME,
}

val LocalHandsetSounds = staticCompositionLocalOf<HandsetSounds?> { null }

/**
 * Synthesizes short mono WAV sound effects in memory (no bundled audio files) with volume
 * scaling, silent/DND checks, per-event cooldowns, and system click suppression.
 */
class HandsetSounds(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    private val loader = Executors.newSingleThreadExecutor { r ->
        Thread(r, "handset-sfx-loader").apply { isDaemon = true }
    }
    private val player = Executors.newSingleThreadExecutor { r ->
        Thread(r, "handset-sfx-player").apply { isDaemon = true; priority = Thread.MAX_PRIORITY }
    }

    private val lastAt = AtomicLongArray(HandsetSoundEvent.entries.size)
    private val soundIds = ConcurrentHashMap<HandsetSoundEvent, Int>()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()

    @Volatile var enabled: Boolean = true
    @Volatile var volume: Float = 0.72f
    @Volatile var respectSilent: Boolean = true
    @Volatile var scrollTicksEnabled: Boolean = true

    @Volatile private var soundPool: SoundPool? = null
    @Volatile private var clickSuppressUntil = 0L
    private var activeClickStream = 0

    init {
        if (!isRobolectric) {
            loader.execute {
                runCatching {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                    val pool = SoundPool.Builder()
                        .setMaxStreams(4)
                        .setAudioAttributes(attrs)
                        .build()
                    pool.setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) loaded += sampleId
                    }
                    soundPool = pool

                    val dir = File(appContext.cacheDir, "handset_sfx_v2").apply { mkdirs() }
                    val immediate = listOf(
                        HandsetSoundEvent.CLICK to "key_tap.wav",
                        HandsetSoundEvent.DIAL_TICK to "detent_tick.wav",
                        HandsetSoundEvent.DOCK_SWITCH to "dock_slide.wav",
                    )
                    immediate.forEach { (ev, file) ->
                        soundIds[ev] = loadSynth(pool, File(dir, file), synthFor(ev))
                    }

                    // Defer secondary chimes past the cold-start frame window
                    runCatching { Thread.sleep(900L) }
                    val secondary = listOf(
                        HandsetSoundEvent.PULL_REFRESH to "pull_snap.wav",
                        HandsetSoundEvent.SEARCH_ACTIVATE to "search_chirp.wav",
                        HandsetSoundEvent.SCREENSHOT_SCROLL to "shot_tick.wav",
                        HandsetSoundEvent.CAROUSEL_SCROLL to "carousel_tick.wav",
                        HandsetSoundEvent.ROW_SCROLL to "row_tick.wav",
                        HandsetSoundEvent.PLAN_ADD to "plan_latch.wav",
                        HandsetSoundEvent.DOWNLOAD_START to "dl_start.wav",
                        HandsetSoundEvent.DOWNLOAD_END to "dl_done.wav",
                        HandsetSoundEvent.UPDATE_AVAILABLE to "update_ping.wav",
                        HandsetSoundEvent.APP_INSTALL to "install_ok.wav",
                        HandsetSoundEvent.INSTALL_BLOCKED to "install_err.wav",
                        HandsetSoundEvent.RADAR_PING to "radar_ping.wav",
                        HandsetSoundEvent.APK_DELETE to "apk_purge.wav",
                        HandsetSoundEvent.APP_UNINSTALL to "uninstall_pop.wav",
                        HandsetSoundEvent.VOLUME_ADJUST to "vol_nudge.wav",
                        HandsetSoundEvent.LOCK to "lock_clack.wav",
                        HandsetSoundEvent.PRINT to "print_feed.wav",
                        HandsetSoundEvent.CHIME to "chime_up.wav",
                    )
                    secondary.forEach { (ev, file) ->
                        soundIds[ev] = loadSynth(pool, File(dir, file), synthFor(ev))
                    }
                }
            }
        }
    }

    private fun phoneIsQuiet(): Boolean {
        val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return ringer != AudioManager.RINGER_MODE_NORMAL ||
            (filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
    }

    fun play(event: HandsetSoundEvent, preview: Boolean = false) {
        if (isRobolectric) return
        if (!preview && !enabled) return
        val isScrollEvent = event == HandsetSoundEvent.DIAL_TICK ||
            event == HandsetSoundEvent.SCREENSHOT_SCROLL ||
            event == HandsetSoundEvent.CAROUSEL_SCROLL ||
            event == HandsetSoundEvent.ROW_SCROLL
        if (!preview && isScrollEvent && !scrollTicksEnabled) return
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        if (!preview && respectSilent && phoneIsQuiet()) return
        val sp = soundPool ?: return
        val sid = soundIds[event] ?: return
        if (sid !in loaded) return

        val now = SystemClock.elapsedRealtime()
        if (!preview && event == HandsetSoundEvent.CLICK && now < clickSuppressUntil) return
        val idx = event.ordinal
        val gap = when (event) {
            HandsetSoundEvent.CLICK -> 80L
            HandsetSoundEvent.DIAL_TICK -> 48L
            HandsetSoundEvent.VOLUME_ADJUST -> 60L
            HandsetSoundEvent.SCREENSHOT_SCROLL -> 125L
            HandsetSoundEvent.CAROUSEL_SCROLL -> 130L
            HandsetSoundEvent.ROW_SCROLL -> 105L
            HandsetSoundEvent.PRINT -> 42L
            else -> 140L
        }
        val prev = lastAt.get(idx)
        if (!preview && now - prev < gap) return
        if (!lastAt.compareAndSet(idx, prev, now)) return

        if (!preview && event !in setOf(
                HandsetSoundEvent.CLICK,
                HandsetSoundEvent.DIAL_TICK,
                HandsetSoundEvent.SCREENSHOT_SCROLL,
                HandsetSoundEvent.CAROUSEL_SCROLL,
                HandsetSoundEvent.ROW_SCROLL,
                HandsetSoundEvent.PRINT,
            )
        ) {
            clickSuppressUntil = now + 140L
        }

        val gainScale = when (event) {
            HandsetSoundEvent.DIAL_TICK, HandsetSoundEvent.ROW_SCROLL, HandsetSoundEvent.SCREENSHOT_SCROLL -> 0.42f
            HandsetSoundEvent.CAROUSEL_SCROLL, HandsetSoundEvent.PRINT -> 0.56f
            HandsetSoundEvent.CLICK -> 0.72f
            else -> 0.85f
        }
        val gain = (vol.toDouble().pow(1.4).toFloat() * gainScale).coerceIn(0f, 1f)

        player.execute {
            runCatching {
                if (event == HandsetSoundEvent.CLICK || event == HandsetSoundEvent.DIAL_TICK) {
                    if (activeClickStream != 0) sp.stop(activeClickStream)
                    activeClickStream = sp.play(sid, gain, gain, 1, 0, 1f)
                } else {
                    if (event != HandsetSoundEvent.VOLUME_ADJUST && activeClickStream != 0) {
                        sp.stop(activeClickStream)
                        activeClickStream = 0
                    }
                    sp.play(sid, gain, gain, 2, 0, 1f)
                }
            }
        }
    }

    // Legacy sound helpers kept for existing UI call sites
    fun tap() = play(HandsetSoundEvent.CLICK)
    fun scrollTick() = play(HandsetSoundEvent.DIAL_TICK)
    fun toggle() = play(HandsetSoundEvent.PLAN_ADD)
    fun lock() = play(HandsetSoundEvent.LOCK)
    fun print() = play(HandsetSoundEvent.PRINT)
    fun chime() = play(HandsetSoundEvent.CHIME)

    fun release() {
        runCatching { soundPool?.release() }
        soundPool = null
    }

    private fun loadSynth(pool: SoundPool, file: File, pcm: ShortArray): Int {
        if (!file.exists() || file.length() <= 44L) {
            file.writeBytes(wrapWav(pcm, SAMPLE_RATE))
        }
        return pool.load(file.absolutePath, 1)
    }

    companion object {
        private const val SAMPLE_RATE = 44100

        private fun envAttackDecay(i: Int, attackSamples: Int, decayTauSec: Double): Double {
            val attack = if (i < attackSamples) i.toDouble() / attackSamples.coerceAtLeast(1) else 1.0
            val t = i.toDouble() / SAMPLE_RATE
            return attack * exp(-t / decayTauSec)
        }

        private fun tone(t: Double, freq: Double) = sin(2.0 * PI * freq * t)

        private fun synthFor(event: HandsetSoundEvent): ShortArray = when (event) {
            HandsetSoundEvent.CLICK -> synthKeyTap()
            HandsetSoundEvent.DIAL_TICK -> synthDetentTick(920.0, 0.0055, 0.0014)
            HandsetSoundEvent.ROW_SCROLL -> synthDetentTick(760.0, 0.0055, 0.0013)
            HandsetSoundEvent.SCREENSHOT_SCROLL -> synthDetentTick(1040.0, 0.006, 0.0015)
            HandsetSoundEvent.CAROUSEL_SCROLL -> synthDetentTick(640.0, 0.009, 0.0022)
            HandsetSoundEvent.DOCK_SWITCH -> synthSlide(480.0, 820.0, 0.022)
            HandsetSoundEvent.PULL_REFRESH -> synthDual(780.0, 1320.0, 0.028, 0.012)
            HandsetSoundEvent.SEARCH_ACTIVATE -> synthSlide(660.0, 1180.0, 0.026)
            HandsetSoundEvent.PLAN_ADD -> synthDual(920.0, 1520.0, 0.026, 0.012)
            HandsetSoundEvent.DOWNLOAD_START -> synthDual(523.25, 783.99, 0.065, 0.024)
            HandsetSoundEvent.DOWNLOAD_END -> synthDual(659.25, 987.77, 0.095, 0.036)
            HandsetSoundEvent.UPDATE_AVAILABLE -> synthDual(740.0, 1108.73, 0.075, 0.030)
            HandsetSoundEvent.APP_INSTALL, HandsetSoundEvent.CHIME -> synthChime()
            HandsetSoundEvent.INSTALL_BLOCKED -> synthBlocked()
            HandsetSoundEvent.RADAR_PING -> synthDual(587.33, 1174.66, 0.070, 0.026)
            HandsetSoundEvent.APK_DELETE -> synthSlide(1040.0, 380.0, 0.032)
            HandsetSoundEvent.APP_UNINSTALL -> synthSlide(820.0, 290.0, 0.036)
            HandsetSoundEvent.VOLUME_ADJUST -> synthDetentTick(880.0, 0.010, 0.0024)
            HandsetSoundEvent.LOCK -> synthLock()
            HandsetSoundEvent.PRINT -> synthPrint()
        }

        private fun synthKeyTap(): ShortArray {
            // Short, crisp low-fatigue mechanical key switch: damped woody transient + sub-thump
            val n = (SAMPLE_RATE * 0.012).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val freq = 720.0 + 980.0 * exp(-t / 0.0020)
                val body = 0.72 * tone(t, freq) + 0.35 * tone(t, 260.0)
                val v = body * envAttackDecay(i, 20, 0.0024) * 0.70
                (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthDetentTick(baseFreq: Double, durSec: Double, tauSec: Double): ShortArray {
            val n = (SAMPLE_RATE * durSec).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val freq = baseFreq + 340.0 * exp(-t / (tauSec * 0.8))
                val v = tone(t, freq) * envAttackDecay(i, 16, tauSec) * 0.58
                (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthSlide(fStart: Double, fEnd: Double, durSec: Double): ShortArray {
            val n = (SAMPLE_RATE * durSec).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val p = i.toDouble() / n.coerceAtLeast(1)
                val freq = fStart + (fEnd - fStart) * p
                val v = tone(t, freq) * envAttackDecay(i, 22, durSec * 0.38) * 0.60
                (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthDual(f1: Double, f2: Double, durSec: Double, offsetSec: Double): ShortArray {
            val n = (SAMPLE_RATE * durSec).toInt()
            val split = (SAMPLE_RATE * offsetSec).toInt()
            return ShortArray(n) { i ->
                val t1 = i.toDouble() / SAMPLE_RATE
                val a = tone(t1, f1) * envAttackDecay(i, 24, durSec * 0.25) * 0.52
                val b = if (i >= split) {
                    val i2 = i - split
                    val t2 = i2.toDouble() / SAMPLE_RATE
                    tone(t2, f2) * envAttackDecay(i2, 24, durSec * 0.34) * 0.64
                } else 0.0
                ((a + b).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthLock(): ShortArray {
            val n = (SAMPLE_RATE * 0.032).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val thump = tone(t, 175.0 + 135.0 * exp(-t / 0.006)) * exp(-t / 0.009)
                val click = tone(t, 1850.0) * exp(-t / 0.0020)
                val v = (0.65 * thump + 0.50 * click) * if (i < 22) i / 22.0 else 1.0
                (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthBlocked(): ShortArray {
            val n = (SAMPLE_RATE * 0.090).toInt()
            val split = (SAMPLE_RATE * 0.038).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val first = (tone(t, 260.0) + 0.4 * tone(t, 390.0)) * envAttackDecay(i, 24, 0.015) * 0.52
                val second = if (i >= split) {
                    val i2 = i - split
                    val t2 = i2.toDouble() / SAMPLE_RATE
                    (tone(t2, 195.0) + 0.4 * tone(t2, 290.0)) * envAttackDecay(i2, 24, 0.022) * 0.60
                } else 0.0
                ((first + second).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthPrint(): ShortArray {
            val n = (SAMPLE_RATE * 0.014).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val freq = 1120.0 + 340.0 * exp(-t / 0.003)
                val v = tone(t, freq) * envAttackDecay(i, 18, 0.0032) * 0.58
                (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun synthChime(): ShortArray {
            val n = (SAMPLE_RATE * 0.145).toInt()
            val secondStart = (SAMPLE_RATE * 0.045).toInt()
            return ShortArray(n) { i ->
                val t1 = i.toDouble() / SAMPLE_RATE
                val note1 = tone(t1, 587.33) * envAttackDecay(i, 90, 0.030) * 0.52
                val note2 = if (i >= secondStart) {
                    val i2 = i - secondStart
                    val t2 = i2.toDouble() / SAMPLE_RATE
                    tone(t2, 880.0) * envAttackDecay(i2, 90, 0.040) * 0.62
                } else 0.0
                ((note1 + note2).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun wrapWav(samples: ShortArray, sampleRate: Int): ByteArray {
            val byteLen = samples.size * 2
            val out = ByteArrayOutputStream(44 + byteLen)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + byteLen)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRate)
            header.putInt(sampleRate * 2)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(byteLen)
            out.write(header.array())
            val data = ByteBuffer.allocate(byteLen).order(ByteOrder.LITTLE_ENDIAN)
            samples.forEach { data.putShort(it) }
            out.write(data.array())
            return out.toByteArray()
        }
    }
}

@Composable
fun ScrollTickEffect(listState: LazyListState, stepPx: Int = 180) {
    val sounds by rememberUpdatedState(LocalHandsetSounds.current)
    LaunchedEffect(listState) {
        var firstEvent = true
        snapshotFlow {
            if (!listState.isScrollInProgress) -1L
            else ((listState.firstVisibleItemIndex.toLong() shl 20) or (listState.firstVisibleItemScrollOffset / stepPx).toLong())
        }
            .distinctUntilChanged()
            .collect { bucket ->
                if (firstEvent) {
                    firstEvent = false
                    return@collect
                }
                if (bucket >= 0L) {
                    sounds?.play(HandsetSoundEvent.ROW_SCROLL)
                }
            }
    }
}

@Composable
fun ScrollTickEffect(gridState: LazyGridState, stepPx: Int = 180) {
    val sounds by rememberUpdatedState(LocalHandsetSounds.current)
    LaunchedEffect(gridState) {
        var firstEvent = true
        snapshotFlow {
            if (!gridState.isScrollInProgress) -1L
            else ((gridState.firstVisibleItemIndex.toLong() shl 20) or (gridState.firstVisibleItemScrollOffset / stepPx).toLong())
        }
            .distinctUntilChanged()
            .collect { bucket ->
                if (firstEvent) {
                    firstEvent = false
                    return@collect
                }
                if (bucket >= 0L) {
                    sounds?.play(HandsetSoundEvent.ROW_SCROLL)
                }
            }
    }
}

@Composable
fun ScrollTickEffect(scrollState: ScrollState, stepPx: Int = 180) {
    val sounds by rememberUpdatedState(LocalHandsetSounds.current)
    LaunchedEffect(scrollState) {
        var firstEvent = true
        snapshotFlow {
            if (!scrollState.isScrollInProgress) -1
            else scrollState.value / stepPx
        }
            .distinctUntilChanged()
            .collect { bucket ->
                if (firstEvent) {
                    firstEvent = false
                    return@collect
                }
                if (bucket >= 0) {
                    sounds?.play(HandsetSoundEvent.DIAL_TICK)
                }
            }
    }
}

@Composable
fun PagerScrollTickEffect(pagerState: PagerState, event: HandsetSoundEvent = HandsetSoundEvent.CAROUSEL_SCROLL) {
    val sounds by rememberUpdatedState(LocalHandsetSounds.current)
    LaunchedEffect(pagerState) {
        var firstEvent = true
        snapshotFlow {
            if (!pagerState.isScrollInProgress) -1 else pagerState.currentPage
        }
            .distinctUntilChanged()
            .collect { page ->
                if (firstEvent) {
                    firstEvent = false
                    return@collect
                }
                if (page >= 0) {
                    sounds?.play(event)
                }
            }
    }
}
