package com.calc3d.app.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

data class SlicedFilament(val slot: Int, val type: String, val colorHex: String, val grams: Double)

data class SlicedPlate(
    val index: Int,
    val seconds: Long,
    val weightG: Double,
    val filaments: List<SlicedFilament>,
    val objectCount: Int,
    var thumbnailPath: String? = null,
) {
    val hours get() = seconds / 3600.0
}

data class ThreeMfInfo(
    val title: String,
    val plates: List<SlicedPlate>,
    /** Miniaturas por placa (mesmo sem fatiamento). */
    val thumbnails: Map<Int, String>,
    val designerUrl: String?,
) {
    val sliced get() = plates.any { it.seconds > 0 || it.weightG > 0 }
}

/**
 * Lê arquivos .3mf do Bambu Studio / OrcaSlicer.
 * Com fatiamento (.gcode.3mf ou projeto fatiado): tempo, peso e gramas por cor de cada placa.
 * Sem fatiamento: só título e miniaturas.
 */
object ThreeMfImporter {

    fun read(ctx: Context, uri: Uri): ThreeMfInfo {
        var sliceInfo: String? = null
        var modelMeta: String? = null
        val thumbs = mutableMapOf<Int, String>()
        val imgDir = File(ctx.filesDir, "images").apply { mkdirs() }
        val plateRegex = Regex("Metadata/plate_(\\d+)\\.png")

        // O Bambu Studio grava entradas STORED com "data descriptor", que o ZipInputStream não lê.
        // Por isso copiamos para um arquivo temporário e usamos ZipFile (lê pelo diretório central).
        val tmp = File(ctx.cacheDir, "import_${UUID.randomUUID()}.3mf")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                ?: error("Não foi possível abrir o arquivo")
            ZipFile(tmp).use { zip ->
                zip.getEntry("Metadata/slice_info.config")?.let { e ->
                    sliceInfo = zip.getInputStream(e).use { it.readBytes().decodeToString() }
                }
                zip.getEntry("3D/3dmodel.model")?.let { e ->
                    // só o começo interessa (metadados); evita ler malhas gigantes
                    zip.getInputStream(e).use { s ->
                        val buf = ByteArray(64 * 1024)
                        var n = 0
                        while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r <= 0) break; n += r }
                        modelMeta = String(buf, 0, n)
                    }
                }
                zip.entries().asSequence().filter { plateRegex.matches(it.name) }.forEach { e ->
                    val idx = plateRegex.find(e.name)!!.groupValues[1].toInt()
                    val f = File(imgDir, "3mf_${UUID.randomUUID()}.png")
                    zip.getInputStream(e).use { input -> f.outputStream().use { input.copyTo(it) } }
                    thumbs[idx] = f.absolutePath
                }
            }
        } finally {
            tmp.delete()
        }

        val plates = sliceInfo?.let { parseSliceInfo(it) } ?: emptyList()
        plates.forEach { it.thumbnailPath = thumbs[it.index] }
        val title = modelMeta?.let { meta("Title", it) }?.takeIf { it.isNotBlank() }
            ?: displayName(ctx, uri).removeSuffix(".3mf").removeSuffix(".gcode")
        val designer = modelMeta?.let { meta("DesignModelId", it) }?.takeIf { it.isNotBlank() }
            ?.let { "https://makerworld.com/models/$it" }
        return ThreeMfInfo(title, plates, thumbs, designer)
    }

    private fun meta(key: String, xml: String): String? =
        Regex("<metadata name=\"$key\">([^<]*)</metadata>").find(xml)?.groupValues?.get(1)?.let { unescape(it) }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")

    fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: "Projeto"

    fun parseSliceInfo(xml: String): List<SlicedPlate> {
        val parser = Xml.newPullParser()
        parser.setInput(xml.reader())
        val plates = mutableListOf<SlicedPlate>()
        var index = 0; var seconds = 0L; var weight = 0.0; var objects = 0
        var fils = mutableListOf<SlicedFilament>()
        var inPlate = false
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "plate" -> { inPlate = true; index = 0; seconds = 0; weight = 0.0; objects = 0; fils = mutableListOf() }
                    "metadata" -> if (inPlate) {
                        val v = parser.getAttributeValue(null, "value") ?: ""
                        when (parser.getAttributeValue(null, "key")) {
                            "index" -> index = v.toIntOrNull() ?: 0
                            "prediction" -> seconds = v.toDoubleOrNull()?.toLong() ?: 0
                            "weight" -> weight = v.toDoubleOrNull() ?: 0.0
                        }
                    }
                    "object" -> if (inPlate && parser.getAttributeValue(null, "skipped") != "true") objects++
                    "filament" -> if (inPlate) {
                        val g = parser.getAttributeValue(null, "used_g")?.toDoubleOrNull() ?: 0.0
                        if (g > 0) fils.add(
                            SlicedFilament(
                                slot = parser.getAttributeValue(null, "id")?.toIntOrNull() ?: (fils.size + 1),
                                type = parser.getAttributeValue(null, "type") ?: "PLA",
                                colorHex = parser.getAttributeValue(null, "color") ?: "#9E9E9E",
                                grams = g,
                            )
                        )
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "plate") {
                    inPlate = false
                    if (seconds > 0 || weight > 0 || fils.isNotEmpty())
                        plates.add(SlicedPlate(index, seconds, if (weight > 0) weight else fils.sumOf { it.grams }, fils.toList(), objects))
                }
            }
            parser.next()
        }
        return plates
    }
}

/** Distância simples entre cores, para sugerir o filamento cadastrado mais parecido. */
object ColorMatch {
    private fun rgb(hex: String): IntArray? = runCatching {
        val h = hex.trim().removePrefix("#").take(6)
        intArrayOf(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
    }.getOrNull()

    fun distance(a: String, b: String): Double {
        val x = rgb(a) ?: return Double.MAX_VALUE
        val y = rgb(b) ?: return Double.MAX_VALUE
        val rm = (x[0] + y[0]) / 2.0
        val dr = x[0] - y[0]; val dg = x[1] - y[1]; val db = x[2] - y[2]
        return Math.sqrt((2 + rm / 256) * dr * dr + 4.0 * dg * dg + (2 + (255 - rm) / 256) * db * db)
    }
}
