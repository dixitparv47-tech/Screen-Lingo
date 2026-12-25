package com.example.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.example.model.DetectedTextBlock
import com.example.model.NormalizedBounds
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

class ScreenOcrEngine {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    /**
     * Runs on-device ML Kit OCR for both Latin (English) and Devanagari (Hindi) scripts.
     * Operates strictly in memory; callers remain responsible for recycling temporary bitmaps.
     */
    suspend fun recognizeTextBlocks(bitmap: Bitmap): List<DetectedTextBlock> =
        withContext(Dispatchers.Default) {
            if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
                return@withContext emptyList()
            }

            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val width = bitmap.width.toFloat()
            val height = bitmap.height.toFloat()

            val (latinResult, devResult) = coroutineScope {
                val latinDeferred = async {
                    runCatching { latinRecognizer.process(inputImage).awaitTask() }.getOrNull()
                }
                val devDeferred = async {
                    runCatching { devanagariRecognizer.process(inputImage).awaitTask() }.getOrNull()
                }
                latinDeferred.await() to devDeferred.await()
            }

            val candidates = mutableListOf<RawBlock>()

            devResult?.textBlocks?.forEach { block ->
                val text = block.text.trim()
                val box = block.boundingBox
                if (text.length >= 2 && box != null && containsDevanagari(text)) {
                    candidates.add(RawBlock(text, box, isDevanagari = true))
                }
            }

            latinResult?.textBlocks?.forEach { block ->
                val text = block.text.trim()
                val box = block.boundingBox
                if (text.length >= 2 && box != null) {
                    val overlapsDevanagari = candidates.any { dev ->
                        dev.isDevanagari && iou(dev.box, box) > 0.35f
                    }
                    if (!overlapsDevanagari) {
                        candidates.add(RawBlock(text, box, isDevanagari = false))
                    }
                }
            }

            // Sort top-to-bottom, then left-to-right for natural reading order.
            val sorted = candidates
                .filter { isMeaningfulText(it.text) }
                .sortedWith(compareBy({ it.box.top / 40 }, { it.box.left }))

            sorted.mapIndexed { index, raw ->
                DetectedTextBlock(
                    id = index + 1,
                    text = raw.text,
                    bounds = NormalizedBounds(
                        left = (raw.box.left / width).coerceIn(0f, 1f),
                        top = (raw.box.top / height).coerceIn(0f, 1f),
                        right = (raw.box.right / width).coerceIn(0f, 1f),
                        bottom = (raw.box.bottom / height).coerceIn(0f, 1f)
                    ),
                    isDevanagari = raw.isDevanagari
                )
            }
        }

    fun isScreenMostlyUniform(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return true
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        val firstPixel = bitmap.getPixel(stepX, stepY)
        var diffCount = 0
        for (x in stepX until bitmap.width step stepX) {
            for (y in stepY until bitmap.height step stepY) {
                if (bitmap.getPixel(x, y) != firstPixel) {
                    diffCount++
                    if (diffCount >= 3) return false
                }
            }
        }
        return true
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }

    private data class RawBlock(
        val text: String,
        val box: Rect,
        val isDevanagari: Boolean
    )

    private fun containsDevanagari(text: String): Boolean {
        return text.any { it in '\u0900'..'\u097F' }
    }

    private fun isMeaningfulText(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.length < 2) return false
        return cleaned.any { it.isLetterOrDigit() || it in '\u0900'..'\u097F' }
    }

    private fun iou(a: Rect, b: Rect): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        if (interRight <= interLeft || interBottom <= interTop) return 0f
        val interArea = (interRight - interLeft).toFloat() * (interBottom - interTop).toFloat()
        val areaA = max(1f, (a.right - a.left).toFloat() * (a.bottom - a.top).toFloat())
        val areaB = max(1f, (b.right - b.left).toFloat() * (b.bottom - b.top).toFloat())
        return interArea / min(areaA, areaB)
    }

    private suspend fun Task<Text>.awaitTask(): Text =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
