package com.calc3d.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.calc3d.app.data.AppSettings
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteItem
import com.calc3d.app.data.QuoteMath
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit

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

    /** Carrega a imagem do aparelho ou da internet (MakerWorld), usando o cache do app. */
    private suspend fun load(ctx: Context, url: String, px: Int): Bitmap? {
        if (url.isBlank()) return null
        val req = ImageRequest.Builder(ctx).data(if (url.startsWith("/")) File(url) else url)
            .size(px).scale(Scale.FILL).precision(Precision.INEXACT).allowHardware(false).build()
        return withTimeoutOrNull(20_000) { ctx.imageLoader.execute(req).drawable?.toBitmap() }
    }

    /** Uma imagem por item, na mesma ordem (nulo = sem imagem ou não carregou). */
    private suspend fun loadAll(ctx: Context, items: List<QuoteItem>): List<Bitmap?> = coroutineScope {
        val px = if (items.size == 1) W.toInt() else 220
        items.map { async { load(ctx, it.imageUrl, px) } }.awaitAll()
    }

    /** Preenche [dst] cortando as sobras pelo centro, sem distorcer. */
    private fun Canvas.cover(b: Bitmap, dst: RectF) {
        val k = minOf(b.width / dst.width(), b.height / dst.height())
        val w = (dst.width() * k).toInt(); val h = (dst.height() * k).toInt()
        val x = (b.width - w) / 2; val y = (b.height - h) / 2
        drawBitmap(b, Rect(x, y, x + w, y + h), dst, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun fit(text: String, p: Paint, width: Float): String =
        TextUtils.ellipsize(text, TextPaint(p), width, TextUtils.TruncateAt.END).toString()

    /** Altura da foto com [width] de largura, mantendo a proporção até o limite de um retrato 4:5. */
    private fun photoHeight(b: Bitmap, width: Float) = (width * b.height / b.width).coerceIn(width * 0.5f, width * 1.25f)

    /** Desenha e devolve a altura usada. Se canvas for nulo, só mede. */
    private fun draw(c: Canvas?, q: Quote, s: AppSettings, photos: List<Bitmap?>, scale: Float = 1f): Float {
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

        val items = q.items()
        // item único: foto grande no próprio orçamento
        val hero = photos.singleOrNull()
        if (hero != null) {
            val h = photoHeight(hero, W - 2 * PAD)
            c?.cover(hero, RectF(PAD, y, W - PAD, y + h))
            y += h + 32f
        }
        items.forEachIndexed { i, item ->
            val bmp = if (hero != null) null else photos.getOrNull(i)
            val rowTop = y
            var textX = PAD
            if (bmp != null) {
                c?.cover(bmp, RectF(PAD, rowTop, PAD + 110f, rowTop + 110f))
                textX = PAD + 130f
            }
            y += 36f
            c?.drawText(fit(item.name, h2, W - PAD - textX), textX, y, h2)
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

    /** Nome novo a cada envio, para o WhatsApp não reaproveitar a imagem de um envio anterior. Apaga os de mais de um dia. */
    private fun newFile(ctx: Context, name: String): File {
        val d = dir(ctx)
        val old = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        d.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        return File(d, name)
    }

    private fun fileName(q: Quote) = "orcamento_${q.id}_${q.clientName.replace(Regex("[^A-Za-z0-9]+"), "_")}"

    /** Resultado do preparo: arquivos na ordem de envio e nomes dos itens cuja imagem não pôde ser carregada. */
    class Images(val files: List<File>, val missing: List<String>)

    /**
     * Um item: uma imagem só, com a foto grande. Vários: o resumo e depois uma foto por item, para o WhatsApp
     * juntar em álbum. Nome e preço vão escritos na foto porque a legenda se repetiria em todas.
     */
    suspend fun images(ctx: Context, q: Quote, s: AppSettings): Images {
        val items = q.items()
        val thumbs = loadAll(ctx, items)
        val stamp = System.currentTimeMillis()
        val files = mutableListOf(png(ctx, q, s, thumbs, stamp))
        if (items.size > 1) items.forEachIndexed { i, item ->
            if (thumbs[i] == null) return@forEachIndexed
            // uma por vez, para não ocupar memória com todas as fotos grandes
            val photo = load(ctx, item.imageUrl, W.toInt()) ?: thumbs[i]!!
            files += card(ctx, item, photo, "${fileName(q)}_${stamp}_item${i + 1}.jpg")
        }
        return Images(files, missing(items, thumbs))
    }

    private fun missing(items: List<QuoteItem>, photos: List<Bitmap?>) =
        items.filterIndexed { i, _ -> photos[i] == null }.map { it.name }

    /** Foto do item com nome, quantidade e preço embaixo. */
    private fun card(ctx: Context, item: QuoteItem, photo: Bitmap, name: String): File {
        val ph = photoHeight(photo, W)
        val bmp = Bitmap.createBitmap(W.toInt(), (ph + 200f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.cover(photo, RectF(0f, 0f, W, ph))
        val title = paint(48f, true)
        c.drawText(fit(item.name, title, W - 2 * PAD), PAD, ph + 80f, title)
        c.drawText("${item.qty} × ${item.unitPrice.brl()}", PAD, ph + 150f, paint(38f, color = Color.parseColor("#757575")))
        c.drawText((item.qty * item.unitPrice).brl(), W - PAD, ph + 150f,
            paint(48f, true, ACCENT).apply { textAlign = Paint.Align.RIGHT })
        val f = newFile(ctx, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        return f
    }

    private fun png(ctx: Context, q: Quote, s: AppSettings, photos: List<Bitmap?>, stamp: Long): File {
        val h = draw(null, q, s, photos)
        val bmp = Bitmap.createBitmap(W.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), q, s, photos)
        val f = newFile(ctx, "${fileName(q)}_$stamp.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    suspend fun pdf(ctx: Context, q: Quote, s: AppSettings): Images {
        val items = q.items()
        val photos = loadAll(ctx, items)
        val scale = 595f / W // A4 em pontos
        val h = draw(null, q, s, photos) * scale
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, maxOf(842, h.toInt()), 1).create())
        draw(page.canvas, q, s, photos, scale)
        doc.finishPage(page)
        val f = newFile(ctx, fileName(q) + ".pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return Images(listOf(f), missing(items, photos))
    }

    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun share(ctx: Context, f: File, mime: String, pkg: String? = null) = share(ctx, listOf(f), mime, pkg)

    /** Vários arquivos vão num envio só: é assim que o WhatsApp os agrupa em álbum. */
    fun share(ctx: Context, files: List<File>, mime: String, pkg: String? = null) {
        val i = Intent(if (files.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = mime
            if (files.size == 1) putExtra(Intent.EXTRA_STREAM, uri(ctx, files[0]))
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { uri(ctx, it) }))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null) setPackage(pkg)
        }
        runCatching { ctx.startActivity(if (pkg != null) i else Intent.createChooser(i, "Enviar orçamento")) }
            .onFailure { if (pkg != null) share(ctx, files, mime, null) }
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
