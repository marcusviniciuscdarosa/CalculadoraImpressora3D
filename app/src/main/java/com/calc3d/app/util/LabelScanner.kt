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

    /** Linhas reconhecidas com a posição de cada uma (para ler tabelas, como a do fatiador). */
    suspend fun readLines(ctx: Context, uri: Uri): List<com.calc3d.app.domain.OcrBox> = suspendCancellableCoroutine { cont ->
        val image = runCatching { InputImage.fromFilePath(ctx, uri) }.getOrElse { cont.resumeWithException(it); return@suspendCancellableCoroutine }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val out = result.textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
                    val r = l.boundingBox ?: return@mapNotNull null
                    com.calc3d.app.domain.OcrBox(l.text, r.left, r.top, r.right, r.bottom)
                }
                recognizer.close(); cont.resume(out)
            }
            .addOnFailureListener { e -> recognizer.close(); cont.resumeWithException(e) }
        cont.invokeOnCancellation { recognizer.close() }
    }

    /** Imagem com a orientação corrigida (mesmas coordenadas do OCR), para ler cores. */
    fun decode(ctx: Context, uri: Uri): android.graphics.Bitmap? = runCatching {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    /**
     * Cor do quadradinho à esquerda do número do filamento: olha a faixa antes do texto e pega a
     * cor mediana dos pixels que se destacam do fundo do painel.
     */
    fun swatchColor(bmp: android.graphics.Bitmap, label: com.calc3d.app.domain.OcrBox): String? {
        val h = maxOf(6, label.h)
        val y0 = (label.cy - h * 0.3).toInt().coerceIn(0, bmp.height - 1)
        val y1 = (label.cy + h * 0.3).toInt().coerceIn(0, bmp.height - 1)
        val x0 = (label.left - h * 2.2).toInt().coerceIn(0, bmp.width - 1)
        val x1 = (label.left - 1).coerceIn(0, bmp.width - 1)
        if (x1 <= x0 || y1 < y0) return null
        // fundo: um pouco mais à esquerda da faixa
        val bgX = (x0 - h).coerceAtLeast(0)
        val bg = bmp.getPixel(bgX, label.cy.toInt().coerceIn(0, bmp.height - 1))
        fun dist(a: Int, b: Int) = Math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) +
            Math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) + Math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b))
        val px = mutableListOf<Int>()
        for (y in y0..y1 step maxOf(1, (y1 - y0) / 6)) for (x in x0..x1 step maxOf(1, (x1 - x0) / 20)) px += bmp.getPixel(x, y)
        val fg = px.filter { dist(it, bg) > 40 }.ifEmpty { return null }
        fun med(f: (Int) -> Int) = fg.map(f).sorted()[fg.size / 2]
        return String.format("#%02X%02X%02X", med(android.graphics.Color::red), med(android.graphics.Color::green), med(android.graphics.Color::blue))
    }

    /** Arquivo temporário para a câmera gravar a foto. */
    fun newPhotoUri(ctx: Context): Uri {
        val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
        val f = File(dir, "rolo_${System.currentTimeMillis()}.jpg")
        return QuoteExporter.uri(ctx, f)
    }
}
