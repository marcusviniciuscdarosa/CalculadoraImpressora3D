package com.calc3d.app.util

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reconhece o texto da foto da caixa/etiqueta no próprio celular (ML Kit, sem enviar a foto a servidores).
 * Na primeira vez o Google Play Services baixa o modelo de reconhecimento (precisa de internet uma vez).
 */
object LabelScanner {

    suspend fun readText(ctx: Context, uri: Uri): String = suspendCancellableCoroutine { cont ->
        val image = runCatching { InputImage.fromFilePath(ctx, uri) }.getOrElse { cont.resumeWithException(it); return@suspendCancellableCoroutine }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                // uma linha por linha detectada, na ordem dos blocos
                val text = result.textBlocks.flatMap { b -> b.lines.map { it.text } }.joinToString("\n")
                recognizer.close()
                cont.resume(text)
            }
            .addOnFailureListener { e -> recognizer.close(); cont.resumeWithException(e) }
        cont.invokeOnCancellation { recognizer.close() }
    }

    /** Arquivo temporário para a câmera gravar a foto. */
    fun newPhotoUri(ctx: Context): Uri {
        val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
        val f = File(dir, "rolo_${System.currentTimeMillis()}.jpg")
        return QuoteExporter.uri(ctx, f)
    }
}
