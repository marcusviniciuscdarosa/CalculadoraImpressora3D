package com.calc3d.app.ui.portfolio

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.calc3d.app.util.dateTime
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.Project
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.calc.AddToQuoteDialog
import com.calc3d.app.ui.calc.ProjectMetaFields
import com.calc3d.app.ui.components.EmptyState
import com.calc3d.app.ui.components.CustomTag
import com.calc3d.app.ui.components.Pill
import com.calc3d.app.ui.components.ProjectImage
import com.calc3d.app.ui.components.StatLine
import com.calc3d.app.util.brl
import com.calc3d.app.util.date
import com.calc3d.app.util.hoursLabel
import com.calc3d.app.util.pct
import com.calc3d.app.util.priceRangeLabel
import com.calc3d.app.util.trimNum
import java.text.Normalizer

private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

/**
 * Portfólio (ou o conteúdo de uma coleção, se collectionId != null).
 * Grade de 6 colunas: coleção ocupa 3 (2 por linha), projeto ocupa 2 (3 por linha).
 */
@Composable
fun PortfolioScreen(
    vm: MainViewModel, contentPadding: PaddingValues, onOpenProject: (Long) -> Unit,
    onOpenCollection: (Long) -> Unit = {}, collectionId: Long? = null, onCollectionDeleted: () -> Unit = {},
) {
    val projects by vm.projects.collectAsState()
    val collections by vm.collections.collectAsState()
    val summaries by vm.summaries.collectAsState()
    val stockAverage by vm.stockAverage.collectAsState()
    val settings by vm.settings.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) } // 0 todos, 1 unitária, 2 bandeja, 3 com link
    var renaming by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val q = norm(query.trim())
    val searching = q.isNotEmpty() || filter != 0
    val colIds = collections.map { it.id }.toSet()
    val current = collectionId?.let { id -> collections.firstOrNull { it.id == id } }
    val pool = when {
        collectionId != null -> projects.filter { it.collectionId == collectionId }
        searching -> projects                                     // busca: procura em tudo
        else -> projects.filter { it.collectionId == 0L || it.collectionId !in colIds } // raiz: fora de coleções
    }
    val shown = pool.filter { p ->
        (q.isEmpty() || norm(p.name + " " + p.description + " " + p.tags).contains(q)) &&
            when (filter) { 1 -> !p.isTray; 2 -> p.isTray; 3 -> p.makerWorldUrl.isNotBlank(); else -> true }
    }.sortedBy { norm(it.name) }
    val shownCollections = if (collectionId != null) emptyList()
        else collections.filter { filter == 0 && (q.isEmpty() || norm(it.description).contains(q)) }.sortedBy { norm(it.description) }
    val byCollection = projects.groupBy { it.collectionId }

    LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 88.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary)
                    Text("  ${current.description}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { syncing = true }) { Icon(Icons.Outlined.Sync, "Sincronizar com MakerWorld") }
                    IconButton(onClick = { renaming = true }) { Icon(Icons.Outlined.Edit, "Renomear coleção") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Excluir coleção") }
                }
                if (current != null) Text(
                    when {
                        current.sourceUrl.isBlank() -> "Coleção só do app. Toque em ⟳ para vincular a uma coleção do MakerWorld."
                        current.lastSyncAt > 0 -> "Vinculada ao MakerWorld • sincronizada em ${current.lastSyncAt.dateTime()}"
                        else -> "Vinculada ao MakerWorld"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(if (current != null) "Buscar nesta coleção" else "Buscar no portfólio") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, null) } },
                    shape = RoundedCornerShape(28.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val labels = listOf("Todos (${pool.size})", "Peça única", "Bandeja", "Com link MakerWorld")
                    items(labels.size) { i -> FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(labels[i]) }) }
                }
            }
        }
        items(shownCollections, key = { "c" + it.id }, span = { GridItemSpan(3) }) { c ->
            CollectionTile(c, byCollection[c.id].orEmpty()) { onOpenCollection(c.id) }
        }
        if (shown.isEmpty() && shownCollections.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.PhotoLibrary,
                if (pool.isEmpty() && !searching) (if (current != null) "Coleção vazia" else "Portfólio vazio") else "Nada encontrado",
                if (pool.isEmpty() && !searching) "Toque em + Novo para adicionar um projeto." else "Tente outro termo de busca.")
        }
        items(shown, key = { it.id }, span = { GridItemSpan(2) }) { p ->
            // recalcula a faixa só quando o projeto, os filamentos ou os padrões mudam
            val price = remember(p, summaries, stockAverage, settings) { priceRangeLabel(vm.versionPrices(p)) }
            ProjectCard(p, price) { onOpenProject(p.id) }
        }
    }

    if (syncing && current != null) SyncCollectionsDialog(vm, only = current, onDismiss = { syncing = false })
    if (renaming && current != null) CollectionNameDialog(current.description, "Renomear coleção",
        onSave = { vm.renameCollection(current, it); renaming = false }, onDismiss = { renaming = false })
    if (confirmDelete && current != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir a coleção “${current.description}”?") },
        text = { Text("Os projetos não são apagados: voltam para o portfólio, fora de coleções.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteCollection(current); onCollectionDeleted() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}

/** Capa da coleção: grade 2×2 com os 4 projetos mais recentes; nome e quantidade por cima. */
@Composable
private fun CollectionTile(c: com.calc3d.app.data.ProjectCollection, items: List<Project>, onClick: () -> Unit) {
    val recent = items.sortedByDescending { it.updatedAt }.take(4)
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable(onClick = onClick)
        .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            for (row in 0 until 2) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (col in 0 until 2) {
                    val p = recent.getOrNull(row * 2 + col)
                    Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        if (p != null) ProjectImage(p.imageUrl, Modifier.fillMaxSize())
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Folder, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(" ${c.description}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${items.size} projeto(s)", color = Color.White, fontSize = 11.sp)
        }
    }
}

@Composable
fun CollectionNameDialog(initial: String, title: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, label = { Text("Descrição") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Seletor de coleção (Nenhuma, coleções em ordem alfabética, Nova coleção…). */
@Composable
fun CollectionPicker(vm: MainViewModel, selected: Long, onSelect: (Long) -> Unit) {
    val collections by vm.collections.collectAsState()
    var open by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val label = collections.firstOrNull { it.id == selected }?.description ?: "Nenhuma"
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp)); Text("  Coleção: $label", maxLines = 1)
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }) {
            androidx.compose.material3.DropdownMenuItem(text = { Text("Nenhuma") }, onClick = { open = false; onSelect(0) })
            collections.sortedBy { norm(it.description) }.forEach { c ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(c.description) }, onClick = { open = false; onSelect(c.id) },
                    leadingIcon = { Icon(Icons.Outlined.Folder, null) })
            }
            androidx.compose.material3.DropdownMenuItem(text = { Text("Nova coleção…") }, onClick = { open = false; creating = true },
                leadingIcon = { Icon(Icons.Outlined.Add, null) })
        }
    }
    if (creating) CollectionNameDialog("", "Nova coleção", onSave = { d -> creating = false; vm.createCollection(d) { onSelect(it) } },
        onDismiss = { creating = false })
}

