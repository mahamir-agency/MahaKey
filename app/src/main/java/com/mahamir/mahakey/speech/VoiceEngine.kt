package com.mahamir.mahakey.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.mahamir.mahakey.settings.Prefs
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Offline voice typing engine: AudioRecord (16 kHz mono PCM) -> TinyASR session.
 *
 * Language contract: every turn receives one explicit language code (the active
 * keyboard language, from LanguageManager). The model is chosen for that language
 * and the native session is asked for that language; the engine then verifies
 * the session language reported by TinyASR.
 *
 * Turns run on a single worker thread, so a new turn can never run at the same
 * time as an old one. Recording starts only from start() (user tap).
 */
class VoiceEngine(
    private val context: Context,
    private val prefs: Prefs,
    private val models: ModelManager,
    private val listener: Listener
) {
    interface Listener {
        fun onVoiceState(state: VoiceState)
        fun onVoicePartial(text: String)
        fun onVoiceCommit(text: String)
        fun onVoiceReplace(text: String)
        fun onVoiceError(message: String)
        fun onVoiceEnd(cancelled: Boolean)
    }

    enum class VoiceState(val tag: String) {
        IDLE("idle"), LISTENING("listening"), PROCESSING("processing"), SUCCESS("success"), ERROR("error")
    }

    private class Turn(val lang: String, val gen: Int) {
        @Volatile var stopRequested = false
        @Volatile var cancelRequested = false
    }

    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mahakey-voice").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY + 1
        }
    }
    private val queued = AtomicInteger(0)
    private val generation = AtomicInteger(0)
    @Volatile private var current: Turn? = null
    @Volatile private var state: VoiceState = VoiceState.IDLE
    private var silenceEnd = false // worker thread only; turns are serialized

    val isActive: Boolean get() = queued.get() > 0

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Starts a new utterance in [lang]; any previous turn is cancelled first. */
    fun start(lang: String) {
        // Cancel the previous turn and queue the new one behind it on the single
        // worker thread: two audio sessions never overlap.
        current?.let {
            it.cancelRequested = true
            it.stopRequested = true
        }
        val gen = generation.incrementAndGet()
        val turn = Turn(lang, gen)
        current = turn
        queued.incrementAndGet()
        state = VoiceState.PROCESSING
        main.post { if (isCurrent(turn)) listener.onVoiceState(VoiceState.PROCESSING) }
        executor.execute {
            try {
                runTurn(turn)
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                postError(turn, msg)
                postState(turn, VoiceState.ERROR)
                main.postDelayed({ if (isCurrent(turn)) postState(turn, VoiceState.IDLE) }, 800)
            } finally {
                queued.decrementAndGet()
                if (current === turn) current = null
            }
        }
    }

    /** Stops recording and runs the final recognition pass. */
    fun stop() {
        current?.stopRequested = true
    }

    /** Stops and discards the current session. */
    fun cancel() {
        current?.let {
            it.cancelRequested = true
            it.stopRequested = true
        }
    }

    private fun isCurrent(turn: Turn): Boolean = generation.get() == turn.gen

    private fun postState(turn: Turn, s: VoiceState) {
        if (!isCurrent(turn)) return
        state = s
        main.post { if (isCurrent(turn)) listener.onVoiceState(s) }
    }

    private fun postError(turn: Turn, msg: String) {
        if (!isCurrent(turn)) return
        main.post { if (isCurrent(turn)) listener.onVoiceError(msg) }
    }

    private fun postEnd(turn: Turn, cancelled: Boolean) {
        if (!isCurrent(turn)) return
        main.post { if (isCurrent(turn)) listener.onVoiceEnd(cancelled) }
    }

    @SuppressLint("MissingPermission")
    private fun runTurn(turn: Turn) {
        var modelsHandle = 0L
        var session = 0L
        var record: AudioRecord? = null
        var committedAny = false
        silenceEnd = false
        val lang = turn.lang
        try {
            if (!hasPermission()) {
                postError(turn, "microphone permission not granted")
                postState(turn, VoiceState.ERROR)
                postState(turn, VoiceState.IDLE)
                return
            }
            val asr: File = models.resolveAsr(lang, prefs.voiceModel)
                ?: run {
                    postError(turn, "voice model for language '$lang' is not installed")
                    postState(turn, VoiceState.ERROR)
                    postState(turn, VoiceState.IDLE)
                    return
                }
            val vad: File = models.vadPath()
                ?: run {
                    postError(turn, "VAD model not installed")
                    postState(turn, VoiceState.ERROR)
                    postState(turn, VoiceState.IDLE)
                    return
                }
            val para: File? = models.paraPath()

            synchronized(MODEL_LOCK) {
                modelsHandle = TinyAsrNative.nativeLoad(asr.absolutePath, vad.absolutePath, THREADS)
                if (modelsHandle == 0L) {
                    val msg = TinyAsrNative.lastErrorString()
                    postError(turn, "model load failed: $msg")
                    postState(turn, VoiceState.ERROR)
                    postState(turn, VoiceState.IDLE)
                    return
                }
                if (para != null && para.exists()) {
                    // Paragraph formatting (optional). Failure here is not fatal.
                    TinyAsrNative.nativeSetPara(modelsHandle, para.absolutePath)
                }
            }
            session = TinyAsrNative.nativeSessionNew(modelsHandle, lang, BEAM, 0)
            if (session == 0L) {
                val msg = TinyAsrNative.lastErrorString()
                postError(turn, "session failed: $msg")
                postState(turn, VoiceState.ERROR)
                release(null, session, modelsHandle)
                postState(turn, VoiceState.IDLE)
                return
            }
            // Verify that the native session really uses the requested language.
            val actualLang = TinyAsrNative.sessionLang(session)
            Log.i(TAG, "voice session lang: requested=$lang actual=$actualLang model=${asr.name}")
            if (actualLang != null && !actualLang.equals(lang, ignoreCase = true)) {
                postError(turn, "language mismatch: requested $lang, session $actualLang")
                postState(turn, VoiceState.ERROR)
                release(null, session, modelsHandle)
                postState(turn, VoiceState.IDLE)
                return
            }
            if (turn.cancelRequested) {
                release(null, session, modelsHandle)
                postState(turn, VoiceState.IDLE)
                return
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val bufBytes = maxOf(minBuf, FRAME_SAMPLES * 2 * 4)
            record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufBytes
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                postError(turn, "audio recorder unavailable")
                postState(turn, VoiceState.ERROR)
                release(record, session, modelsHandle)
                postState(turn, VoiceState.IDLE)
                return
            }
            postState(turn, VoiceState.LISTENING)
            record.startRecording()

            val pcm = FloatArray(FRAME_SAMPLES)
            val shortBuf = ShortArray(FRAME_SAMPLES)
            val startedAt = SystemClock.elapsedRealtime()
            var speechSeen = false
            var leadingSilenceMs = 0L

            while (!turn.stopRequested) {
                if (turn.cancelRequested) break
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                if (elapsed > MAX_UTTERANCE_MS) break
                var read = 0
                while (read < FRAME_SAMPLES && !turn.stopRequested) {
                    val n = record.read(shortBuf, read, FRAME_SAMPLES - read)
                    if (n <= 0) break
                    read += n
                }
                if (read <= 0) {
                    if (turn.stopRequested) break
                    Thread.sleep(10)
                    continue
                }
                var sumSq = 0.0
                for (i in 0 until read) {
                    val v = shortBuf[i] / 32768.0f
                    pcm[i] = v
                    sumSq += v * v
                }
                val rms = kotlin.math.sqrt(sumSq / read).toFloat()
                val frameMs = read * 1000L / SAMPLE_RATE
                if (!speechSeen) {
                    if (rms < 0.004f) {
                        leadingSilenceMs += frameMs
                        if (leadingSilenceMs > LEADING_SILENCE_LIMIT_MS) {
                            postError(turn, "no speech detected")
                            break
                        }
                        continue // skip leading silence frames
                    }
                    speechSeen = true
                }
                val json = TinyAsrNative.sessionPush(session, pcm, 0, read)
                if (json != null) {
                    if (handleEvents(json, turn)) committedAny = true
                }
                if (silenceEnd) break // end-of-turn detected by TinyASR
            }

            record.stop()

            if (turn.cancelRequested) {
                release(record, session, modelsHandle)
                record = null; session = 0; modelsHandle = 0
                postEnd(turn, true)
                postState(turn, VoiceState.IDLE)
                return
            }

            postState(turn, VoiceState.PROCESSING)
            val finalJson = TinyAsrNative.sessionFinish(session)
            if (finalJson != null) {
                if (handleEvents(finalJson, turn)) committedAny = true
            }
            release(record, session, modelsHandle)
            record = null; session = 0; modelsHandle = 0

            if (turn.cancelRequested) {
                postEnd(turn, true)
                postState(turn, VoiceState.IDLE)
                return
            }
            if (committedAny) {
                postState(turn, VoiceState.SUCCESS)
                postEnd(turn, false)
                main.postDelayed({ if (isCurrent(turn) && state == VoiceState.SUCCESS) postState(turn, VoiceState.IDLE) }, 600)
            } else {
                postEnd(turn, false)
                postState(turn, VoiceState.IDLE)
            }
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            postError(turn, msg)
            release(record, session, modelsHandle)
            postState(turn, VoiceState.ERROR)
            main.postDelayed({ if (isCurrent(turn)) postState(turn, VoiceState.IDLE) }, 800)
        }
    }

    private fun release(record: AudioRecord?, session: Long, modelsHandle: Long) {
        try { record?.stop() } catch (_: Throwable) {}
        try { record?.release() } catch (_: Throwable) {}
        if (session != 0L) try { TinyAsrNative.nativeSessionFree(session) } catch (_: Throwable) {}
        synchronized(MODEL_LOCK) {
            if (modelsHandle != 0L) try { TinyAsrNative.nativeFree(modelsHandle) } catch (_: Throwable) {}
        }
    }

    /**
     * Parses TinyASR event JSON. Returns true if any committed words were reported.
     * Event types: commit, partial, replace, eou.
     */
    private fun handleEvents(json: String, turn: Turn): Boolean {
        var committed = false
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val ev = arr.getJSONObject(i)
                when (ev.optString("type")) {
                    "commit" -> {
                        val text = wordsToText(ev.optJSONArray("words"))
                        if (text.isNotEmpty()) {
                            committed = true
                            if (isCurrent(turn)) main.post { if (isCurrent(turn)) listener.onVoiceCommit(text) }
                        }
                    }
                    "replace" -> {
                        val text = wordsToText(ev.optJSONArray("words"))
                        committed = true
                        if (isCurrent(turn)) main.post { if (isCurrent(turn)) listener.onVoiceReplace(text) }
                    }
                    "partial" -> {
                        val open = wordsToText(ev.optJSONArray("open"))
                        val tail = wordsToText(ev.optJSONArray("tail"))
                        val text = listOf(open, tail).filter { it.isNotEmpty() }.joinToString(" ")
                        if (isCurrent(turn)) main.post { if (isCurrent(turn)) listener.onVoicePartial(text) }
                    }
                    "eou" -> {
                        val p = ev.optDouble("p", 0.0)
                        if (p > 0.5) silenceEnd = true
                    }
                }
            }
        } catch (e: Exception) {
            // Malformed event JSON: ignore this chunk, keep audio flowing.
        }
        return committed
    }

    private fun wordsToText(words: JSONArray?): String {
        if (words == null) return ""
        val sb = StringBuilder()
        for (i in 0 until words.length()) {
            val w = words.optJSONObject(i) ?: continue
            val t = w.optString("text")
            if (t.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(t)
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "MahakeyVoice"
        private val MODEL_LOCK = Any()
        const val SAMPLE_RATE = 16000
        const val FRAME_SAMPLES = 1024          // 64 ms at 16 kHz
        const val THREADS = 2
        const val BEAM = 4
        const val MAX_UTTERANCE_MS = 120_000L
        const val LEADING_SILENCE_LIMIT_MS = 8_000L
    }
}
