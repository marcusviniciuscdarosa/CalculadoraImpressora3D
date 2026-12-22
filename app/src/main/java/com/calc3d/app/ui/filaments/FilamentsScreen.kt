package com.calc3d.app.ui.filaments

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.ColorSummary
import com.calc3d.app.data.Filament
import com.calc3d.app.data.FilamentColor
import com.calc3d.app.domain.ColorNames
import com.calc3d.app.domain.Materials
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.ScanState
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.ui.components.EmptyState
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.ui.components.Pill
import com.calc3d.app.util.LabelScanner
import com.calc3d.app.util.brl
import com.calc3d.app.util.date
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

/** O que abrir no diálogo de rolo: novo (opcionalmente já numa cor) ou edição. */
data class RollEdit(val roll: Filament? = null, val color: FilamentColor? = null)

// ================= Lista de cores =================

@Composable
fun FilamentsScreen(vm: MainViewModel, contentPadding: PaddingValues, onOpenColor: (Long) -> Unit, onAddRoll: (RollEdit) -> Unit) {
    val summaries by vm.summaries.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var material by rememberSaveable { mutableStateOf<String?>(null) }
    var showFinished by rememberSaveable { mutableStateOf(false) }
    val q = ColorNames.normalize(query)
    val visible = summaries.filter { showFinished || !it.color.archived }
    val shown = visible.filter {
        (material == null || it.color.material == material) &&
            (q.isEmpty() || ColorNames.normalize(it.color.label + " " + it.brands.joinToString()).contains(q))
    }
    val low = visible.filter { !it.color.archived && it.lowStock && it.rolls.isNotEmpty() }
    val materials = visible.map { it.color.material }.distinct().sorted()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Buscar cor ou marca") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, null) } },
                shape = RoundedCornerShape(28.dp))
        }
        if (materials.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(material == null, { material = null }, { Text("Todos") }) }
                items(materials) { m -> FilterChip(material == m, { material = m }, { Text(m) }) }
            }
        }
        if (low.isNotEmpty()) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Text("  Acabando: " + low.joinToString { "${it.color.label} (${it.stockG.toInt()} g)" },
                        color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (summaries.isEmpty()) item {
            EmptyState(Icons.Outlined.Palette, "Nenhuma cor",
                "Toque em + Rolo para cadastrar. Dá para preencher com uma foto da caixa ou importar a nota da compra (XML ou PDF).")
        }
        items(shown, key = { it.color.id }) { cs -> ColorCard(cs) { onOpenColor(cs.color.id) } }
        if (summaries.any { it.color.archived }) item {
            TextButton(onClick = { showFinished = !showFinished }) {
                Text(if (showFinished) "Ocultar cores arquivadas" else "Mostrar cores arquivadas")
            }
        }
    }
}