@Composable
private fun ProjectCard(p: Project, price: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable(onClick = onClick)) {
        ProjectImage(p.imageUrl, Modifier.fillMaxSize())
        val versions = remember(p.versionsJson) { p.versions() }
        // selos pequenos no canto
        val tags = listOfNotNull(
            "${p.pieces}pç".takeIf { p.isTray },
            versions.size.takeIf { it > 1 }?.let { "${it}v" },
        )
        Column(Modifier.align(Alignment.TopStart).padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (tags.isNotEmpty()) Text(tags.joinToString(" · "), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 1.dp))
            // o projeto tem versão criada no app com outras cores
            if (versions.any { it.custom }) CustomTag()
        }
        // nome e preço sobre um degradê, para ler em cima de qualquer foto
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 4.dp),
        ) {
            Text(p.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(price, color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2)
        }
    }
}

@Composable
fun ProjectDetailScreen(
    vm: MainViewModel, projectId: Long, contentPadding: PaddingValues,
    onEditInCalc: () -> Unit, onDeleted: () -> Unit, onOpenQuote: (Long) -> Unit,
) {
    val projects by vm.projects.collectAsState()
    val quotes by vm.quotes.collectAsState()
    val p = projects.firstOrNull { it.id == projectId } ?: return
    val ctx = LocalContext.current
    var editMeta by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addQuote by remember { mutableStateOf(false) }
    var manageVersions by remember { mutableStateOf(false) }
    var registering by remember { mutableStateOf(false) }
    var fetched by remember { mutableStateOf<com.calc3d.app.util.WebMeta?>(null) }
    val input = p.input()
    var editPrice by remember { mutableStateOf(false) }
    val priceAlert = remember(p.inputJson) { input?.let { com.calc3d.app.domain.CostEngine.priceAlert(it) } }
    val suggested = vm.suggestedPrice(p)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
        ProjectImage(p.imageUrl, Modifier.fillMaxWidth().aspectRatio(1.3f))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(p.name, style = MaterialTheme.typography.headlineMedium)
            if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(if (p.isTray) "Bandeja • ${p.pieces} peças" else "Peça única")
                Pill("Atualizado ${p.updatedAt.date()}")
                if (p.imported) Pill("Importado da planilha")
            }
            VersionSelector(vm, p, onManage = { manageVersions = true })
            priceAlert?.let { a ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Warning, null, Modifier.size(20.dp))
                            Text("  Preço praticado abaixo do sugerido", style = MaterialTheme.typography.titleSmall)
                        }
                        Text("O filamento ficou mais caro: o sugerido subiu de ${a.suggestedBefore.brl()} para ${a.suggested.brl()}, " +
                            "e você pratica ${a.practiced.brl()}.", style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp, end = 8.dp))
                        TextButton(onClick = { editPrice = true }, modifier = Modifier.align(Alignment.End),
                            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text("Rever preço") }
                    }
                }
            }
            CollectionPicker(vm, p.collectionId) { vm.setProjectCollection(p, it) }
            if (p.makerWorldUrl.isNotBlank()) OutlinedButton(
                onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.makerWorldUrl))) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null); Text("  Abrir no MakerWorld") }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(16.dp).fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        val profit = p.unitPrice - p.unitCost
                        Text("Preço praticado", style = MaterialTheme.typography.labelMedium)
                        com.calc3d.app.ui.components.EditablePrice(p.unitPrice, MaterialTheme.typography.headlineMedium) { editPrice = true }
                        if (p.unitCost > 0) Text("margem ${(profit / p.unitCost).pct()}", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Custo ${p.unitCost.brl()}", style = MaterialTheme.typography.titleSmall)
                        Text("Sugerido ${suggested.brl()}", style = MaterialTheme.typography.titleSmall)
                        Text("Lucro ${(p.unitPrice - p.unitCost).brl()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (p.grams > 0 || p.hours > 0) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    StatLine(if (p.isTray) "Plástico da bandeja" else "Plástico", "${p.grams.trimNum()} g")
                    StatLine(if (p.isTray) "Tempo da bandeja" else "Tempo", p.hours.hoursLabel())
                    input?.filaments?.forEach { f ->
                        StatLine("  ${f.label}", if (f.grams > 0) "${f.grams.trimNum()} g" else "${f.pricePerKg.brl()}/kg")
                    }
                    if (p.isTray && p.pieces > 0) StatLine("Preço da bandeja toda", (p.unitPrice * p.pieces).brl(), strong = true)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.loadProject(p); onEditInCalc() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Calculate, null); Text(" Recalcular")
                }
                FilledTonalButton(onClick = { addQuote = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.AddShoppingCart, null); Text(" Orçamento")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editMeta = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Edit, null); Text(" Editar") }
                OutlinedButton(onClick = { vm.loadProject(p, asCopy = true); onEditInCalc() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.ContentCopy, null); Text(" Duplicar")
                }
            }
            if (input != null) OutlinedButton(onClick = { registering = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Print, null); Text("  Registrar impressão (baixa no estoque)")
            }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                Text("  Excluir projeto", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (editPrice) com.calc3d.app.ui.components.PracticedPriceDialog(vm.practicedPrice(p), suggested, p.unitCost,
        onSave = { vm.setPracticedPrice(p.id, it); editPrice = false }, onDismiss = { editPrice = false })
    if (editMeta) {
        var name by remember { mutableStateOf(p.name) }
        var desc by remember { mutableStateOf(p.description) }
        var url by remember { mutableStateOf(p.makerWorldUrl) }
        var img by remember { mutableStateOf(p.imageUrl) }
        AlertDialog(
            onDismissRequest = { editMeta = false },
            title = { Text("Editar projeto") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                ProjectMetaFields(name, { name = it }, desc, { desc = it }, url, { url = it }, img, { img = it })
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateProject(p.copy(name = name.trim(), description = desc.trim(), makerWorldUrl = url.trim(), imageUrl = img))
                editMeta = false
            }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { editMeta = false }) { Text("Cancelar") } },
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir “${p.name}”?") },
        text = { Text("O projeto sai do portfólio. Orçamentos que já usam esta peça não mudam.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteProject(p); onDeleted() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
    if (registering && input != null) com.calc3d.app.ui.settings.RegisterPrintDialog(vm,
        listOfNotNull(p.name, p.versions().firstOrNull { it.id == p.selectedVersion }?.title).joinToString(" • "), vm.resolveNow(input),
        onConfirm = { printer, times, used -> vm.registerPrint(p, printer, times, used) }, onDismiss = { registering = false })
    if (manageVersions) {
        if (p.makerWorldUrl.isBlank()) {
            AlertDialog(onDismissRequest = { manageVersions = false }, title = { Text("Sem link do MakerWorld") },
                text = { Text("Edite o projeto e informe a URL do MakerWorld para buscar as versões.") },
                confirmButton = { TextButton(onClick = { manageVersions = false; editMeta = true }) { Text("Editar") } })
        } else if (fetched == null) {
            com.calc3d.app.util.MakerWorldFetchDialog(p.makerWorldUrl, onResult = { m ->
                fetched = m
                // atualiza a imagem na hora, mesmo que você cancele a escolha das versões
                if (p.imageUrl.isBlank() && m.imageUrl.isNotBlank()) vm.updateProject(p.copy(imageUrl = m.imageUrl))
            }, onDismiss = { manageVersions = false })
        } else {
            val m = fetched!!
            val existing = p.versions().map { it.id }.toSet()
            var checked by remember { mutableStateOf(existing.ifEmpty { setOfNotNull(m.linkedVersionId ?: m.versions.firstOrNull()?.id) }) }
            AlertDialog(
                onDismissRequest = { manageVersions = false; fetched = null },
                title = { Text("Versões de “${p.name}”") },
                text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (m.versions.isEmpty()) Text("O MakerWorld não mostrou versões para este projeto.")
                    else com.calc3d.app.ui.calc.VersionChecklist(m.versions, checked,
                        { id -> checked = if (id in checked) checked - id else checked + id },
                        priceOf = { v -> vm.versionResult(p.input(), v).unitPrice })
                } },
                confirmButton = { TextButton(onClick = {
                    vm.setProjectVersions(p, m.versions.filter { it.id in checked }, m.linkedVersionId, m.imageUrl)
                    manageVersions = false; fetched = null
                }) { Text("Salvar") } },
                dismissButton = { TextButton(onClick = { manageVersions = false; fetched = null }) { Text("Cancelar") } },
            )
        }
    }
    if (addQuote) AddToQuoteDialog(quotes, onPick = { qid, client ->
        addQuote = false
        vm.addItemToQuote(qid, client, vm.projectAsQuoteItem(p)) { onOpenQuote(it) }
    }, onDismiss = { addQuote = false })
}

