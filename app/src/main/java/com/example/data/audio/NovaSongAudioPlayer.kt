package com.example.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Real-time 16-bit PCM synthesizer and AudioTrack player for NOVA AI composed songs.
 * Synthesizes chords, lead melody, bass, and rhythmic percussion directly on device.
 */
class NovaSongAudioPlayer(
    val song: NovaSongSpec,
) {
    companion object {
        private const val TAG = "NovaSongAudioPlayer"
        const val SAMPLE_RATE = 22050

        fun pitchToFrequency(pitch: String): Double {
            val clean = pitch.trim().uppercase()
            if (clean.isEmpty()) return 440.0
            val notePart = clean.filter { it.isLetter() || it == '#' || it == 'B' }
            val octavePart = clean.filter { it.isDigit() }
            val octave = octavePart.toIntOrNull() ?: 4

            val baseSemitone = when {
                notePart.startsWith("C#") || notePart.startsWith("DB") -> 1
                notePart.startsWith("D#") || notePart.startsWith("EB") -> 3
                notePart.startsWith("F#") || notePart.startsWith("GB") -> 6
                notePart.startsWith("G#") || notePart.startsWith("AB") -> 8
                notePart.startsWith("A#") || notePart.startsWith("BB") -> 10
                notePart.startsWith("C") -> 0
                notePart.startsWith("D") -> 2
                notePart.startsWith("E") -> 4
                notePart.startsWith("F") -> 5
                notePart.startsWith("G") -> 7
                notePart.startsWith("A") -> 9
                notePart.startsWith("B") -> 11
                else -> 9
            }
            val midiNote = (octave + 1) * 12 + baseSemitone
            return 440.0 * 2.0.pow((midiNote - 69) / 12.0)
        }

        fun chordToFrequencies(chordName: String): List<Double> {
            val clean = chordName.trim()
            if (clean.isEmpty()) return listOf(pitchToFrequency("C3"), pitchToFrequency("E3"), pitchToFrequency("G3"))
            val isMinor = clean.contains("m", ignoreCase = false) && !clean.contains("maj", ignoreCase = true)
            val rootNote = clean.takeWhile { it != 'm' && it != '7' && it != 'M' && it != 'd' }
            val rootFreq = pitchToFrequency("${rootNote}3")
            val thirdMultiplier = if (isMinor) 2.0.pow(3.0 / 12.0) else 2.0.pow(4.0 / 12.0)
            val fifthMultiplier = 2.0.pow(7.0 / 12.0)
            return listOf(rootFreq, rootFreq * thirdMultiplier, rootFreq * fifthMultiplier)
        }

        /**
         * Synthesizes 16-bit signed PCM samples from song specification.
         */
        fun synthesizePcmSamples(song: NovaSongSpec, totalBars: Int = 8): ShortArray {
            val bpm = song.tempoBpm.coerceIn(40, 220)
            val secondsPerBeat = 60.0 / bpm
            val beatsPerBar = 4.0
            val totalBeats = totalBars * beatsPerBar
            val totalSeconds = totalBeats * secondsPerBeat
            val totalSamples = (totalSeconds * SAMPLE_RATE).toInt().coerceAtLeast(SAMPLE_RATE)
            val floatBuffer = FloatArray(totalSamples)

            val chords = if (song.chords.isNotEmpty()) song.chords else listOf("Am", "F", "C", "G")
            val chordsDurationBeats = totalBeats / chords.size.toDouble()

            // 1. Synthesize Chord Pads
            chords.forEachIndexed { idx, chord ->
                val startSec = idx * chordsDurationBeats * secondsPerBeat
                val durSec = chordsDurationBeats * secondsPerBeat
                val startSample = (startSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)
                val endSample = min(totalSamples, ((startSec + durSec) * SAMPLE_RATE).toInt())
                val freqs = chordToFrequencies(chord)

                for (s in startSample until endSample) {
                    val t = (s - startSample).toDouble() / SAMPLE_RATE
                    val envelope = (sin(PI * (t / durSec)).coerceAtLeast(0.0)).pow(0.85)
                    var chordSample = 0.0
                    for (f in freqs) {
                        chordSample += sin(2.0 * PI * f * t) * 0.14
                    }
                    floatBuffer[s] += (chordSample * envelope).toFloat()
                }
            }

            // 2. Synthesize Bassline
            val bass = if (song.bassNotes.isNotEmpty()) song.bassNotes else listOf(
                NovaSongNote("A2", 0f, 4f),
                NovaSongNote("F2", 4f, 4f),
                NovaSongNote("C3", 8f, 4f),
                NovaSongNote("G2", 12f, 4f),
            )
            for (note in bass) {
                val startSec = note.startBeat * secondsPerBeat
                val durSec = note.durationBeats * secondsPerBeat
                val startSample = (startSec * SAMPLE_RATE).toInt()
                val endSample = min(totalSamples, ((startSec + durSec) * SAMPLE_RATE).toInt())
                if (startSample >= totalSamples) continue
                val freq = pitchToFrequency(note.pitch)

                for (s in startSample until endSample) {
                    val t = (s - startSample).toDouble() / SAMPLE_RATE
                    val decay = exp(-1.2 * (t / durSec))
                    val bassSample = (sin(2.0 * PI * freq * t) * 0.28 + sin(2.0 * PI * (freq * 0.5) * t) * 0.16) * decay
                    floatBuffer[s] += bassSample.toFloat()
                }
            }

            // 3. Synthesize Melody Notes
            val melody = if (song.melodyNotes.isNotEmpty()) song.melodyNotes else listOf(
                NovaSongNote("E5", 0f, 1f),
                NovaSongNote("C5", 1f, 1f),
                NovaSongNote("D5", 2f, 1f),
                NovaSongNote("A4", 3f, 1f),
            )
            for (note in melody) {
                val startSec = note.startBeat * secondsPerBeat
                val durSec = note.durationBeats * secondsPerBeat
                val startSample = (startSec * SAMPLE_RATE).toInt()
                val endSample = min(totalSamples, ((startSec + durSec) * SAMPLE_RATE).toInt())
                if (startSample >= totalSamples) continue
                val freq = pitchToFrequency(note.pitch)

                for (s in startSample until endSample) {
                    val t = (s - startSample).toDouble() / SAMPLE_RATE
                    val attack = (t * 50.0).coerceAtMost(1.0)
                    val decay = exp(-2.5 * (t / durSec))
                    val lead = (sin(2.0 * PI * freq * t) * 0.32 + sin(4.0 * PI * freq * t) * 0.12) * attack * decay
                    floatBuffer[s] += lead.toFloat()
                }
            }

            // 4. Subtle rhythmic percussion pulse (kick on beats 0 & 2, hihat on 1 & 3)
            var beat = 0.0
            while (beat < totalBeats) {
                val beatSample = (beat * secondsPerBeat * SAMPLE_RATE).toInt()
                val isDownbeat = (beat.toInt() % 2 == 0)
                if (isDownbeat) {
                    // Soft kick thump
                    val kickLen = min(totalSamples - beatSample, (SAMPLE_RATE * 0.12).toInt())
                    for (i in 0 until kickLen) {
                        val t = i.toDouble() / SAMPLE_RATE
                        val freq = 120.0 * exp(-28.0 * t) + 45.0
                        val env = exp(-22.0 * t)
                        floatBuffer[beatSample + i] += (sin(2.0 * PI * freq * t) * 0.35 * env).toFloat()
                    }
                } else {
                    // Soft hat noise pulse
                    val hatLen = min(totalSamples - beatSample, (SAMPLE_RATE * 0.04).toInt())
                    for (i in 0 until hatLen) {
                        val t = i.toDouble() / SAMPLE_RATE
                        val noise = (Math.random() * 2.0 - 1.0) * exp(-90.0 * t) * 0.12
                        floatBuffer[beatSample + i] += noise.toFloat()
                    }
                }
                beat += 1.0
            }

            // Convert float buffer to 16-bit PCM with soft peak normalization
            var maxPeak = 0.001f
            for (v in floatBuffer) {
                val abs = kotlin.math.abs(v)
                if (abs > maxPeak) maxPeak = abs
            }
            val gain = (0.92f / maxPeak).coerceAtMost(1.8f)

            val pcm = ShortArray(totalSamples)
            for (i in 0 until totalSamples) {
                val scaled = (floatBuffer[i] * gain * 32767.0f).coerceIn(-32767.0f, 32767.0f)
                pcm[i] = scaled.toInt().toShort()
            }
            return pcm
        }
    }

    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var audioTrack: AudioTrack? = null
    private var pcmSamples: ShortArray? = null
    private var playbackJob: Job? = null
    private var playbackPosition = 0

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _isSynthesizing = MutableStateFlow(false)
    val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    fun play() {
        if (_isPlaying.value) return
        playerScope.launch {
            if (pcmSamples == null) {
                _isSynthesizing.value = true
                pcmSamples = runCatching { synthesizePcmSamples(song) }.getOrNull()
                _isSynthesizing.value = false
            }
            val samples = pcmSamples ?: return@launch
            initAudioTrack(samples.size)

            _isPlaying.value = true
            playbackJob?.cancel()
            playbackJob = launch(Dispatchers.IO) {
                runCatching {
                    audioTrack?.play()
                    val total = samples.size
                    val chunkSize = 2048
                    while (isActive && _isPlaying.value) {
                        val remaining = total - playbackPosition
                        if (remaining <= 0) {
                            playbackPosition = 0
                            _playbackProgress.value = 0f
                            break
                        }
                        val toWrite = min(chunkSize, remaining)
                        val written = audioTrack?.write(samples, playbackPosition, toWrite) ?: 0
                        if (written > 0) {
                            playbackPosition += written
                            _playbackProgress.value = (playbackPosition.toFloat() / total).coerceIn(0f, 1f)
                        } else {
                            delay(20)
                        }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "AudioTrack playback notice: ${err.message}")
                }
                _isPlaying.value = false
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        runCatching { audioTrack?.pause() }
    }

    fun stop() {
        pause()
        playbackPosition = 0
        _playbackProgress.value = 0f
        runCatching {
            audioTrack?.stop()
            audioTrack?.flush()
        }
    }

    fun seekTo(progress: Float) {
        val total = pcmSamples?.size ?: 0
        if (total > 0) {
            playbackPosition = (progress.coerceIn(0f, 1f) * total).toInt()
            _playbackProgress.value = progress.coerceIn(0f, 1f)
            runCatching { audioTrack?.flush() }
        }
    }

    fun release() {
        stop()
        playerScope.cancel()
        runCatching {
            audioTrack?.release()
        }
        audioTrack = null
        pcmSamples = null
    }

    private fun initAudioTrack(bufferSize: Int) {
        if (audioTrack != null) return
        runCatching {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bufferSize * 2)

            audioTrack = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                    AudioTrack.MODE_STREAM
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "AudioTrack init guarded: ${err.message}")
        }
    }
}