@Composable
private fun ColorCard(cs: ColorSummary, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ColorDot(cs.color.hex, 40)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(cs.color.name, style = MaterialTheme.typography.titleMedium)
                Text("${cs.color.materialLabel} • ${cs.activeRolls.size} rolo(s)" +
                    if (cs.brands.isNotEmpty()) " • " + cs.brands.joinToString() else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                val cap = cs.activeRolls.sumOf { it.spoolWeightG }.coerceAtLeast(1.0)
                LinearProgressIndicator(progress = { (cs.stockG / cap).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = if (cs.lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text("${cs.stockG.toInt()} g em estoque", style = MaterialTheme.typography.bodySmall,
                    color = if (cs.lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(cs.pricePerKg?.let { "${it.brl()}/kg" } ?: "—", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("média", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ================= Detalhe da cor =================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDetailScreen(vm: MainViewModel, colorId: Long, contentPadding: PaddingValues, onAddRoll: (RollEdit) -> Unit, onDeleted: () -> Unit) {
    val summaries by vm.summaries.collectAsState()
    val cs = summaries.firstOrNull { it.color.id == colorId } ?: return
    var editColor by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // em estoque primeiro, depois ordem alfabética da marca
    val rolls = cs.rolls.sortedWith(compareBy<Filament>({ !it.inStock }, { ColorNames.normalize(it.brand) }, { it.purchasedAt }))
    val inUse = com.calc3d.app.data.ColorStock.usageOrder(cs.rolls).firstOrNull()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(cs.color.hex, 56)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(cs.color.name, style = MaterialTheme.typography.headlineMedium)
                    Text(cs.color.materialLabel + " • tom " + ColorNames.nearest(cs.color.hex).name,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { editColor = true }) { Text("Editar") }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(16.dp).fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Preço médio ponderado", style = MaterialTheme.typography.labelMedium)
                        Text(cs.pricePerKg?.let { "${it.brl()}/kg" } ?: "—", style = MaterialTheme.typography.headlineMedium)
                        Text("usado nos cálculos e projetos", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${cs.stockG.toInt()} g", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("em ${cs.activeRolls.size} rolo(s)", style = MaterialTheme.typography.bodySmall)
                        Text("aviso abaixo de ${cs.color.lowStockG.toInt()} g", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onAddRoll(RollEdit(color = cs.color)) }, Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Add, null); Text(" Adicionar rolo")
                }
            }
        }
        item { Text("Rolos", style = MaterialTheme.typography.titleMedium) }
        items(rolls, key = { it.id }) { r ->
            Card(onClick = { onAddRoll(RollEdit(roll = r, color = cs.color)) },
                colors = CardDefaults.cardColors(containerColor = if (r.inStock) MaterialTheme.colorScheme.surfaceContainer
                    else MaterialTheme.colorScheme.surfaceContainerLowest)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.brand, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (r == inUse) Pill("em uso")
                        if (!r.inStock) Pill("acabou")
                        Spacer(Modifier.width(8.dp))
                        Text("${r.pricePerKg.brl()}/kg", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(progress = { (r.remainingG / r.spoolWeightG.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                    Text("${r.remainingG.toInt()} g de ${r.spoolWeightG.toInt()} g" +
                        (if (r.purchasedAt > 0) " • comprado em ${r.purchasedAt.date()}" else "") +
                        (if (r.note.isNotBlank()) " • ${r.note}" else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("A baixa de estoque sai do rolo em uso; quando ele acaba, passa para o próximo. " +
                "O preço da cor é a média dos rolos em estoque, ponderada pelo que resta de cada um.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) {
                Text("Excluir cor e seus rolos", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (editColor) ColorEditDialog(vm, cs, onDismiss = { editColor = false })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir ${cs.color.label}?") },
        text = { Text("Os ${cs.rolls.size} rolo(s) desta cor também serão excluídos. Projetos que usam esta cor passam a usar o preço salvo neles. Prefira arquivar se só não pretende mais comprar.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteColor(cs.color); onDeleted() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorEditDialog(vm: MainViewModel, cs: ColorSummary, onDismiss: () -> Unit) {
    val summaries by vm.summaries.collectAsState()
    var name by remember { mutableStateOf(cs.color.name) }
    var hex by remember { mutableStateOf(cs.color.hex) }
    var low by remember { mutableStateOf(cs.color.lowStockG.trimNum()) }
    var archived by remember { mutableStateOf(cs.color.archived) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar cor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(cs.color.materialLabel, style = MaterialTheme.typography.labelLarge)
                ColorNameField(name, hex, { n, h -> name = n; hex = h },
                    existing = summaries.filter { it.color.id != cs.color.id && it.color.material == cs.color.material && it.color.finish == cs.color.finish })
                NumField("Avisar quando restar", low, { low = it }, Modifier.fillMaxWidth(), suffix = "g")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Arquivar cor (não uso mais)", Modifier.weight(1f)); Switch(archived, { archived = it })
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
            vm.saveColor(cs.color.copy(name = name.trim(), hex = hex, lowStockG = low.toNum() ?: 150.0, archived = archived)); onDismiss()
        }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ================= Novo / editar rolo =================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RollDialog(vm: MainViewModel, edit: RollEdit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val summaries by vm.summaries.collectAsState()
    val brands by vm.brands.collectAsState()
    val scan by vm.scan.collectAsState()
    val r = edit.roll
    val c = edit.color
    var material by remember { mutableStateOf(c?.material ?: "PLA") }
    var finish by remember { mutableStateOf(c?.finish ?: Materials.STANDARD) }
    var colorName by remember { mutableStateOf(c?.name ?: "") }
    var hex by remember { mutableStateOf(c?.hex ?: "#9E9E9E") }
    var brand by remember { mutableStateOf(r?.brand ?: "") }
    var price by remember { mutableStateOf(r?.pricePerKg?.trimNum() ?: "") }
    var spool by remember { mutableStateOf(r?.spoolWeightG?.trimNum() ?: "1000") }
    var remaining by remember { mutableStateOf(r?.remainingG?.trimNum() ?: "") }
    var note by remember { mutableStateOf(r?.note ?: "") }
    var finished by remember { mutableStateOf(r?.archived ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val colorLocked = c != null && r == null // "adicionar rolo desta cor"

    LaunchedEffect(Unit) { vm.clearScan() }
    // preenche com o que foi lido da foto
    LaunchedEffect(scan) {
        val s = scan as? ScanState.Done ?: return@LaunchedEffect
        val g = s.guess
        g.brand?.let { brand = it }
        if (!colorLocked) {
            g.material?.let { material = it }
            g.finish?.let { finish = it }
            g.color?.let { colorName = it.name; hex = it.hex }
        }
        g.weightG?.let { spool = it.trimNum(); remaining = it.trimNum() }
        // sugere o preço do último rolo igual (mesma marca e cor), se houver
        if (price.isBlank()) summaries.firstOrNull { it.color.name.equals(colorName, true) && it.color.material == material && it.color.finish == finish }
            ?.rolls?.filter { it.brand.equals(brand, true) }?.let { com.calc3d.app.data.ColorStock.latest(it) }
            ?.let { price = it.pricePerKg.trimNum() }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) photoUri?.let { vm.scanLabel(it) }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.scanLabel(it) } }

    val sameGroup = summaries.filter { it.color.material == material && it.color.finish == finish }
    val valid = brand.isNotBlank() && colorName.isNotBlank() && (price.toNum() ?: 0.0) > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (r == null) "Novo rolo" else "Editar rolo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { photoUri = LabelScanner.newPhotoUri(ctx).also { takePicture.launch(it) } }, Modifier.weight(1f)) {
                            Icon(Icons.Outlined.CameraAlt, null); Text(" Foto da caixa")
                        }
                        OutlinedButton(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Icon(Icons.Outlined.Image, null)
                        }
                    }
                    when (val s = scan) {
                        ScanState.Reading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("  Lendo a etiqueta…")
                        }
                        is ScanState.Done -> Text("Lido da foto: " + listOfNotNull(s.guess.brand, s.guess.material, s.guess.finish,
                            s.guess.color?.name, s.guess.weightG?.let { "${it.toInt()} g" }).joinToString(" • ") +
                            ". Confira e informe o preço.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        is ScanState.Failed -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        ScanState.Idle -> Text("A foto preenche marca, material, acabamento, cor e peso.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }

                if (colorLocked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(hex, 28)
                        Text("  $colorName · ${Materials.join(material, finish)}", style = MaterialTheme.typography.titleSmall)
                    }
                } else {
                    Text("Material", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Materials.materials.forEach { m -> FilterChip(material == m, { material = m }, { Text(m) }) }
                    }
                    Text("Acabamento", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Materials.finishes.forEach { f -> FilterChip(finish == f, { finish = f }, { Text(f) }) }
                    }
                    ColorNameField(colorName, hex, { n, h -> colorName = n; hex = h }, existing = sameGroup)
                    val target = summaries.firstOrNull { it.color.key() == com.calc3d.app.data.colorKey(material, finish, colorName) }
                    val others = if (r == null) 0 else summaries.firstOrNull { it.color.id == r.colorId }?.rolls?.count { it.id != r.id } ?: 0
                    val hint = when {
                        target != null && (r == null || target.color.id != r.colorId) ->
                            "Vai para a cor existente “${target.color.label}” (${target.activeRolls.size} rolo(s), ${target.stockG.toInt()} g)."
                        target == null && others > 0 && colorName.isNotBlank() ->
                            "Só este rolo muda: vai para uma cor nova. Em “${c?.label}” continua(m) $others rolo(s)."
                        else -> null
                    }
                    hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }

                BrandField(brand, { brand = it }, brands.map { it.name })
                NumField("Preço por kg *", price, { price = it }, Modifier.fillMaxWidth(), suffix = "R$/kg",
                    supporting = "Valor pago (com frete, se quiser). Rolo de 500 g: informe o preço proporcional por kg")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Rolo", spool, { spool = it }, Modifier.weight(1f), suffix = "g")
                    NumField("Restante", remaining, { remaining = it }, Modifier.weight(1f), suffix = "g",
                        supporting = if (r == null) "vazio = cheio" else null)
                }
                OutlinedTextField(note, { note = it }, label = { Text("Observação (loja, lote…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (r != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Rolo acabou", Modifier.weight(1f)); Switch(finished, { finished = it })
                    }
                    TextButton(onClick = { confirmDelete = true }) { Text("Excluir rolo", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val sp = spool.toNum() ?: 1000.0
                val base = r ?: Filament(brand = "", colorName = colorName, pricePerKg = 0.0)
                vm.saveRoll(
                    base.copy(brand = brand.trim(), pricePerKg = price.toNum() ?: 0.0, spoolWeightG = sp,
                        remainingG = if (finished) 0.0 else remaining.toNum() ?: sp, archived = finished, note = note.trim()),
                    material, finish, colorName.trim(), hex,
                )
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
    if (confirmDelete && r != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir este rolo?") },
        text = { Text("Prefira marcar “Rolo acabou” para manter o histórico. Excluir remove o rolo do estoque e da média de preço.") },
        confirmButton = { TextButton(onClick = { vm.deleteRoll(r); confirmDelete = false; onDismiss() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}
