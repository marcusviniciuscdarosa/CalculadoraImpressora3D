package com.calc3d.app.ui.quotes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteMath
import com.calc3d.app.data.QuoteStatus
import com.calc3d.app.data.toJson
import com.calc3d.app.data.withImages
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.components.EmptyState
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.ui.components.Pill
import com.calc3d.app.ui.components.ProjectImage
import com.calc3d.app.ui.components.StatLine
import com.calc3d.app.ui.theme.Positive
import com.calc3d.app.util.QuoteExporter
import com.calc3d.app.util.brl
import com.calc3d.app.util.date
import com.calc3d.app.util.pct
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun statusColor(s: QuoteStatus): Color = when (s) {
    QuoteStatus.DRAFT -> Color(0xFF9E9E9E)
    QuoteStatus.SENT -> Color(0xFF1E88E5)
    QuoteStatus.APPROVED -> Color(0xFFFFB300)
    QuoteStatus.PRODUCED -> Color(0xFF8E24AA)
    QuoteStatus.DELIVERED -> Color(0xFF43A047)
    QuoteStatus.CANCELED -> Color(0xFFE53935)
}

@Composable
fun QuotesScreen(vm: MainViewModel, contentPadding: PaddingValues, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val settings by vm.settings.collectAsState()
    val projects by vm.projects.collectAsState()
    val projectImages = remember(projects) { projects.associate { it.id to it.imageUrl } }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = quotes.filter { (filter == null || it.status.name == filter) && it.clientName.contains(query.trim(), true) }
        .sortedWith(compareBy({ com.calc3d.app.domain.ColorNames.normalize(it.clientName) }, { -it.createdAt }))
    val openTotal = quotes.filter { it.status == QuoteStatus.APPROVED || it.status == QuoteStatus.PRODUCED }
        .sumOf { QuoteMath.totals(it, settings).total }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Buscar cliente") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true, shape = RoundedCornerShape(28.dp))
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(filter == null, { filter = null }, { Text("Todos") }) }
                items(QuoteStatus.entries) { s -> FilterChip(filter == s.name, { filter = s.name }, { Text(s.label) }) }
            }
        }
        if (openTotal > 0) item {
            Text("A receber (aprovados + produzidos): ${openTotal.brl()}", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shown.isEmpty()) item {
            EmptyState(Icons.AutoMirrored.Outlined.ReceiptLong, "Nenhum orçamento",
                "Na calculadora, toque em “Orçamento” para adicionar a peça a um cliente.")
        }
        items(shown, key = { it.id }) { q ->
            val t = QuoteMath.totals(q, settings)
            val items = q.items().withImages(projectImages)
            Card(onClick = { onOpen(q.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProjectImage(items.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: "", Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(q.clientName, style = MaterialTheme.typography.titleMedium)
                        Text(items.joinToString(" • ") { "${it.qty}× ${it.name}" }.ifBlank { "Sem itens" },
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Pill(q.status.label, statusColor(q.status).copy(alpha = 0.25f))
                            Text(q.createdAt.date(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(t.total.brl(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteDetailScreen(vm: MainViewModel, quoteId: Long, contentPadding: PaddingValues, onDeleted: () -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val settings by vm.settings.collectAsState()
    val projects by vm.projects.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val stored = quotes.firstOrNull { it.id == quoteId }
    var draft by remember(quoteId) { mutableStateOf<Quote?>(null) }
    if (draft == null && stored != null) draft = stored
    val q = draft ?: return
    // baixa de estoque vem do banco; nada é gravado sem o botão Salvar
    val live = stored ?: q
    val dirty = stored == null || q.copy(updatedAt = 0, stockDeducted = false) != stored.copy(updatedAt = 0, stockDeducted = false)
    var askDiscard by remember { mutableStateOf(false) }
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var leaving by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = dirty && !leaving) { askDiscard = true }
    // sai da tela depois que o BackHandler for desligado
    fun exit() { leaving = true; scope.launch { delay(60); backDispatcher?.onBackPressed() } }
    fun save(then: () -> Unit = {}) = vm.commitQuote(q) { draft = null; then() }

    var pickProject by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val items = q.items()
    val t = QuoteMath.totals(q, settings)
    // só para mostrar e enviar: não altera o orçamento
    val withPhotos = items.withImages(remember(projects) { projects.associate { it.id to it.imageUrl } })
    var preparing by remember { mutableStateOf(false) }
    var failed by remember(quoteId) { mutableStateOf(emptyList<String>()) }
    // sem imagem cadastrada ou que não abriu no último envio
    val missing = withPhotos.filter { it.imageUrl.isBlank() || it.name in failed }.map { it.name }.distinct()
    fun send(mime: String, pkg: String?, make: suspend (Quote) -> QuoteExporter.Images) {
        preparing = true
        scope.launch {
            try {
                val out = withContext(Dispatchers.IO) { make(q.copy(itemsJson = withPhotos.toJson())) }
                failed = out.missing
                QuoteExporter.share(ctx, out.files, mime, pkg)
                if (pkg != null && q.status == QuoteStatus.DRAFT) draft = (draft ?: q).copy(status = QuoteStatus.SENT)
            } catch (e: java.io.IOException) {
                vm.toast("Não consegui preparar o orçamento: ${e.message}")
            } finally { preparing = false }
        }
    }

    Column(Modifier.fillMaxSize().padding(contentPadding)) {
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(q.clientName, { draft = q.copy(clientName = it) }, Modifier.weight(1f), label = { Text("Cliente") }, singleLine = true)
                com.calc3d.app.ui.components.PhoneField(q.clientPhone, { draft = q.copy(clientPhone = it) }, Modifier.weight(1f), label = "WhatsApp")
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QuoteStatus.entries) { s ->
                    FilterChip(q.status == s, { draft = q.copy(status = s) }, { Text(s.label) })
                }
            }
            if (q.status != live.status) Text("Status “${q.status.label}” será aplicado ao salvar." +
                if (q.status == QuoteStatus.PRODUCED && !live.stockDeducted) " O filamento será descontado do estoque." else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (q.status == QuoteStatus.PRODUCED || q.status == QuoteStatus.APPROVED) {
                Spacer(Modifier.size(6.dp))
                com.calc3d.app.ui.settings.PrinterPicker(vm, q.printerId, { draft = q.copy(printerId = it) }, Modifier.fillMaxWidth())
            }
            if (live.stockDeducted) Text("Filamento já descontado do estoque.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Text("Itens", style = MaterialTheme.typography.titleMedium) }
        items(items.size) { i ->
            val it0 = items[i]
            var priceText by remember(quoteId, i, items.size) { mutableStateOf(it0.unitPrice.trimNum()) }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProjectImage(withPhotos[i].imageUrl, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(it0.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("custo ${it0.unitCost.brl()}/un", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                val l = items.toMutableList(); l[i] = it0.copy(qty = maxOf(1, it0.qty - 1)); draft = q.copy(itemsJson = l.toJson())
                            }) { Icon(Icons.Outlined.Remove, null) }
                            Text("${it0.qty}", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = {
                                val l = items.toMutableList(); l[i] = it0.copy(qty = it0.qty + 1); draft = q.copy(itemsJson = l.toJson())
                            }) { Icon(Icons.Outlined.Add, null) }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        NumField("R$/un", priceText, { v ->
                            priceText = v
                            v.toNum()?.let { n -> val l = items.toMutableList(); l[i] = it0.copy(unitPrice = n); draft = q.copy(itemsJson = l.toJson()) }
                        }, Modifier.width(110.dp))
                        IconButton(onClick = {
                            val l = items.toMutableList(); l.removeAt(i); draft = q.copy(itemsJson = l.toJson())
                        }) { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { pickProject = true }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Text(" Adicionar peça do portfólio") }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    var ship by remember(quoteId) { mutableStateOf(q.shipping.trimNum()) }
                    NumField("Frete/entrega", ship, { v -> ship = v; draft = q.copy(shipping = v.toNum() ?: 0.0) }, Modifier.fillMaxWidth(), suffix = "R$")
                    var validText by remember(quoteId) { mutableStateOf(q.validDays.toString()) }
                    NumField("Validade", validText, { v -> validText = v; v.toIntOrNull()?.let { n -> draft = q.copy(validDays = n) } },
                        Modifier.fillMaxWidth(), suffix = "dias", decimal = false)
                    OutlinedTextField(q.notes, { draft = q.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text("Observações para o cliente") }, minLines = 2)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    StatLine("Subtotal (${t.pieces} peça${if (t.pieces == 1) "" else "s"})", t.subtotal.brl())
                    if (t.shipping > 0.004) StatLine("Frete", t.shipping.brl())
                    Spacer(Modifier.size(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Text("Total", style = MaterialTheme.typography.titleLarge)
                        Text(t.total.brl(), style = MaterialTheme.typography.headlineMedium)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    StatLine("Seu custo", t.cost.brl())
                    StatLine("Seu lucro", t.profit.brl(), strong = true, color = if (t.profit >= 0) Positive else MaterialTheme.colorScheme.error)
                }
            }
        }
        item {
            Text("Enviar ao cliente", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    send("image/*", "com.whatsapp") { QuoteExporter.images(ctx, it, settings) }
                }, Modifier.weight(1f), enabled = !preparing) {
                    Icon(Icons.Outlined.Image, null); Text(if (items.size > 1) " Imagens" else " Imagem")
                }
                FilledTonalButton(onClick = {
                    send("application/pdf", null) { QuoteExporter.pdf(ctx, it, settings) }
                }, Modifier.weight(1f), enabled = !preparing) { Icon(Icons.Outlined.PictureAsPdf, null); Text(" PDF") }
            }
            if (preparing) Text("Preparando as imagens…", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (items.size > 1) Text("Imagens: o resumo com o total e uma foto por item, enviados juntos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (missing.isNotEmpty() && !preparing) Text("Sem imagem: ${missing.joinToString()}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = {
                QuoteExporter.openWhatsApp(ctx, q.clientPhone, QuoteExporter.whatsappText(q, settings))
                if (q.status == QuoteStatus.DRAFT) draft = q.copy(status = QuoteStatus.SENT)
            }, Modifier.fillMaxWidth()) { Icon(Icons.AutoMirrored.Outlined.Chat, null); Text(" Mensagem de texto no WhatsApp") }
        }
        item {
            TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) {
                Text("Excluir orçamento", color = MaterialTheme.colorScheme.error)
            }
        }
    }
        // barra de salvar: única forma de gravar o orçamento
        androidx.compose.material3.Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (dirty) "Alterações não salvas" else "Tudo salvo", style = MaterialTheme.typography.bodyMedium,
                    color = if (dirty) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f))
                androidx.compose.material3.Button(onClick = { save() }, enabled = dirty) {
                    Icon(Icons.Outlined.Save, null); Text(" Salvar")
                }
            }
        }
    }

    if (pickProject) {
        var search by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pickProject = false },
            title = { Text("Escolher peça") },
            text = {
                Column {
                    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Buscar") }, singleLine = true)
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(projects.filter { it.name.contains(search, true) }.sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.name) }, key = { it.id }) { p ->
                            Row(Modifier.fillMaxWidth().clickable {
                                draft = q.copy(itemsJson = (items + vm.projectAsQuoteItem(p)).toJson()); pickProject = false
                            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProjectImage(p.imageUrl, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                                Text(p.name, Modifier.weight(1f), maxLines = 1)
                                Text(p.unitPrice.brl(), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickProject = false }) { Text("Fechar") } },
        )
    }
    if (askDiscard) AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text("Salvar alterações?") },
        text = { Text("Você alterou este orçamento. Sem salvar, as mudanças são descartadas.") },
        confirmButton = { TextButton(onClick = { askDiscard = false; save { exit() } }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = { askDiscard = false; exit() }) { Text("Descartar") } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir orçamento de ${q.clientName}?") },
        text = { Text("Esta ação não pode ser desfeita (a não ser restaurando um backup).") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteQuote(live); onDeleted() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}