/** Link recebido via Compartilhar (MakerWorld app/navegador): busca nome, imagem e versões sozinho. */
@Composable
fun SharedLinkDialog(vm: MainViewModel, url: String, onCalculate: () -> Unit, onSaved: (Long) -> Unit) =
    NewProjectDialog(vm, url, 0, onDismiss = { vm.onSharedUrl(null) }, onCalculate = onCalculate, onSaved = onSaved)

/** Novo projeto (botão + Novo do portfólio ou link compartilhado). */
@Composable
fun NewProjectDialog(
    vm: MainViewModel, url: String, collectionId: Long, onDismiss: () -> Unit,
    onCalculate: () -> Unit, onSaved: (Long) -> Unit,
) {
    var collection by remember { mutableStateOf(collectionId) }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(url) }
    var img by remember { mutableStateOf("") }
    var meta by remember { mutableStateOf<com.calc3d.app.util.WebMeta?>(null) }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    fun chosen() = meta?.versions?.filter { it.id in checked }.orEmpty()
    fun prepare() {
        vm.newCalc()
        vm.edit { it.copy(name = name, description = desc, url = link, imageUrl = img, collectionId = collection) }
        vm.setCalcVersions(chosen(), meta?.linkedVersionId)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Inventory2, null) },
        title = { Text(if (url.isBlank()) "Novo projeto" else "Novo projeto do MakerWorld") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            ProjectMetaFields(name, { name = it }, desc, { desc = it }, link, { link = it }, img, { img = it },
                onMeta = { m ->
                    meta = m
                    val linked = m.linkedVersionId?.takeIf { id -> m.versions.any { it.id == id } }
                    checked = setOfNotNull(linked ?: m.versions.firstOrNull()?.id)
                })
            meta?.takeIf { it.versions.isNotEmpty() }?.let { m ->
                Spacer(Modifier.height(8.dp))
                com.calc3d.app.ui.calc.VersionChecklist(m.versions, checked,
                    { id -> checked = if (id in checked) checked - id else checked + id },
                    priceOf = { v -> vm.versionResult(null, v).unitPrice })
            }
            Spacer(Modifier.height(8.dp))
            CollectionPicker(vm, collection) { collection = it }
        } },
        confirmButton = {
            TextButton(onClick = { prepare(); onDismiss(); onCalculate() }) { Text("Calcular custo") }
        },
        dismissButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                prepare()
                vm.saveProject { id -> onDismiss(); onSaved(id) }
            }) { Text("Só salvar") }
        },
    )
}

