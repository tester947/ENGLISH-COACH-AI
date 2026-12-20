package com.englishcoach.ai.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.*
import java.io.File
import java.io.RandomAccessFile

/**
 * Records 16 kHz mono 16-bit PCM WAV – the format whisper.cpp expects – so the PC
 * does not need to convert audio. Turns are capped (blueprint: audio-duration limits).
 */
class WavRecorder {
    private var job: Job? = null
    @Volatile private var recording = false
    var elapsedMs: Long = 0; private set
    var level: Float = 0f; private set

    val isRecording get() = recording

    @SuppressLint("MissingPermission") // caller checks RECORD_AUDIO
    fun start(out: File, scope: CoroutineScope, maxMs: Long = MAX_MS, onAutoStop: () -> Unit = {}) {
        if (recording) return
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufSize = maxOf(minBuf, RATE / 5 * 2)
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize)
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); throw IllegalStateException("Microphone unavailable") }
        recording = true
        elapsedMs = 0
        job = scope.launch(Dispatchers.IO) {
            val raf = RandomAccessFile(out, "rw")
            raf.setLength(0)
            raf.write(ByteArray(44)) // header placeholder
            val buf = ShortArray(bufSize / 2)
            val bytes = ByteArray(buf.size * 2)
            var total = 0L
            rec.startRecording()
            try {
                while (recording && isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    var peak = 0
                    for (i in 0 until n) {
                        val s = buf[i].toInt()
                        bytes[i * 2] = (s and 0xff).toByte()
                        bytes[i * 2 + 1] = (s shr 8 and 0xff).toByte()
                        if (kotlin.math.abs(s) > peak) peak = kotlin.math.abs(s)
                    }
                    level = peak / 32768f
                    raf.write(bytes, 0, n * 2)
                    total += n * 2
                    elapsedMs = total * 1000 / (RATE * 2)
                    if (elapsedMs >= maxMs) { recording = false; withContext(Dispatchers.Main) { onAutoStop() } }
                }
            } finally {
                rec.stop(); rec.release()
                writeHeader(raf, total)
                raf.close()
            }
        }
    }

    /** Stops and waits until the file is fully written. */
    suspend fun stop() {
        recording = false
        job?.join()
        job = null
        level = 0f
    }

    /** Non-suspending stop for teardown paths. */
    fun cancel() { recording = false }

    private fun writeHeader(raf: RandomAccessFile, dataLen: Long) {
        val byteRate = RATE * 2
        raf.seek(0)
        raf.writeBytes("RIFF"); raf.writeIntLE((36 + dataLen).toInt()); raf.writeBytes("WAVE")
        raf.writeBytes("fmt "); raf.writeIntLE(16); raf.writeShortLE(1); raf.writeShortLE(1)
        raf.writeIntLE(RATE); raf.writeIntLE(byteRate); raf.writeShortLE(2); raf.writeShortLE(16)
        raf.writeBytes("data"); raf.writeIntLE(dataLen.toInt())
    }

    private fun RandomAccessFile.writeIntLE(v: Int) {
        write(byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte(), (v shr 16 and 0xff).toByte(), (v shr 24 and 0xff).toByte()))
    }
    private fun RandomAccessFile.writeShortLE(v: Int) { write(byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte())) }

    companion object {
        const val RATE = 16_000
        const val MAX_MS = 30_000L
    }
}
