package com.recallai.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

/**
 * Turns photos, screenshots and PDFs into plain text ON THE DEVICE (ML Kit's bundled Latin model,
 * which covers English and Polish). Only the extracted text is sent to our server, and only when
 * the student generates something from it.
 */
class MaterialReader(private val context: Context) {

    companion object {
        const val MAX_CHARS = 60_000
        const val MAX_PDF_PAGES = 20
    }

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun readImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val image = InputImage.fromFilePath(context, uri)
        recognize(image).take(MAX_CHARS)
    }

    suspend fun readPdf(uri: Uri): String = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext ""
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val sb = StringBuilder()
                for (i in 0 until min(renderer.pageCount, MAX_PDF_PAGES)) {
                    renderer.openPage(i).use { page ->
                        // ~2x scale keeps small print readable while bounding memory on old phones.
                        val scale = min(2f, 1800f / page.width.coerceAtLeast(1))
                        val bmp = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        sb.append(recognize(InputImage.fromBitmap(bmp, 0))).append("\n\n")
                        bmp.recycle()
                    }
                    if (sb.length >= MAX_CHARS) break
                }
                sb.toString().trim().take(MAX_CHARS)
            }
        }
    }

    private suspend fun recognize(image: InputImage): String = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { cont.resume(it.text) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }
}
