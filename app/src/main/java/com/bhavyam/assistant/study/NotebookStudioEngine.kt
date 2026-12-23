package com.bhavyam.assistant.study

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.bhavyam.assistant.advanced.NextGenEngines
import com.bhavyam.assistant.advanced.RagDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Step 3: Local Offline Study Notebook Studio.
 * - Audio Overview: 2-host dialogue (Aarav & Maya) synthesized via Android TTS two-voice
 *   alternating pitch/rate, merged into a single playable .wav file + Join/Q&A hook.
 * - Video Overview: structured slide deck for Compose live playback with TTS narration
 *   and standalone self-contained HTML slideshow export.
 * - Mind Map (SVG), Infographic (HTML), Slide Deck (HTML), and Data Table (CSV) exporters.
 */
data class AudioTurn(
    val speaker: String, // "Aarav" or "Maya"
    val pitch: Float,
    val rate: Float,
    val text: String
)

data class StudioSlide(
    val index: Int,
    val title: String,
    val bullets: List<String>,
    val narration: String
)

data class MindMapNode(
    val label: String,
    val detail: String
)

object WavFileUtils {
    /**
     * Reads PCM bytes from standard 16-bit LE RIFF/WAVE files (skipping 44-byte headers)
     * and writes a single merged RIFF/WAVE file. Uses first file's header format.
     */
    fun concatenateWavFiles(inputs: List<File>, output: File): Result<File> = runCatching {
        val valid = inputs.filter { it.isFile && it.length() > 44L }
        if (valid.isEmpty()) error("No valid WAV segments generated.")
        val header = ByteArray(44)
        valid.first().inputStream().use { it.read(header) }

        val pcmOut = ByteArrayOutputStream()
        for (f in valid) {
            val bytes = f.readBytes()
            val dataOffset = findDataChunkOffset(bytes)
            if (dataOffset in 0 until bytes.size) {
                pcmOut.write(bytes, dataOffset, bytes.size - dataOffset)
            }
        }
        val pcmBytes = pcmOut.toByteArray()
        val totalDataLen = pcmBytes.size
        val totalChunkSize = totalDataLen + 36

        val outHeader = header.copyOf()
        ByteBuffer.wrap(outHeader, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(totalChunkSize)
        ByteBuffer.wrap(outHeader, 40, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(totalDataLen)

        output.parentFile?.mkdirs()
        output.outputStream().use { os ->
            os.write(outHeader)
            os.write(pcmBytes)
        }
        output
    }

    /** Builds a valid 44-byte PCM WAV header (useful for tests & synthetic audio). */
    fun createWavBytes(pcm16Le: ByteArray, sampleRate: Int = 22050, channels: Int = 1): ByteArray {
        val byteRate = sampleRate * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcm16Le.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1.toShort()) // PCM format
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm16Le.size)
        return header.array() + pcm16Le
    }

