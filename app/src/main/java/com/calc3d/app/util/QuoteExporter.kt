package com.calc3d.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.calc3d.app.data.AppSettings
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteMath
import java.io.File

/** Gera o orçamento como imagem (PNG, ótimo para WhatsApp) e PDF. */
object QuoteExporter {
    private const val W = 1080f
    private const val PAD = 64f
    private val ACCENT = Color.parseColor("#E65100")

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.parseColor("#212121")) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun thumb(path: String): Bitmap? = runCatching {
        if (path.startsWith("/")) BitmapFactory.decodeFile(path) else null
    }.getOrNull()

    /** Desenha e devolve a altura usada. Se canvas for nulo, só mede. */
    private fun draw(c: Canvas?, q: Quote, s: AppSettings, scale: Float = 1f): Float {
        c?.scale(scale, scale)
        val t = QuoteMath.totals(q, s)
        var y = PAD
        val title = paint(54f, true, ACCENT)
        val h2 = paint(34f, true)
        val body = paint(32f)
        val muted = paint(28f, color = Color.parseColor("#757575"))
        val right = { p: Paint -> Paint(p).apply { textAlign = Paint.Align.RIGHT } }

        c?.drawColor(Color.WHITE)
        val brand = s.businessName.ifBlank { "Orçamento de impressão 3D" }
        y += 54f; c?.drawText(brand, PAD, y, title)
        val contact = listOf(s.businessPhone, s.businessInstagram).filter { it.isNotBlank() }.joinToString("  •  ")
        if (contact.isNotBlank()) { y += 40f; c?.drawText(contact, PAD, y, muted) }
        y += 56f
        c?.drawText("Orçamento nº ${q.id}", PAD, y, h2)
        c?.drawText(q.createdAt.date(), W - PAD, y, right(muted))
        y += 44f; c?.drawText("Cliente: ${q.clientName}", PAD, y, body)
        if (q.clientPhone.isNotBlank()) { y += 40f; c?.drawText(q.clientPhone, PAD, y, muted) }
        y += 36f
        c?.drawRect(PAD, y, W - PAD, y + 3f, Paint().apply { color = ACCENT })
        y += 40f

        q.items().forEach { item ->
            val bmp = thumb(item.imageUrl)
            val rowTop = y
            var textX = PAD
            if (bmp != null) {
                c?.drawBitmap(bmp, null, RectF(PAD, rowTop, PAD + 110f, rowTop + 110f), null)
                textX = PAD + 130f
            }
            y += 36f
            c?.drawText(item.name.take(38), textX, y, h2)
            y += 40f
            c?.drawText("${item.qty} × ${item.unitPrice.brl()}", textX, y, body)
            c?.drawText((item.qty * item.unitPrice).brl(), W - PAD, y, right(h2))
            y = maxOf(y, if (bmp != null) rowTop + 110f else y) + 28f
            c?.drawLine(PAD, y, W - PAD, y, Paint().apply { color = Color.parseColor("#E0E0E0"); strokeWidth = 2f })
            y += 24f
        }

        fun line(label: String, value: String, p: Paint = body) {
            y += 44f; c?.drawText(label, PAD, y, p); c?.drawText(value, W - PAD, y, right(p))
        }
        line("Subtotal (${t.pieces} peça${if (t.pieces == 1) "" else "s"})", t.subtotal.brl())
        if (t.discount > 0.004) line("Desconto (${t.discountPct.pct()})", "− " + t.discount.brl())
        if (t.shipping > 0.004) line("Frete / entrega", t.shipping.brl())
        y += 16f
        line("TOTAL", t.total.brl(), paint(48f, true, ACCENT))
        y += 40f
        if (q.notes.isNotBlank()) {
            q.notes.lines().forEach { l -> y += 38f; c?.drawText(l.take(60), PAD, y, body) }
            y += 16f
        }
        val footer = s.quoteFooter.replace("7 dias", "${q.validDays} dias")
        footer.chunked(62).forEach { l -> y += 36f; c?.drawText(l, PAD, y, muted) }
        return y + PAD
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "share").apply { mkdirs() }
    private fun fileName(q: Quote) = "orcamento_${q.id}_${q.clientName.replace(Regex("[^A-Za-z0-9]+"), "_")}"

    fun png(ctx: Context, q: Quote, s: AppSettings): File {
        val h = draw(null, q, s)
        val bmp = Bitmap.createBitmap(W.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), q, s)
        val f = File(dir(ctx), fileName(q) + ".png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    fun pdf(ctx: Context, q: Quote, s: AppSettings): File {
        val scale = 595f / W // A4 em pontos
        val h = draw(null, q, s) * scale
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, maxOf(842, h.toInt()), 1).create())
        draw(page.canvas, q, s, scale)
        doc.finishPage(page)
        val f = File(dir(ctx), fileName(q) + ".pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun share(ctx: Context, f: File, mime: String, pkg: String? = null) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null) setPackage(pkg)
        }
        runCatching { ctx.startActivity(if (pkg != null) i else Intent.createChooser(i, "Enviar orçamento")) }
            .onFailure { if (pkg != null) share(ctx, f, mime, null) }
    }

    fun shareText(ctx: Context, text: String, mime: String = "text/plain", name: String = "export.csv") {
        val f = File(dir(ctx), name).apply { writeText("\uFEFF" + text) }
        share(ctx, f, mime)
    }

    fun whatsappText(q: Quote, s: AppSettings): String {
        val t = QuoteMath.totals(q, s)
        return buildString {
            appendLine("Olá ${q.clientName}! Segue o orçamento${if (s.businessName.isNotBlank()) " da ${s.businessName}" else ""}:")
            appendLine()
            q.items().forEach { appendLine("• ${it.qty}x ${it.name} — ${(it.qty * it.unitPrice).brl()}") }
            if (t.discount > 0.004) appendLine("Desconto: −${t.discount.brl()}")
            if (t.shipping > 0.004) appendLine("Frete: ${t.shipping.brl()}")
            appendLine()
            append("*Total: ${t.total.brl()}*")
        }
    }

    fun openWhatsApp(ctx: Context, phone: String, text: String) {
        val digits = phone.filter { it.isDigit() }.let { if (it.length in 10..11) "55$it" else it }
        val uri = Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}