/** Seletor de versão do item: cada linha mostra nome, tempo, peso e o preço calculado daquela versão. */
@Composable
private fun VersionSelector(vm: MainViewModel, p: Project, onManage: () -> Unit) {
    var deleting by remember { mutableStateOf<com.calc3d.app.data.ProjectVersion?>(null) }
    val versions = p.versions().sortedBy { norm(it.title) }
    val base = p.input()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Versão", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onManage) { Text(if (versions.isEmpty()) "Buscar versões" else "Gerenciar") }
            }
            if (versions.isEmpty()) Text("Este item não tem versões. Se o projeto no MakerWorld tiver vários arquivos de impressão, toque em Buscar versões.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            versions.forEach { v ->
                val selected = v.id == p.selectedVersion
                val r = if (selected) null else vm.versionResult(base, v)
                Row(Modifier.fillMaxWidth().clickable(enabled = !selected) { vm.selectVersion(p, v.id) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.RadioButton(selected, { vm.selectVersion(p, v.id) })
                    ProjectImage(v.imageUrl, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(v.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 2)
                        if (v.custom) CustomTag(Modifier.padding(vertical = 2.dp))
                        Text(listOfNotNull(v.hours.takeIf { it > 0 }?.hoursLabel(), v.grams.takeIf { it > 0 }?.let { "${it.trimNum()} g" })
                            .joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text((if (selected) p.unitPrice else r!!.unitPrice).brl(), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    if (v.custom) IconButton(onClick = { deleting = v }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Delete, "Excluir ${v.title}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    deleting?.let { v ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Excluir “${v.title}”?") },
            text = { Text("Só esta versão personalizada sai do portfólio. Orçamentos que já a usam não mudam.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.deleteCustomVersion(p, v.id) }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
}

@Suppress("unused") private val keepWidth = Modifier.width(0.dp)

/** Pergunta, uma por vez, se uma coleção do MakerWorld entra na coleção do app de mesmo nome ou fica separada. */
private class MergeAsker(private val vm: MainViewModel) {
    var asking by mutableStateOf<com.calc3d.app.data.ProjectCollection?>(null)
        private set
    private var answer = kotlinx.coroutines.CompletableDeferred<Boolean>()

    /** id da coleção do app em que mesclar; null = não há outra com o mesmo nome, ou é para manter separadas. */
    suspend fun mergeInto(title: String, url: String): Long? {
        val same = vm.sameNameCollection(title, url) ?: return null
        answer = kotlinx.coroutines.CompletableDeferred()
        asking = same
        try { return if (answer.await()) same.id else null } finally { asking = null }
    }
    fun reply(merge: Boolean) { answer.complete(merge) }
}

@Composable
private fun MergeQuestion(vm: MainViewModel, asker: MergeAsker) {
    val c = asker.asking ?: return
    val projects by vm.projects.collectAsState()
    AlertDialog(
        onDismissRequest = {},   // só sai escolhendo
        icon = { Icon(Icons.Outlined.Folder, null) },
        title = { Text("Já existe uma coleção “${c.description}”") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ela só existe no app e tem ${projects.count { it.collectionId == c.id }} projeto(s). A do MakerWorld tem o mesmo nome.")
                Text("Mesclar: os modelos do MakerWorld entram nela, e ela passa a ser sincronizada. O que você pôs à mão continua lá.",
                    style = MaterialTheme.typography.bodyMedium)
                Text("Manter separadas: a sua não muda, e a do MakerWorld vira outra coleção com o mesmo nome.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = { asker.reply(true) }) { Text("Mesclar") } },
        dismissButton = { TextButton(onClick = { asker.reply(false) }) { Text("Manter separadas") } },
    )
}

/** Importar uma coleção do MakerWorld para uma coleção do app. */
@Composable
fun ImportCollectionDialog(vm: MainViewModel, initialUrl: String, onDismiss: () -> Unit, onImported: (Long) -> Unit) {
    val projects by vm.projects.collectAsState()
    fun isProfile(u: String) = com.calc3d.app.util.isMakerWorldProfileCollections(u)
    fun isOne(u: String) = com.calc3d.app.util.isMakerWorldCollection(u)
    // só o link compartilhado para o app; a área de transferência não é lida
    val start = remember { initialUrl }
    var url by remember { mutableStateOf(start) }
    var loading by remember { mutableStateOf(isOne(start) || isProfile(start)) }
    // modo "minhas coleções": lista, escolha e fila de importação
    var refs by remember { mutableStateOf<List<com.calc3d.app.util.MwCollectionRef>?>(null) }
    var refsChecked by remember { mutableStateOf(setOf<Long>()) }
    var queue by remember { mutableStateOf<List<com.calc3d.app.util.MwCollectionRef>>(emptyList()) }
    var queueTotal by remember { mutableStateOf(0) }
    var lastCollectionId by remember { mutableStateOf<Long?>(null) }
    var coll by remember { mutableStateOf<com.calc3d.app.util.MwCollection?>(null) }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val asker = remember { MergeAsker(vm) }
    var importing by remember { mutableStateOf(false) }
    val have = projects.mapNotNull { com.calc3d.app.util.makerWorldModelId(it.makerWorldUrl) }.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Folder, null) },
        title = { Text("Importar coleção do MakerWorld") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (queueTotal == 0) OutlinedTextField(url, { v -> url = v.trim(); coll = null; refs = null; loading = isOne(url) || isProfile(url) },
                    label = { Text("Link da coleção ou de “Minhas coleções”") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { if (url.isNotEmpty()) IconButton(onClick = { url = ""; coll = null; refs = null; loading = false }) {
                        Icon(Icons.Outlined.Close, "Limpar") } },
                    supportingText = { Text("Uma coleção: …/collections/123-nome. Várias: …/@seu_usuario/collections") })
                // várias coleções: importa uma por vez
                if (queue.isNotEmpty()) {
                    val cur = queue.first()
                    Text("Importando ${queueTotal - queue.size + 1} de $queueTotal: ${cur.title}", style = MaterialTheme.typography.titleSmall)
                    androidx.compose.runtime.key(cur.id) {
                        com.calc3d.app.util.MakerWorldCollectionFetcher(cur.url) { c ->
                            val fixed = if (c.title.isBlank()) c.copy(title = cur.title) else c
                            scope.launch {
                                val into = asker.mergeInto(fixed.title, cur.url)
                                vm.importMakerWorldCollection(fixed, fixed.items, cur.url, into) { id -> lastCollectionId = id }.join()
                                queue = queue.drop(1)
                                if (queue.isEmpty()) onDismiss()
                            }
                        }
                    }
                } else if (loading && isProfile(url) && refs == null) com.calc3d.app.util.MakerWorldProfileCollectionsFetcher(url) { list ->
                    refs = list; loading = false; refsChecked = list.map { it.id }.toSet()
                    vm.rememberMakerWorldProfile(url)   // permite "Sincronizar tudo" depois
                } else if (loading && coll == null && isOne(url)) androidx.compose.runtime.key(url) {   // link editado: abre a página de novo
                    com.calc3d.app.util.MakerWorldCollectionFetcher(url) { c ->
                        coll = c; loading = false; checked = c.items.map { it.modelId }.toSet()
                    }
                }
                if (queue.isEmpty()) refs?.let { list ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${list.size} coleções", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { refsChecked = if (refsChecked.size == list.size) emptySet() else list.map { it.id }.toSet() }) {
                            Text(if (refsChecked.size == list.size) "Desmarcar" else "Marcar todas")
                        }
                    }
                    list.sortedBy { norm(it.title) }.forEach { r ->
                        Row(Modifier.fillMaxWidth().clickable { refsChecked = if (r.id in refsChecked) refsChecked - r.id else refsChecked + r.id }
                            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(r.id in refsChecked, { refsChecked = if (r.id in refsChecked) refsChecked - r.id else refsChecked + r.id })
                            Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp))
                            Text("  ${r.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${r.count}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                coll?.let { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.title.ifBlank { "Coleção" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            checked = if (checked.size == c.items.size) emptySet() else c.items.map { it.modelId }.toSet()
                        }) { Text(if (checked.size == c.items.size) "Desmarcar" else "Marcar todos") }
                    }
                    Text("${c.items.size} modelo(s)" + (if (c.total > c.items.size) " de ${c.total} (os demais não carregaram)" else "") +
                        ". Os projetos entram sem custo; abra cada um e toque em Buscar versões para calcular.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    c.items.sortedBy { norm(it.title) }.forEach { it0 ->
                        Row(Modifier.fillMaxWidth().clickable {
                            checked = if (it0.modelId in checked) checked - it0.modelId else checked + it0.modelId
                        }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Checkbox(it0.modelId in checked, {
                                checked = if (it0.modelId in checked) checked - it0.modelId else checked + it0.modelId
                            })
                            ProjectImage(it0.cover, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(it0.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                if (it0.modelId in have) Text("já no portfólio", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (refs != null) TextButton(enabled = refsChecked.isNotEmpty() && queue.isEmpty(), onClick = {
                queue = refs!!.filter { it.id in refsChecked }.sortedBy { norm(it.title) }; queueTotal = queue.size
            }) { Text(if (queue.isEmpty()) "Importar ${refsChecked.size} coleções" else "Importando…") }
            else TextButton(enabled = coll != null && checked.isNotEmpty() && !importing, onClick = {
                val c = coll ?: return@TextButton
                importing = true
                scope.launch {
                    val into = asker.mergeInto(c.title, url)
                    vm.importMakerWorldCollection(c, c.items.filter { it.modelId in checked }, url, into) { id -> onImported(id) }
                    onDismiss()
                }
            }) { Text("Importar ${checked.size}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
    MergeQuestion(vm, asker)
}


/**
 * Sincroniza com o MakerWorld: uma coleção (only) ou todas. Em "todas", se o app conhece sua página
 * "Minhas coleções", também traz coleções novas. Modelos novos entram; os removidos lá saem da coleção (sem apagar),
 * menos os que você pôs à mão.
 */
@Composable
fun SyncCollectionsDialog(vm: MainViewModel, only: com.calc3d.app.data.ProjectCollection?, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val collections by vm.collections.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var linkUrl by remember { mutableStateOf("") }                      // para vincular coleção só do app
    val profile = settings.makerWorldProfileUrl.takeIf { only == null && it.isNotBlank() }
    var listing by remember { mutableStateOf(profile != null) }          // lendo "Minhas coleções"
    var queue by remember { mutableStateOf<List<Pair<String, String>>?>(null) } // (url, nome)
    var total by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val results = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    val asker = remember { MergeAsker(vm) }
    // o link colado já é de outra coleção do app: não vincula duas coleções à mesma
    val taken = only?.let { o -> com.calc3d.app.data.CollectionSync.linked(collections.filter { it.id != o.id }, linkUrl) }

    fun start(list: List<Pair<String, String>>) { queue = list; total = list.size }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        when {
            only != null && only.sourceUrl.isNotBlank() -> start(listOf(only.sourceUrl to only.description))
            only == null && profile == null -> start(collections.filter { it.sourceUrl.isNotBlank() }.map { it.sourceUrl to it.description })
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.Sync, null) },
        title = { Text(if (only != null) "Sincronizar “${only.description}”" else "Sincronizar com MakerWorld") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (only != null && only.sourceUrl.isBlank() && queue == null) {
                    Text("Esta coleção ainda não está vinculada. Cole o link da coleção correspondente no MakerWorld:",
                        style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(linkUrl, { linkUrl = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Link da coleção") }, isError = taken != null,
                        supportingText = taken?.let { t -> { Text("Este link já está vinculado à coleção “${t.description}”.") } },
                        trailingIcon = { if (linkUrl.isNotEmpty()) IconButton(onClick = { linkUrl = "" }) { Icon(Icons.Outlined.Close, "Limpar") } })
                }
                if (listing && profile != null) com.calc3d.app.util.MakerWorldProfileCollectionsFetcher(profile) { refs ->
                    listing = false
                    // coleções do perfil + vinculadas que não aparecem lá (por segurança)
                    val fromProfile = refs.map { it.url to it.title }
                    val ids = refs.map { it.id.toString() }.toSet()
                    val extra = collections.filter { c -> c.sourceUrl.isNotBlank() &&
                        Regex("/collections/(\\d+)").find(c.sourceUrl)?.groupValues?.get(1) !in ids }.map { it.sourceUrl to it.description }
                    start(fromProfile + extra)
                }
                val q = queue
                if (q != null && q.isNotEmpty()) {
                    val (u, n) = q.first()
                    Text("Sincronizando ${total - q.size + 1} de $total: $n", style = MaterialTheme.typography.titleSmall)
                    androidx.compose.runtime.key(u) {
                        com.calc3d.app.util.MakerWorldCollectionFetcher(u) { c ->
                            busy = true
                            scope.launch {
                                val fixed = if (c.title.isBlank()) c.copy(title = n) else c
                                // no botão da coleção, vai sempre para ela, qualquer que seja o nome no MakerWorld
                                val into = only?.id ?: asker.mergeInto(fixed.title, u)
                                results += vm.syncMakerWorldCollection(fixed, fixed.items, u, removeMissing = true, into = into).summary
                                busy = false
                                queue = q.drop(1)
                            }
                        }
                    }
                }
                if (q != null && q.isEmpty()) Text(if (total == 0) "Nenhuma coleção vinculada ao MakerWorld. Importe pela opção " +
                    "“Importar coleção do MakerWorld” (com o link de “Minhas coleções”) para vincular." else "Sincronização concluída.",
                    style = MaterialTheme.typography.titleSmall)
                results.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                if (profile == null && only == null && q != null && q.isEmpty()) Text(
                    "Dica: importe uma vez pela página “Minhas coleções” para que coleções novas também sejam trazidas.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (only != null && only.sourceUrl.isBlank() && queue == null) TextButton(
                enabled = com.calc3d.app.util.isMakerWorldCollection(linkUrl) && taken == null,
                onClick = { start(listOf(linkUrl to only.description)) }) { Text("Vincular e sincronizar") }
            else TextButton(enabled = !busy && queue?.isEmpty() == true, onClick = onDismiss) { Text("Fechar") }
        },
        dismissButton = { if (queue?.isEmpty() != true) TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } },
    )
    MergeQuestion(vm, asker)
}
