package com.example.data.audio

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class NovaSongNote(
    val pitch: String,
    val startBeat: Float,
    val durationBeats: Float,
)

data class NovaSongSpec(
    val title: String,
    val genre: String,
    val mood: String,
    val tempoBpm: Int,
    val key: String,
    val timeSignature: String = "4/4",
    val chords: List<String> = emptyList(),
    val melodyNotes: List<NovaSongNote> = emptyList(),
    val bassNotes: List<NovaSongNote> = emptyList(),
    val lyrics: String = "",
    val description: String = "",
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("title", title)
        root.put("genre", genre)
        root.put("mood", mood)
        root.put("tempoBpm", tempoBpm)
        root.put("key", key)
        root.put("timeSignature", timeSignature)
        root.put("description", description)
        root.put("lyrics", lyrics)

        val chordsArray = JSONArray()
        chords.forEach { chordsArray.put(it) }
        root.put("chords", chordsArray)

        val melodyArray = JSONArray()
        melodyNotes.forEach { note ->
            val obj = JSONObject()
            obj.put("pitch", note.pitch)
            obj.put("startBeat", note.startBeat)
            obj.put("durationBeats", note.durationBeats)
            melodyArray.put(obj)
        }
        root.put("melodyNotes", melodyArray)

        val bassArray = JSONArray()
        bassNotes.forEach { note ->
            val obj = JSONObject()
            obj.put("pitch", note.pitch)
            obj.put("startBeat", note.startBeat)
            obj.put("durationBeats", note.durationBeats)
            bassArray.put(obj)
        }
        root.put("bassNotes", bassArray)

        return root.toString()
    }

    fun toWebPreviewUri(baseUrl: String = "https://bochazard.github.io/NovaAi/"): Uri {
        val json = toJsonString()
        val base64 = Base64.encodeToString(
            json.toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return Uri.parse("${baseUrl}#song=$base64")
    }

    companion object {
        fun defaultSample(): NovaSongSpec = NovaSongSpec(
            title = "Nova Stellar Drift",
            genre = "Chill Lo-Fi",
            mood = "Dreamy & Cosmic",
            tempoBpm = 84,
            key = "A Minor",
            timeSignature = "4/4",
            chords = listOf("Am", "F", "C", "G", "Am", "F", "Em", "Am"),
            melodyNotes = listOf(
                NovaSongNote("E5", 0.0f, 1.0f),
                NovaSongNote("C5", 1.0f, 0.5f),
                NovaSongNote("B4", 1.5f, 0.5f),
                NovaSongNote("A4", 2.0f, 1.5f),
                NovaSongNote("C5", 4.0f, 1.0f),
                NovaSongNote("D5", 5.0f, 0.5f),
                NovaSongNote("E5", 5.5f, 1.5f),
                NovaSongNote("G5", 8.0f, 1.0f),
                NovaSongNote("E5", 9.0f, 1.0f),
                NovaSongNote("D5", 10.0f, 1.0f),
                NovaSongNote("C5", 11.0f, 1.0f),
                NovaSongNote("A4", 12.0f, 2.0f),
            ),
            bassNotes = listOf(
                NovaSongNote("A2", 0.0f, 2.0f),
                NovaSongNote("F2", 4.0f, 2.0f),
                NovaSongNote("C3", 8.0f, 2.0f),
                NovaSongNote("G2", 12.0f, 2.0f),
            ),
            lyrics = """
                [Verse 1]
                Silent stars across the neon night,
                Signals calling in violet light.
                From the code into the sound,
                A new frequency is found.

                [Chorus]
                Drifting through the stellar glow,
                Listen to the currents flow.
                NOVA sparks the rhythm high,
                Lighting up the midnight sky.
            """.trimIndent(),
            description = "A warm, atmospheric lo-fi composition featuring gentle acoustic piano leads and sub-bass pulse.",
        )

        fun fromJson(raw: String): NovaSongSpec? = runCatching {
            val clean = raw.trim()
                .removePrefix("```json")
                .removePrefix("```nova-song")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val obj = JSONObject(clean)
            val title = obj.optString("title", "Untitled Nova Song")
            val genre = obj.optString("genre", "Electronic")
            val mood = obj.optString("mood", "Energetic")
            val tempoBpm = obj.optInt("tempoBpm", 100).coerceIn(40, 220)
            val key = obj.optString("key", "C Major")
            val timeSignature = obj.optString("timeSignature", "4/4")
            val description = obj.optString("description", "")
            val lyrics = obj.optString("lyrics", "")

            val chords = mutableListOf<String>()
            val chordsArr = obj.optJSONArray("chords")
            if (chordsArr != null) {
                for (i in 0 until chordsArr.length()) {
                    val c = chordsArr.optString(i, "").trim()
                    if (c.isNotEmpty()) chords += c
                }
            } else {
                val chordsCsv = obj.optString("chordsCsv", "")
                if (chordsCsv.isNotBlank()) {
                    chords.addAll(chordsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() })
                }
            }
            if (chords.isEmpty()) {
                chords.addAll(listOf("C", "G", "Am", "F"))
            }

            val melodyNotes = mutableListOf<NovaSongNote>()
            val melodyArr = obj.optJSONArray("melodyNotes")
            if (melodyArr != null) {
                for (i in 0 until melodyArr.length()) {
                    val n = melodyArr.optJSONObject(i) ?: continue
                    val pitch = n.optString("pitch", "C4")
                    val start = n.optDouble("startBeat", 0.0).toFloat()
                    val dur = n.optDouble("durationBeats", 1.0).toFloat().coerceAtLeast(0.2f)
                    melodyNotes += NovaSongNote(pitch, start, dur)
                }
            }

            val bassNotes = mutableListOf<NovaSongNote>()
            val bassArr = obj.optJSONArray("bassNotes")
            if (bassArr != null) {
                for (i in 0 until bassArr.length()) {
                    val n = bassArr.optJSONObject(i) ?: continue
                    val pitch = n.optString("pitch", "C2")
                    val start = n.optDouble("startBeat", 0.0).toFloat()
                    val dur = n.optDouble("durationBeats", 2.0).toFloat().coerceAtLeast(0.4f)
                    bassNotes += NovaSongNote(pitch, start, dur)
                }
            }

            NovaSongSpec(
                title = title,
                genre = genre,
                mood = mood,
                tempoBpm = tempoBpm,
                key = key,
                timeSignature = timeSignature,
                chords = chords,
                melodyNotes = melodyNotes.ifEmpty { defaultSample().melodyNotes },
                bassNotes = bassNotes.ifEmpty { defaultSample().bassNotes },
                lyrics = lyrics.ifBlank { defaultSample().lyrics },
                description = description,
            )
        }.getOrNull()
    }
}
