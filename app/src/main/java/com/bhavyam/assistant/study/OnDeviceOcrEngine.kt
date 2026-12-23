package com.bhavyam.assistant.study

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Step 2.5 + v2.2 Upgrade: ML Kit On-Device OCR for printed & handwritten notes.
 * Supports BOTH:
 * - Latin script (English / Hinglish)
 * - Devanagari script (Hindi handwritten & printed notes)
 *
 * 100% offline, zero API key needed.
 */
enum class OcrScript(val label: String) {
    LATIN("English / Hinglish"),
    DEVANAGARI_HINDI("Hindi (Devanagari)")
}

object OnDeviceOcrEngine {

    fun recognizeFromUri(
        context: Context,
        uri: Uri,
        script: OcrScript = OcrScript.LATIN,
        onResult: (Result<String>) -> Unit
    ) {
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = when (script) {
                OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                OcrScript.DEVANAGARI_HINDI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            }
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    recognizer.close()
                    onResult(Result.success(visionText.text.trim()))
                }
                .addOnFailureListener { err ->
                    recognizer.close()
                    onResult(Result.failure(err))
                }
        }.onFailure { err ->
            onResult(Result.failure(err))
        }
    }
}

/**
 * Pure JVM-testable offline quiz generator from OCR or Accessibility screen text
 * (supports English, Hinglish, and Hindi Devanagari tokens — zero cloud LLM required).
 */
object QuizFromTextGenerator {

    fun generateQuestions(sourceText: String, maxQuestions: Int = 5): List<QuizQuestion> {
        val sentences = sourceText
            .split(Regex("[.\\n।]+"))
            .map { it.trim() }
            .filter { it.length in 16..220 }
        if (sentences.isEmpty()) return emptyList()

        // Extract candidate key terms (>=4 letters/Unicode chars, no digits)
        val termPool = sourceText
            .split(Regex("[^\\p{L}\\p{M}_-]+"))
            .filter { it.length >= 4 }
            .distinctBy { it.lowercase() }

        val questions = mutableListOf<QuizQuestion>()
        for (sentence in sentences) {
            if (questions.size >= maxQuestions) break
            val words = sentence.split(Regex("\\s+"))
                .map { it.trim(',', ';', ':', '(', ')', '"', '\'', '।') }
                .filter { it.length >= 4 && it.all { c -> c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt() || Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt() } }
            val target = words.maxByOrNull { it.length } ?: continue
            val masked = sentence.replace(target, "______", ignoreCase = true)
            val distractors = termPool
                .filterNot { it.equals(target, ignoreCase = true) }
                .take(3)
                .toMutableList()
            while (distractors.size < 3) {
                distractors.add(listOf("Energy", "Entropy", "System", "Vector")[distractors.size % 4])
            }
            val options = (listOf(target) + distractors).sorted()
            val correctIdx = options.indexOfFirst { it.equals(target, ignoreCase = true) }.coerceAtLeast(0)
            questions.add(
                QuizQuestion(
                    question = "Fill in the blank: $masked",
                    options = options,
                    correctIndex = correctIdx,
                    explanation = "Source sentence: \"$sentence\""
                )
            )
        }
        return questions
    }
}