    private fun findDataChunkOffset(bytes: ByteArray): Int {
        var i = 12
        while (i + 8 <= bytes.size) {
            val tag = String(bytes, i, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(bytes, i + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (tag == "data") return i + 8
            i += 8 + size.coerceAtLeast(0)
        }
        return if (bytes.size > 44) 44 else -1
    }
}

object NotebookStudioEngine {

    /** Builds a 2-host podcast-style Audio Overview script from any study note/source. */
    fun buildAudioOverviewScript(title: String, sourceText: String, hinglish: Boolean = true): List<AudioTurn> {
        val keyPoints = extractKeyPoints(sourceText, maxPoints = 5)
        val turns = mutableListOf<AudioTurn>()
        if (hinglish) {
            turns.add(AudioTurn("Aarav", 0.78f, 0.96f, "Namaste doston! Aaj hum cover kar rahe hain: $title."))
            turns.add(AudioTurn("Maya", 1.12f, 1.00f, "Haan Aarav, maine iske main points nikaal liye hain. Chalo ek-ek karke simple bhasha me samajhte hain."))
        } else {
            turns.add(AudioTurn("Aarav", 0.78f, 0.96f, "Welcome back! Today we are breaking down: $title."))
            turns.add(AudioTurn("Maya", 1.12f, 1.00f, "Let's walk through the key ideas cleanly so they stick for your exam."))
        }
        keyPoints.forEachIndexed { idx, pt ->
            if (idx % 2 == 0) {
                turns.add(AudioTurn("Aarav", 0.78f, 0.96f, if (hinglish) "Point ${idx + 1}: $pt" else "First point ${idx + 1}: $pt"))
            } else {
                turns.add(AudioTurn("Maya", 1.12f, 1.00f, if (hinglish) "Bilkul sahi, isse yaad rakhna: $pt" else "And building on that: $pt"))
            }
        }
        turns.add(
            AudioTurn(
                "Maya",
                1.12f,
                1.00f,
                if (hinglish) "Aap kisi bhi waqt Join dabake apna sawal pooch sakte hain. Happy studying!"
                else "Tap Join anytime to ask a question. Happy studying!"
            )
        )
        return turns
    }

    /** Handles Audio Overview Join/Q&A hook locally via RAG (zero cloud needed). */
    fun answerJoinQuestion(question: String, title: String, sourceText: String): String {
        val hits = NextGenEngines.askMyPhoneRag(question, listOf(RagDocument("src", title, sourceText)), topK = 2)
        return if (hits.isEmpty()) {
            "Is source me '$question' ka exact match nahi mila. Thoda alag keyword try karein ya Study Tutor use karein."
        } else {
            "Source '$title' ke hisaab se: ${hits.first().snippet}"
        }
    }

    fun buildSlides(title: String, sourceText: String): List<StudioSlide> {
        val points = extractKeyPoints(sourceText, maxPoints = 8)
        val slides = mutableListOf(
            StudioSlide(
                index = 0,
                title = title.ifBlank { "Study Overview" },
                bullets = listOf("Local Offline Studio Deck", "${points.size} key takeaways extracted"),
                narration = "Welcome to the overview of $title."
            )
        )
        points.chunked(2).forEachIndexed { i, chunk ->
            slides.add(
                StudioSlide(
                    index = i + 1,
                    title = "Concept ${i + 1}",
                    bullets = chunk,
                    narration = chunk.joinToString(". ")
                )
            )
        }
        return slides
    }

    fun exportMindMapSvg(title: String, sourceText: String): String {
        val points = extractKeyPoints(sourceText, maxPoints = 6)
        val cx = 400; val cy = 240
        val sb = StringBuilder()
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 480" style="background:#0E1319;font-family:sans-serif">""")
        val coords = listOf(140 to 90, 660 to 90, 120 to 240, 680 to 240, 140 to 390, 660 to 390)
        points.forEachIndexed { i, pt ->
            val (x, y) = coords[i % coords.size]
            val safe = escapeXml(pt.take(36))
            sb.append("""<line x1="$cx" y1="$cy" x2="$x" y2="$y" stroke="#38BDF8" stroke-width="2" opacity="0.7"/>""")
            sb.append("""<rect x="${x - 105}" y="${y - 24}" width="210" height="48" rx="12" fill="#1B242F" stroke="#283442"/>""")
            sb.append("""<text x="$x" y="${y + 4}" fill="#F4F7FA" font-size="12" text-anchor="middle">$safe</text>""")
        }
        sb.append("""<circle cx="$cx" cy="$cy" r="56" fill="#38BDF8" opacity="0.2" stroke="#38BDF8" stroke-width="2"/>""")
        sb.append("""<text x="$cx" y="${cy + 4}" fill="#F4F7FA" font-size="14" font-weight="bold" text-anchor="middle">${escapeXml(title.take(18))}</text>""")
        sb.append("</svg>")
        return sb.toString()
    }

    fun exportInfographicHtml(title: String, sourceText: String): String {
        val points = extractKeyPoints(sourceText, maxPoints = 6)
        val cards = points.mapIndexed { i, pt ->
            """<div style="background:#1B242F;border:1px solid #283442;border-radius:14px;padding:14px;margin:10px 0"><b style="color:#38BDF8">#${i + 1}</b> <span style="color:#F4F7FA">${escapeXml(pt)}</span></div>"""
        }.joinToString("\n")
        return """<!doctype html><html><body style="background:#0E1319;color:#F4F7FA;font-family:sans-serif;max-width:680px;margin:24px auto;padding:16px"><h1>${escapeXml(title)}</h1><p style="color:#94A3B8">Generated offline by BHAVYAM Study Studio</p>$cards</body></html>"""
    }

    fun exportSlideDeckHtml(title: String, slides: List<StudioSlide>): String {
        val slideHtml = slides.joinToString("\n") { s ->
            val li = s.bullets.joinToString("") { "<li>${escapeXml(it)}</li>" }
            """<section style="background:#141B23;border:1px solid #38BDF8;border-radius:16px;padding:24px;margin:18px 0"><h2>${s.index + 1}. ${escapeXml(s.title)}</h2><ul>$li</ul><p style="color:#94A3B8;font-size:13px"><em>Narration:</em> ${escapeXml(s.narration)}</p></section>"""
        }
        return """<!doctype html><html><body style="background:#0E1319;color:#F4F7FA;font-family:sans-serif;max-width:760px;margin:24px auto;padding:16px"><h1>${escapeXml(title)} — Video/Slide Deck</h1>$slideHtml</body></html>"""
    }

    fun exportDataTableCsv(title: String, sourceText: String): String {
        val points = extractKeyPoints(sourceText, maxPoints = 10)
        val sb = StringBuilder("Index,Topic,KeyPoint\n")
        val safeTitle = title.replace("\"", "\"\"")
        points.forEachIndexed { i, pt ->
            val safePt = pt.replace("\"", "\"\"")
            sb.append("${i + 1},\"$safeTitle\",\"$safePt\"\n")
        }
        return sb.toString()
    }

    /** Exports 2-host Audio Overview to a single local WAV file using Android TTS synthesizeToFile(). */
    fun synthesizeAudioOverviewToWav(
        context: Context,
        turns: List<AudioTurn>,
        outFile: File,
        onComplete: (Result<File>) -> Unit
    ) {
        val tmpDir = File(context.cacheDir, "audio_overview_parts").apply {
            deleteRecursively()
            mkdirs()
        }
        var ttsRef: TextToSpeech? = null
        ttsRef = TextToSpeech(context.applicationContext) { status ->
            val tts = ttsRef
            if (status != TextToSpeech.SUCCESS || tts == null) {
                onComplete(Result.failure(IllegalStateException("Android TTS unavailable")))
                return@TextToSpeech
            }
            val partFiles = turns.mapIndexed { idx, _ -> File(tmpDir, "part_$idx.wav") }
            var doneCount = 0
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    doneCount++
                    if (doneCount == turns.size) {
                        val merged = WavFileUtils.concatenateWavFiles(partFiles, outFile)
                        tts.shutdown()
                        onComplete(merged)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    tts.shutdown()
                    onComplete(Result.failure(IllegalStateException("TTS synthesis failed on $utteranceId")))
                }
            })
            turns.forEachIndexed { idx, turn ->
                tts.language = Locale("en", "IN")
                tts.setPitch(turn.pitch)
                tts.setSpeechRate(turn.rate)
                val params = Bundle()
                tts.synthesizeToFile(turn.text, params, partFiles[idx], "turn_$idx")
            }
        }
    }

    fun exportTextAsset(context: Context, fileName: String, content: String): File {
        val dir = File(context.filesDir, "studio_exports").apply { mkdirs() }
        return File(dir, fileName).apply { writeText(content, Charsets.UTF_8) }
    }

    private fun extractKeyPoints(text: String, maxPoints: Int): List<String> {
        val parts = text.split(Regex("[.\\n]+"))
            .map { it.trim() }
            .filter { it.length >= 10 }
        return if (parts.isEmpty()) listOf(text.trim().ifBlank { "Add study source text to generate output." })
        else parts.take(maxPoints)
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
