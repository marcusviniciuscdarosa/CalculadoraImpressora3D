package com.calc3d.app.util

import android.content.Context
import android.net.Uri
import com.calc3d.app.domain.Danfe
import com.calc3d.app.domain.DanfeException
import com.calc3d.app.domain.DanfeParser
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

/** Abre o XML ou PDF da nota (o tipo é visto pelo conteúdo, não pela extensão). Tudo no celular. */
object DanfeReader {
    private const val MAX_BYTES = 15 * 1024 * 1024

    fun read(ctx: Context, uri: Uri): Danfe {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) throw DanfeException("Arquivo grande demais para ser uma nota fiscal.")
            }
            out.toByteArray()
        } ?: throw DanfeException("Não consegui abrir o arquivo.")
        val head = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
        return when {
            head.contains("%PDF-") -> DanfeParser.parsePdfText(pdfText(ctx, bytes))
            head.trimStart('\u00EF', '\u00BB', '\u00BF', ' ', '\r', '\n').startsWith("<") -> DanfeParser.parseXml(bytes)
            else -> throw DanfeException("Escolha o XML ou o PDF da nota (DANFE).")
        }
    }

    private fun pdfText(ctx: Context, bytes: ByteArray): String {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        return try {
            PDDocument.load(bytes).use { doc -> PDFTextStripper().apply { sortByPosition = true }.getText(doc) }
        } catch (e: java.io.IOException) {
            throw DanfeException("Não consegui abrir este PDF. Use o XML da nota.")
        }
    }
}
